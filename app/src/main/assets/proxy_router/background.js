const NATIVE_HOST = "proxy_router_host";

let rulesByContext = {};
let spoofsByContext = {};
let activeContextId = "";
let pendingProbeContextId = "";
let pendingLoads = [];
let nativePort = null;
// False until Kotlin's rules have been applied at least once. If this
// background script restarts, rulesByContext is empty and anyProxyRule()
// would say "direct" for everyone: fail closed until the first sync.
let stateSynced = false;
let reconnectDelayMs = 500;
let registeredPreSpoof = null;
let lastPreSpoofJson = "";
let preSpoofSeq = 0;
const tabToContext = {};
const cookieStoreToContext = {};
const requestIdToContext = new Map();
const pendingRedirects = [];
const docUrlToContext = new Map();
const AMBIGUOUS_CTX = "__mlogin_ambiguous__";
const REQUEST_ID_TTL_MS = 25000;
const REDIRECT_TTL_MS = 15000;
const DOC_URL_TTL_MS = 30 * 60 * 1000;
const MAX_REQUEST_CACHE = 800;
const MAX_REDIRECT_CACHE = 200;
const MAX_DOC_URL_CACHE = 400;

function isSharedCookieStore(storeId) {
  return !storeId || storeId === "firefox-default" || storeId === "firefox-private";
}

function utf8ToBase64(input) {
  try {
    const bytes = new TextEncoder().encode(input);
    let binary = "";
    for (let i = 0; i < bytes.length; i++) {
      binary += String.fromCharCode(bytes[i]);
    }
    return btoa(binary);
  } catch (e) {
    try {
      return btoa(unescape(encodeURIComponent(input)));
    } catch (e2) {
      return "";
    }
  }
}

const lastProxyErrorAt = {};
const lastProxyToastAt = {};
function safeHost(rawUrl) {
  try {
    return new URL(String(rawUrl || "")).host || "";
  } catch (e) {
    return "";
  }
}

function buildBlockDiagnostic(details) {
  if (!details) return { detail: "", isEngineNoise: false };
  const tabId = typeof details.tabId === "number" ? details.tabId : -1;
  const type = details.type || "unknown";
  const storeId = details.cookieStoreId || "";
  const docHost = safeHost(details.documentUrl || "");
  const origHost = safeHost(details.originUrl || "");
  const host = safeHost(details.url || "");
  const hasAncestors = Array.isArray(details.frameAncestors) && details.frameAncestors.length > 0;
  // Pure engine background noise: no tabId AND either no owning document/origin/frame
  // or a speculative preconnect (Firefox puts the target host in doc/orig).
  // Still ALWAYS blocked fail-closed; just avoids flooding the UI with toasts
  // over working pages.
  const isSpeculative = type === "speculative";
  const isEngineNoise = tabId < 0 && (
    isSpeculative || (!docHost && !origHost && !hasAncestors && type !== "main_frame")
  );
  const detail = `type=${type} tabId=${tabId} store=${storeId || "none"} host=${host || "?"} doc=${docHost || "none"} orig=${origHost || "none"} anc=${hasAncestors ? details.frameAncestors.length : 0}`;
  return { detail, isEngineNoise };
}

function notifyProxyError(message, options) {
  if (!message) return;
  const text = String(message);
  const detail = options && options.detail ? String(options.detail) : "";
  const source = options && options.source ? String(options.source) : "";
  const isEngineNoise = !!(options && options.suppressToast);
  const now = Date.now();
  // Deduplicate identical diagnostic lines for 3s so the in-app log captures
  // every distinct blocked host/type/tabId without getting flooded by retries.
  const diagKey = `${isEngineNoise ? "bg" : "fg"}:${source}:${text}:${detail.slice(0, 120)}`;
  if (lastProxyErrorAt[diagKey] && now - lastProxyErrorAt[diagKey] < 3000) return;
  lastProxyErrorAt[diagKey] = now;
  let toastThrottled = false;
  if (!isEngineNoise) {
    if (lastProxyToastAt[text] && now - lastProxyToastAt[text] < 10000) {
      toastThrottled = true;
    } else {
      lastProxyToastAt[text] = now;
    }
  }
  try {
    if (nativePort) {
      nativePort.postMessage({
        type: "proxyError",
        message: text,
        detail: detail,
        source: source,
        suppressToast: isEngineNoise || toastThrottled,
        wasEngineNoise: isEngineNoise
      });
    }
  } catch (e) {}
}

function ruleRequiresProxy(rule) {
  return !!rule && !!rule.type && rule.type !== "direct";
}

function anyProxyRule() {
  return Object.values(rulesByContext).some((rule) => ruleRequiresProxy(rule));
}

function isValidProxyRule(rule) {
  if (!ruleRequiresProxy(rule) || rule.invalid) return false;
  const cleanHost = normalizeProxyHost(rule.host);
  const portNum = Number(rule.port);
  return !!cleanHost && !cleanHost.includes(" ") &&
    Number.isFinite(portNum) && portNum > 0 && portNum <= 65535;
}

// Dead-end proxy: if webRequest cancellation somehow does not stop the
// request, connecting here fails instead of leaking direct. Never return
// {type:"direct"} or an invalid ProxyInfo for a profile that wants a proxy:
// Firefox falls back to a direct connection in both cases.
function blockedProxyInfo(ctxId) {
  return {
    type: "http",
    host: "127.0.0.1",
    port: 9,
    failoverTimeout: 1,
    connectionIsolationKey: ctxId ? String(ctxId) : "mlogin-blocked"
  };
}

function shouldBlockWebRtcForActive() {
  const activeSpoof = activeContextId ? spoofsByContext[activeContextId] : null;
  if (activeSpoof && typeof activeSpoof.blockWebRtc === "boolean") {
    return activeSpoof.blockWebRtc;
  }
  const values = Object.values(spoofsByContext);
  if (values.length > 0 && typeof values[0].blockWebRtc === "boolean") {
    return values[0].blockWebRtc;
  }
  return true;
}

function syncWebRtcPrivacy() {
  if (!browser.privacy || !browser.privacy.network) return;
  const block = shouldBlockWebRtcForActive();
  try {
    browser.privacy.network.peerConnectionEnabled.set({ value: !block });
  } catch (e) {}
  try {
    browser.privacy.network.webRTCIPHandlingPolicy.set({
      value: block ? "disable_non_proxied_udp" : "default"
    });
  } catch (e) {}
  try {
    if (browser.privacy.network.networkPredictionEnabled && browser.privacy.network.networkPredictionEnabled.set) {
      browser.privacy.network.networkPredictionEnabled.set({ value: false });
    }
  } catch (e) {}
}

async function syncPreSpoofContentScript() {
  if (!browser.contentScripts || !browser.contentScripts.register) return;
  const activeSpoof = activeContextId ? spoofsByContext[activeContextId] : null;
  if (!activeSpoof) return;
  const json = JSON.stringify(activeSpoof);
  if (json === lastPreSpoofJson && registeredPreSpoof) return;
  const seq = ++preSpoofSeq;
  const code = `try { if (typeof window.__mloginPreSpoofSeq !== "number" || ${seq} >= window.__mloginPreSpoofSeq) { window.__mloginPreSpoofSeq = ${seq}; window.__mloginPreSpoof = ${json}; window.dispatchEvent(new CustomEvent("__mloginCfg", { detail: JSON.stringify(window.__mloginPreSpoof) })); } } catch (e) {}`;
  const baseOpts = {
    matches: ["<all_urls>"],
    allFrames: true,
    matchAboutBlank: true,
    runAt: "document_start",
    js: [{ code }]
  };
  try {
    let nextReg;
    try {
      nextReg = await browser.contentScripts.register(Object.assign({}, baseOpts, { world: "MAIN" }));
    } catch (eWorld) {
      nextReg = await browser.contentScripts.register(baseOpts);
    }
    if (seq !== preSpoofSeq) {
      try { await nextReg.unregister(); } catch (e) {}
      return;
    }
    const prev = registeredPreSpoof;
    registeredPreSpoof = nextReg;
    lastPreSpoofJson = json;
    if (prev) {
      try { await prev.unregister(); } catch (e) {}
    }
  } catch (e) {}
}

function waitWithTimeout(promise, ms) {
  return Promise.race([
    Promise.resolve(promise),
    new Promise((resolve) => setTimeout(resolve, ms))
  ]);
}

syncWebRtcPrivacy();

function ackState(rulesVersion) {
  // Handshake: Kotlin only treats the extension as ready after this ack
  // confirms the rules version it sent is the one applied here.
  try {
    if (nativePort) {
      nativePort.postMessage({
        type: "stateAck",
        rulesVersion: typeof rulesVersion === "number" ? rulesVersion : 0,
        ruleCount: Object.keys(rulesByContext).length
      });
    }
  } catch (e) {}
}

// --- Atribución de la primera petición de una carga ---------------------
// Kotlin registra la URL esperada (expectLoad) y el gate del watchdog solo
// libera la carga tras el ack del sync que la contiene, así que al llegar
// la petición principal esta lista local ya la trae. La misma petición
// pasa por webRequest.onBeforeRequest y por proxy.onRequest, y cada
// listener resuelve por separado: el match NO puede ser destructivo, o
// el segundo listener bloquearía la carga legítima cuando aún no existe
// vínculo tabId -> contenedor (carga inicial de un perfil nuevo, donde
// el content script todavía no corre). Se prefiere una entrada sin usar
// (FIFO si dos perfiles cargan la misma URL) y una ya usada puede volver
// a coincidir dentro de una gracia corta para el segundo listener de la
// misma petición. Sin coincidencia exacta no hay atribución: fail-closed,
// nunca se adivina la pestaña activa. Espejo de PendingLoadMatcher.kt.
const PENDING_LOAD_GRACE_MS = 5000;

function normalizePendingUrl(raw) {
  const trimmed = String(raw || "").trim();
  try {
    const u = new URL(trimmed);
    const path = u.pathname || "/";
    return `${u.protocol}//${u.host}${path}${u.search}`;
  } catch (e) {
    return trimmed.replace(/\/$/, "");
  }
}

function mergePendingLoads(incoming) {
  // Un sync nuevo reemplaza la lista; conserva las marcas de uso locales
  // para que una entrada ya atribuida no vuelva a parecer libre y le
  // robe el match a otra carga idéntica de otro perfil.
  const previous = pendingLoads.slice();
  return incoming.map((entry) => {
    if (!entry || !entry.contextId) return entry;
    const idx = previous.findIndex(
      (old) => old && old.contextId === entry.contextId &&
        normalizePendingUrl(old.url) === normalizePendingUrl(entry.url)
    );
    if (idx >= 0) {
      const old = previous.splice(idx, 1)[0];
      if (old.usedAt) return { ...entry, usedAt: old.usedAt };
    }
    return entry;
  });
}

function matchPendingLoadLocal(url) {
  const normalized = normalizePendingUrl(url);
  if (!normalized) return "";
  const unused = pendingLoads.find(
    (entry) => entry && entry.contextId && !entry.usedAt &&
      normalizePendingUrl(entry.url) === normalized
  );
  if (unused) {
    unused.usedAt = Date.now();
    return unused.contextId;
  }
  const now = Date.now();
  const recent = pendingLoads.find(
    (entry) => entry && entry.contextId && entry.usedAt &&
      now - entry.usedAt <= PENDING_LOAD_GRACE_MS &&
      normalizePendingUrl(entry.url) === normalized
  );
  return recent ? recent.contextId : "";
}

function peekPendingLoadLocal(url) {
  const normalized = normalizePendingUrl(url);
  if (!normalized) return "";
  const entry = pendingLoads.find(
    (e) => e && e.contextId && normalizePendingUrl(e.url) === normalized
  );
  return entry ? entry.contextId : "";
}

function pruneAttributionCaches(now) {
  if (requestIdToContext.size > MAX_REQUEST_CACHE) {
    for (const [key, entry] of requestIdToContext.entries()) {
      if (!entry || entry.expiresAt <= now || requestIdToContext.size > MAX_REQUEST_CACHE) {
        requestIdToContext.delete(key);
      } else {
        break;
      }
    }
  }
  while (pendingRedirects.length > 0 && (pendingRedirects[0].expiresAt <= now || pendingRedirects.length > MAX_REDIRECT_CACHE)) {
    pendingRedirects.shift();
  }
  if (docUrlToContext.size > MAX_DOC_URL_CACHE) {
    for (const [key, entry] of docUrlToContext.entries()) {
      if (!entry || entry.expiresAt <= now || docUrlToContext.size > MAX_DOC_URL_CACHE) {
        docUrlToContext.delete(key);
      } else {
        break;
      }
    }
  }
}

function rememberRequestContext(details, ctxId) {
  if (!details || !ctxId) return;
  const now = Date.now();
  pruneAttributionCaches(now);
  if (details.requestId) {
    requestIdToContext.delete(details.requestId);
    requestIdToContext.set(details.requestId, {
      contextId: ctxId,
      expiresAt: now + REQUEST_ID_TTL_MS
    });
  }
  const type = details.type || "";
  const tabId = typeof details.tabId === "number" ? details.tabId : -1;
  const storeId = details.cookieStoreId || "";
  if ((type === "main_frame" || type === "sub_frame") && details.url) {
    rememberDocUrl(details.url, ctxId, now, tabId);
  }
  if (details.documentUrl && (tabId >= 0 || !isSharedCookieStore(storeId))) {
    rememberDocUrl(details.documentUrl, ctxId, now, tabId);
  }
}

function rememberDocUrl(rawUrl, ctxId, nowMs, tabId) {
  const normalized = normalizePendingUrl(rawUrl);
  if (!normalized || normalized.startsWith("about:") || normalized.startsWith("data:") || normalized.startsWith("blob:")) {
    return;
  }
  const now = nowMs || Date.now();
  const validTabId = (typeof tabId === "number" && tabId >= 0) ? tabId : -1;
  const existing = docUrlToContext.get(normalized);
  if (existing && existing.expiresAt > now && existing.contextId !== ctxId) {
    // Two different profiles loaded the exact same full URL concurrently:
    // mark ambiguous so we never cross-route requests between profiles.
    docUrlToContext.delete(normalized);
    docUrlToContext.set(normalized, {
      contextId: AMBIGUOUS_CTX,
      expiresAt: now + DOC_URL_TTL_MS,
      tabIds: null,
      hasUnboundRef: true
    });
    return;
  }
  const tabIds = (existing && existing.expiresAt > now && existing.tabIds instanceof Set)
    ? existing.tabIds
    : new Set();
  let hasUnboundRef = !!(existing && existing.expiresAt > now && existing.hasUnboundRef);
  if (validTabId >= 0) {
    tabIds.add(validTabId);
  } else {
    hasUnboundRef = true;
  }
  docUrlToContext.delete(normalized);
  docUrlToContext.set(normalized, {
    contextId: ctxId,
    expiresAt: now + DOC_URL_TTL_MS,
    tabIds,
    hasUnboundRef
  });
}

function rememberRedirect(redirectUrl, ctxId, tabId) {
  const normalized = normalizePendingUrl(redirectUrl);
  if (!normalized || !ctxId) return;
  const now = Date.now();
  const validTabId = (typeof tabId === "number" && tabId >= 0) ? tabId : -1;
  pruneAttributionCaches(now);
  pendingRedirects.push({
    url: normalized,
    contextId: ctxId,
    expiresAt: now + REDIRECT_TTL_MS,
    usedAt: 0,
    tabId: validTabId
  });
}

function matchRedirectLocal(rawUrl, peekOnly) {
  const normalized = normalizePendingUrl(rawUrl);
  if (!normalized) return "";
  const now = Date.now();
  // Remove expired entries from front
  while (pendingRedirects.length > 0 && pendingRedirects[0].expiresAt <= now) {
    pendingRedirects.shift();
  }
  const unused = pendingRedirects.find(
    (entry) => entry && entry.expiresAt > now && !entry.usedAt && entry.url === normalized
  );
  if (unused) {
    if (!peekOnly) unused.usedAt = now;
    return unused.contextId;
  }
  const recent = pendingRedirects.find(
    (entry) => entry && entry.expiresAt > now && entry.usedAt &&
      now - entry.usedAt <= PENDING_LOAD_GRACE_MS && entry.url === normalized
  );
  return recent ? recent.contextId : "";
}

function lookupDocUrlContext(rawUrl) {
  const normalized = normalizePendingUrl(rawUrl);
  if (!normalized) return "";
  const entry = docUrlToContext.get(normalized);
  if (!entry) return "";
  const now = Date.now();
  if (entry.expiresAt <= now) {
    docUrlToContext.delete(normalized);
    return "";
  }
  if (entry.contextId === AMBIGUOUS_CTX) return AMBIGUOUS_CTX;
  // Sliding TTL + LRU refresh while the page is still actively issuing requests.
  entry.expiresAt = now + DOC_URL_TTL_MS;
  docUrlToContext.delete(normalized);
  docUrlToContext.set(normalized, entry);
  return entry.contextId;
}

function lookupContextFromOwners(details) {
  if (!details) return "";
  const candidates = [];
  if (details.documentUrl) candidates.push(details.documentUrl);
  if (details.originUrl) candidates.push(details.originUrl);
  if (Array.isArray(details.frameAncestors)) {
    for (let i = 0; i < details.frameAncestors.length; i++) {
      const anc = details.frameAncestors[i];
      if (anc && anc.url) candidates.push(anc.url);
    }
  }
  for (let i = 0; i < candidates.length; i++) {
    const raw = candidates[i];
    const fromDoc = lookupDocUrlContext(raw);
    if (fromDoc === AMBIGUOUS_CTX) continue;
    if (fromDoc) return fromDoc;
    const fromRedirect = matchRedirectLocal(raw, true);
    if (fromRedirect) return fromRedirect;
    const fromPending = peekPendingLoadLocal(raw);
    if (fromPending) return fromPending;
  }
  return "";
}

function applySyncedState(msg) {
  if (msg.rules) {
    rulesByContext = msg.rules;
  }
  if (msg.spoofs) {
    spoofsByContext = msg.spoofs;
  }
  if (typeof msg.activeContextId === "string") {
    activeContextId = msg.activeContextId;
  }
  if (typeof msg.pendingProbeContextId === "string") {
    pendingProbeContextId = msg.pendingProbeContextId;
  }
  if (Array.isArray(msg.pendingLoads)) {
    pendingLoads = mergePendingLoads(msg.pendingLoads);
  }
  if (msg.rules) {
    stateSynced = true;
  }
  syncWebRtcPrivacy();
  return syncPreSpoofContentScript();
}

function connectHostPort() {
  try {
    nativePort = browser.runtime.connectNative(NATIVE_HOST);
    nativePort.onMessage.addListener((msg) => {
      if (!msg) return;
      reconnectDelayMs = 500;
      if (msg.type === "syncState") {
        waitWithTimeout(applySyncedState(msg), 1500).then(
          () => ackState(msg.rulesVersion),
          () => ackState(msg.rulesVersion)
        );
      } else if (msg.type === "ping") {
        try {
          nativePort.postMessage({ type: "pong", seq: msg.seq || 0 });
        } catch (e) {}
      } else if (msg.type === "bindCookieStore" && !isSharedCookieStore(msg.cookieStoreId) && msg.contextId) {
        cookieStoreToContext[msg.cookieStoreId] = msg.contextId;
      } else if (msg.type === "geoPermissionResult" && typeof msg.ticket === "string") {
        const waiter = pendingGeoWaiters.get(msg.ticket);
        pendingGeoWaiters.delete(msg.ticket);
        if (waiter && browser.tabs && browser.tabs.sendMessage) {
          const payload = { type: "geoAnswer", id: waiter.id, allowed: !!msg.allowed };
          const opts = typeof waiter.frameId === "number" ? { frameId: waiter.frameId } : undefined;
          try {
            const p = opts
              ? browser.tabs.sendMessage(waiter.tabId, payload, opts)
              : browser.tabs.sendMessage(waiter.tabId, payload);
            if (p && typeof p.catch === "function") {
              p.catch(() => {});
            }
          } catch (e) {}
        }
      }
    });
    nativePort.onDisconnect.addListener(() => {
      nativePort = null;
      setTimeout(connectHostPort, reconnectDelayMs);
      reconnectDelayMs = Math.min(reconnectDelayMs * 2, 5000);
    });
    nativePort.postMessage({ type: "ready" });
  } catch (e) {
    nativePort = null;
    setTimeout(connectHostPort, reconnectDelayMs);
    reconnectDelayMs = Math.min(reconnectDelayMs * 2, 5000);
  }
}

connectHostPort();

const pendingGeoWaiters = new Map();
let geoWaiterSeq = 0;

function pruneExpiredGeoWaiters(now) {
  for (const [key, entry] of pendingGeoWaiters.entries()) {
    if (!entry || entry.expiresAt <= now) {
      pendingGeoWaiters.delete(key);
    }
  }
}

browser.runtime.onMessage.addListener((msg, sender) => {
  if (!msg) return;
  if (msg.type === "registerGeoWaiter") {
    if (sender && sender.tab && typeof sender.tab.id === "number" && sender.tab.id >= 0) {
      pruneExpiredGeoWaiters(Date.now());
      const tabId = sender.tab.id;
      const frameId = typeof sender.frameId === "number" ? sender.frameId : 0;
      const reqId = typeof msg.id === "number" ? msg.id : 0;
      const ticket = `${tabId}:${frameId}:${reqId}:${++geoWaiterSeq}`;
      pendingGeoWaiters.set(ticket, {
        tabId,
        frameId,
        id: reqId,
        expiresAt: Date.now() + 65000
      });
      return Promise.resolve({ ticket });
    }
    return Promise.resolve({ ticket: "" });
  }
  if (msg.type === "dropGeoWaiter" && typeof msg.ticket === "string") {
    pendingGeoWaiters.delete(msg.ticket);
    return;
  }
  if (msg.type !== "bindTab" || !msg.contextId) return;
  if (sender && sender.tab) {
    if (typeof sender.tab.id === "number" && sender.tab.id >= 0) {
      tabToContext[sender.tab.id] = msg.contextId;
    }
    if (!isSharedCookieStore(sender.tab.cookieStoreId)) {
      cookieStoreToContext[sender.tab.cookieStoreId] = msg.contextId;
    }
    if (nativePort) {
      try {
        nativePort.postMessage({
          type: "tabBound",
          tabId: sender.tab.id,
          cookieStoreId: isSharedCookieStore(sender.tab.cookieStoreId) ? "" : sender.tab.cookieStoreId,
          contextId: msg.contextId
        });
      } catch (e) {}
    }
  }
});

if (browser.tabs) {
  if (browser.tabs.onCreated && browser.tabs.onCreated.addListener) {
    browser.tabs.onCreated.addListener((tab) => {
      if (!tab || typeof tab.id !== "number" || tab.id < 0) return;
      if (typeof tab.openerTabId === "number" && tab.openerTabId >= 0 && tabToContext[tab.openerTabId]) {
        tabToContext[tab.id] = tabToContext[tab.openerTabId];
      }
      if (!isSharedCookieStore(tab.cookieStoreId) && typeof tab.openerTabId === "number" && tabToContext[tab.openerTabId]) {
        cookieStoreToContext[tab.cookieStoreId] = tabToContext[tab.openerTabId];
      }
    });
  }
  if (browser.tabs.onRemoved && browser.tabs.onRemoved.addListener) {
    browser.tabs.onRemoved.addListener((tabId) => {
      if (typeof tabId === "number" && tabId >= 0) {
        delete tabToContext[tabId];
        for (const [urlKey, entry] of docUrlToContext.entries()) {
          if (!entry || entry.contextId === AMBIGUOUS_CTX || !(entry.tabIds instanceof Set)) {
            continue;
          }
          if (entry.tabIds.delete(tabId) && entry.tabIds.size === 0 && !entry.hasUnboundRef) {
            docUrlToContext.delete(urlKey);
          }
        }
        for (let i = pendingRedirects.length - 1; i >= 0; i--) {
          if (pendingRedirects[i] && pendingRedirects[i].tabId === tabId) {
            pendingRedirects.splice(i, 1);
          }
        }
        for (const [ticket, waiter] of pendingGeoWaiters.entries()) {
          if (waiter && waiter.tabId === tabId) {
            pendingGeoWaiters.delete(ticket);
          }
        }
      }
    });
  }
}

function bindIdsIfPresent(requestDetails, ctxId) {
  if (!requestDetails || !ctxId) return;
  const tabId = typeof requestDetails.tabId === "number" ? requestDetails.tabId : -1;
  const storeId = requestDetails.cookieStoreId || "";
  if (tabId >= 0) tabToContext[tabId] = ctxId;
  if (!isSharedCookieStore(storeId)) {
    cookieStoreToContext[storeId] = ctxId;
  }
  rememberRequestContext(requestDetails, ctxId);
}

function lookupBoundContext(requestDetails) {
  if (!requestDetails) return "";
  const storeId = requestDetails.cookieStoreId || "";
  if (!isSharedCookieStore(storeId) && cookieStoreToContext[storeId]) {
    return cookieStoreToContext[storeId];
  }
  const tabId = typeof requestDetails.tabId === "number" ? requestDetails.tabId : -1;
  if (tabId >= 0 && tabToContext[tabId]) {
    return tabToContext[tabId];
  }
  if (requestDetails.requestId) {
    const reqEntry = requestIdToContext.get(requestDetails.requestId);
    if (reqEntry) {
      if (reqEntry.expiresAt > Date.now()) {
        return reqEntry.contextId;
      }
      requestIdToContext.delete(requestDetails.requestId);
    }
  }
  return "";
}

async function resolveContextIdOnce(requestDetails) {
  const bound = lookupBoundContext(requestDetails);
  if (bound) {
    bindIdsIfPresent(requestDetails, bound);
    return bound;
  }
  const storeId = requestDetails.cookieStoreId || "";
  const tabId = typeof requestDetails.tabId === "number" ? requestDetails.tabId : -1;
  // Redirect chain from an already-attributed request (e.g. duckduckgo.com ->
  // redirected path, google.com/search -> /sorry).
  const redirectCtx = matchRedirectLocal(requestDetails.url || "", false);
  if (redirectCtx) {
    bindIdsIfPresent(requestDetails, redirectCtx);
    return redirectCtx;
  }
  // Carga registrada por Kotlin y ya aplicada aquí (el ack del sync es
  // requisito para que la carga arranque): atribuir localmente sin
  // depender del roundtrip nativo ni de que tabId/cookieStore vinculen.
  // Ambos listeners de la misma petición obtienen el mismo contenedor.
  const pendingCtx = matchPendingLoadLocal(requestDetails.url || "");
  if (pendingCtx) {
    bindIdsIfPresent(requestDetails, pendingCtx);
    return pendingCtx;
  }
  // Subresource / iframe / XHR (e.g. reCAPTCHA, Turnstile, gstatic) owned by
  // an already-attributed documentUrl, originUrl, or frameAncestor.
  const ownerCtx = lookupContextFromOwners(requestDetails);
  if (ownerCtx) {
    bindIdsIfPresent(requestDetails, ownerCtx);
    return ownerCtx;
  }
  try {
    const res = await Promise.race([
      browser.runtime.sendNativeMessage(NATIVE_HOST, {
        type: "resolve",
        tabId: tabId,
        cookieStoreId: isSharedCookieStore(storeId) ? "" : storeId,
        url: requestDetails.url || ""
      }),
      new Promise((resolve) => setTimeout(() => resolve(null), 1500))
    ]);
    if (res) {
      waitWithTimeout(applySyncedState(res), 1500).then(
        () => ackState(res.rulesVersion),
        () => ackState(res.rulesVersion)
      );
      if (res.contextId) {
        bindIdsIfPresent(requestDetails, res.contextId);
        return res.contextId;
      }
    }
  } catch (e) {}
  if (pendingProbeContextId && (requestDetails.url || "").toLowerCase().includes("checkmyip.com")) {
    rememberRequestContext(requestDetails, pendingProbeContextId);
    return pendingProbeContextId;
  }
  // Fail closed: never guess the active tab. Empty means "unattributed";
  // callers block the request when any proxy profile exists.
  return "";
}

async function resolveContextId(requestDetails) {
  let ctxId = await resolveContextIdOnce(requestDetails);
  if (ctxId) return ctxId;
  if (anyProxyRule()) {
    const tabId = typeof requestDetails.tabId === "number" ? requestDetails.tabId : -1;
    const hasOwnerHint = !!(
      requestDetails.documentUrl ||
      requestDetails.originUrl ||
      (Array.isArray(requestDetails.frameAncestors) && requestDetails.frameAncestors.length > 0)
    );
    if (tabId >= 0 || hasOwnerHint) {
      // Give an early subresource / iframe a brief window for the document
      // or content script to finish binding before fail-closed cancellation.
      await new Promise((resolve) => setTimeout(resolve, 350));
      ctxId = lookupBoundContext(requestDetails) ||
        matchRedirectLocal(requestDetails.url || "", false) ||
        lookupContextFromOwners(requestDetails);
      if (ctxId) {
        bindIdsIfPresent(requestDetails, ctxId);
        return ctxId;
      }
    }
  }
  return "";
}

function resolveContextSync(details) {
  const bound = lookupBoundContext(details);
  if (bound) return bound;
  const fromRedirect = matchRedirectLocal(details.url || "", true);
  if (fromRedirect) return fromRedirect;
  const fromOwner = lookupContextFromOwners(details);
  if (fromOwner) return fromOwner;
  if (pendingProbeContextId && (details.url || "").toLowerCase().includes("checkmyip.com")) {
    return pendingProbeContextId;
  }
  return peekPendingLoadLocal(details.url || "");
}

function normalizeProxyHost(rawHost) {
  if (!rawHost || typeof rawHost !== "string") return "";
  let host = rawHost.trim()
    .replace(/^https?:\/\//i, "")
    .replace(/^socks5?:\/\//i, "");
  const slashIdx = host.indexOf("/");
  if (slashIdx >= 0) {
    host = host.slice(0, slashIdx);
  }
  const atIdx = host.lastIndexOf("@");
  if (atIdx >= 0) {
    host = host.slice(atIdx + 1);
  }
  return host.trim();
}

function buildProxyInfo(rule, ctxId) {
  if (rule && rule.type === "direct") {
    return { type: "direct" };
  }
  if (!isValidProxyRule(rule)) {
    notifyProxyError(
      "Configuración de proxy inválida o incompleta: la petición se bloqueó para no exponer tu IP real."
    );
    return blockedProxyInfo(ctxId);
  }
  const cleanHost = normalizeProxyHost(rule.host);
  const portNum = Number(rule.port);

  const isolationKey = ctxId ? String(ctxId) : "";

  if (rule.type === "socks") {
    const info = {
      type: "socks",
      host: cleanHost,
      port: portNum,
      proxyDNS: true,
      failoverTimeout: 15
    };
    if (isolationKey) info.connectionIsolationKey = isolationKey;
    if (rule.username) {
      info.username = rule.username;
      info.password = rule.password || "";
    }
    return info;
  }

  const proxyType = rule.type === "https" ? "https" : "http";
  const info = {
    type: proxyType,
    host: cleanHost,
    port: portNum,
    failoverTimeout: 15
  };
  if (isolationKey) info.connectionIsolationKey = isolationKey;
  if (rule.username) {
    const encoded = utf8ToBase64(`${rule.username}:${rule.password || ""}`);
    if (encoded) {
      info.proxyAuthorizationHeader = `Basic ${encoded}`;
    }
  }
  return info;
}

if (browser.proxy && browser.proxy.onError) {
  browser.proxy.onError.addListener((error) => {
    const msg = error && error.message ? error.message : String(error);
    notifyProxyError(`Proxy error: ${msg}`, { source: "proxy.onError" });
  });
}

browser.proxy.onRequest.addListener(
  async (requestDetails) => {
    const ctxId = await resolveContextId(requestDetails);
    if (!stateSynced) {
      // Background restarted and Kotlin's rules have not landed yet:
      // empty rules must never read as "everyone direct".
      const diag = buildBlockDiagnostic(requestDetails);
      notifyProxyError(
        "La extensión de proxy aún no sincroniza sus reglas: la petición se bloqueó para no exponer tu IP real.",
        { detail: diag.detail, suppressToast: diag.isEngineNoise, source: "proxy.onRequest" }
      );
      return blockedProxyInfo(ctxId);
    }
    if (!ctxId) {
      // Unattributed request: direct only when no profile wants a proxy.
      if (anyProxyRule()) {
        const diag = buildBlockDiagnostic(requestDetails);
        notifyProxyError(
          "No se pudo atribuir la petición a una pestaña: se bloqueó para no exponer tu IP real.",
          { detail: diag.detail, suppressToast: diag.isEngineNoise, source: "proxy.onRequest" }
        );
        return blockedProxyInfo("");
      }
      return { type: "direct" };
    }
    return buildProxyInfo(rulesByContext[ctxId], ctxId);
  },
  { urls: ["<all_urls>"] }
);

// Propagate attribution cleanly across HTTP redirects (301/302/307/308)
// so redirected main frames and captcha/auth endpoints never fail attribution.
if (browser.webRequest && browser.webRequest.onBeforeRedirect && browser.webRequest.onBeforeRedirect.addListener) {
  browser.webRequest.onBeforeRedirect.addListener(
    (details) => {
      if (!details || !details.redirectUrl) return;
      const ctxId = resolveContextSync(details);
      if (!ctxId) return;
      const tabId = typeof details.tabId === "number" ? details.tabId : -1;
      rememberRequestContext(details, ctxId);
      rememberRedirect(details.redirectUrl, ctxId, tabId);
      if (details.type === "main_frame" || details.type === "sub_frame") {
        rememberDocUrl(details.redirectUrl, ctxId, Date.now(), tabId);
      }
    },
    { urls: ["http://*/*", "https://*/*", "ws://*/*", "wss://*/*"] }
  );
}

// Fail-closed safety net: proxy.onRequest cannot cancel a request, and an
// invalid ProxyInfo makes Firefox connect direct. Cancel here any web
// request that should use a proxy but cannot be routed safely.
browser.webRequest.onBeforeRequest.addListener(
  async (details) => {
    const tabId = typeof details.tabId === "number" ? details.tabId : -1;
    if (tabId < 0) return {};
    const ctxId = await resolveContextId(details);
    if (!stateSynced) {
      const diag = buildBlockDiagnostic(details);
      notifyProxyError(
        "La extensión de proxy aún no sincroniza sus reglas: la petición se bloqueó para no exponer tu IP real.",
        { detail: diag.detail, suppressToast: diag.isEngineNoise, source: "webRequest.onBeforeRequest" }
      );
      return { cancel: true };
    }
    if (!ctxId) {
      if (anyProxyRule()) {
        const diag = buildBlockDiagnostic(details);
        notifyProxyError(
          "No se pudo atribuir la petición a una pestaña: se bloqueó para no exponer tu IP real.",
          { detail: diag.detail, suppressToast: diag.isEngineNoise, source: "webRequest.onBeforeRequest" }
        );
        return { cancel: true };
      }
      return {};
    }
    const rule = rulesByContext[ctxId];
    if (ruleRequiresProxy(rule) && !isValidProxyRule(rule)) {
      const diag = buildBlockDiagnostic(details);
      notifyProxyError(
        "Configuración de proxy inválida o incompleta: la petición se bloqueó para no exponer tu IP real.",
        { detail: diag.detail, source: "webRequest.onBeforeRequest" }
      );
      return { cancel: true };
    }
    if (!rule && anyProxyRule()) {
      const diag = buildBlockDiagnostic(details);
      notifyProxyError(
        "No se encontró la regla de proxy de la pestaña: la petición se bloqueó para no exponer tu IP real.",
        { detail: diag.detail, source: "webRequest.onBeforeRequest" }
      );
      return { cancel: true };
    }
    return {};
  },
  { urls: ["http://*/*", "https://*/*", "ws://*/*", "wss://*/*"] },
  ["blocking"]
);

browser.webRequest.onBeforeSendHeaders.addListener(
  (details) => {
    const ctxId = resolveContextSync(details);
    const headers = details.requestHeaders || [];
    const spoof = ctxId ? spoofsByContext[ctxId] : null;
    if (!spoof) return {};

    let modified = false;

    if (spoof.acceptLanguage) {
      let foundLang = false;
      for (const h of headers) {
        if (h.name.toLowerCase() === "accept-language") {
          h.value = spoof.acceptLanguage;
          foundLang = true;
          modified = true;
          break;
        }
      }
      if (!foundLang) {
        headers.push({ name: "Accept-Language", value: spoof.acceptLanguage });
        modified = true;
      }
    }

    if (spoof.userAgent) {
      for (const h of headers) {
        if (h.name.toLowerCase() === "user-agent") {
          h.value = spoof.userAgent;
          modified = true;
          break;
        }
      }
    }

    return modified ? { requestHeaders: headers } : {};
  },
  { urls: ["<all_urls>"] },
  ["blocking", "requestHeaders"]
);

function findRuleByChallenger(challenger) {
  if (!challenger || !challenger.host) return null;
  const targetHost = String(challenger.host).trim().toLowerCase();
  const targetPort = Number(challenger.port);
  for (const rule of Object.values(rulesByContext)) {
    if (!rule || rule.type === "direct" || !rule.username) continue;
    const ruleHost = normalizeProxyHost(rule.host).toLowerCase();
    if (ruleHost === targetHost && Number(rule.port) === targetPort) {
      return rule;
    }
  }
  return null;
}

browser.webRequest.onAuthRequired.addListener(
  async (details) => {
    if (!details.isProxy) return {};
    const ctxId = await resolveContextId(details);
    let rule = ctxId ? rulesByContext[ctxId] : null;
    if ((!rule || !rule.username) && details.challenger) {
      rule = findRuleByChallenger(details.challenger);
    }
    if (rule && rule.username) {
      return {
        authCredentials: {
          username: rule.username,
          password: rule.password || ""
        }
      };
    }
    return {};
  },
  { urls: ["<all_urls>"] },
  ["blocking"]
);


