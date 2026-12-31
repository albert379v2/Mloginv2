(() => {
  if (window.__mloginProbeSent) return;
  window.__mloginProbeSent = true;

  let lastSpoof = null;

  function dispatchToPage(eventName, payload) {
    const detailStr = JSON.stringify(payload);
    try {
      if (typeof cloneInto === "function") {
        const opts = cloneInto({ detail: detailStr }, window);
        const Ctor = (window.wrappedJSObject && window.wrappedJSObject.CustomEvent) || CustomEvent;
        window.dispatchEvent(new Ctor(eventName, opts));
        return;
      }
    } catch (e) {}
    try {
      window.dispatchEvent(new CustomEvent(eventName, { detail: detailStr }));
    } catch (e) {}
  }

  function pushConfigUpdate(spoof) {
    if (!spoof) return;
    lastSpoof = spoof;
    dispatchToPage("__mloginCfg", spoof);
  }

  // Re-send latest profile config if page_shield.js initializes after probeOnce() resolved
  window.addEventListener("__mloginShieldReady", () => {
    if (lastSpoof) {
      pushConfigUpdate(lastSpoof);
    }
  });

  if (browser.runtime && browser.runtime.onMessage && browser.runtime.onMessage.addListener) {
    browser.runtime.onMessage.addListener((msg) => {
      if (!msg || msg.type !== "geoAnswer") return;
      dispatchToPage("__mloginGeoAnswer", { id: msg.id, allowed: !!msg.allowed });
    });
  }

  // Bridge PROMPT-mode geolocation requests from MAIN world to Kotlin via a
  // ticket registered in background.js so nativeMessagingFromContent never
  // has to hold an async GeckoResult open while the user answers the dialog.
  window.addEventListener("__mloginGeoAsk", (ev) => {
    try {
      if (!ev || typeof ev.detail !== "string") return;
      const req = JSON.parse(ev.detail);
      const reply = (allowed) => {
        dispatchToPage("__mloginGeoAnswer", { id: req.id, allowed: !!allowed });
      };
      const sendRequest = (ticket) => {
        const payload = {
          type: "requestGeoPermission",
          origin: req.origin || ""
        };
        if (ticket) payload.ticket = ticket;
        browser.runtime
          .sendNativeMessage("proxy_router_session", payload)
          .then((response) => {
            if (response && response.queued === true) {
              return;
            }
            if (ticket) {
              try {
                browser.runtime.sendMessage({ type: "dropGeoWaiter", ticket }).catch(() => {});
              } catch (e) {}
            }
            reply(!!(response && response.allowed));
          })
          .catch(() => {
            if (ticket) {
              try {
                browser.runtime.sendMessage({ type: "dropGeoWaiter", ticket }).catch(() => {});
              } catch (e) {}
            }
            reply(false);
          });
      };
      browser.runtime
        .sendMessage({ type: "registerGeoWaiter", id: req.id })
        .then((res) => sendRequest((res && typeof res.ticket === "string") ? res.ticket : ""))
        .catch(() => sendRequest(""));
    } catch (e) {}
  });

  function extractCheckMyIpSnapshot() {
    try {
      const body = document.body;
      if (!body) return null;
      // Preserve line breaks while normalizing wrapped IANA timezone names (e.g. "America/\nNew_York")
      const rawText = (body.innerText || body.textContent || "")
        .replace(/\r/g, "")
        .replace(/([A-Za-z_]+)\/\s+([A-Za-z_]+)/g, "$1/$2");
      const lines = rawText.split("\n").map((l) => l.replace(/\s+/g, " ").trim()).filter(Boolean);
      const compact = lines.join(" | ");

      const afterLabel = (regex, maxLookahead = 5) => {
        for (let i = 0; i < lines.length; i++) {
          if (regex.test(lines[i])) {
            const out = [];
            for (let j = i + 1; j < Math.min(lines.length, i + 1 + maxLookahead); j++) {
              out.push(lines[j]);
            }
            return out;
          }
        }
        return [];
      };

      const scoreWord = "(Excelente|Buena|Regular|Mala|Riesgosa|Pobre|Aceptable|Sospechosa|Moderada|Baja|Alta|Good|Fair|Poor|Excellent)";

      let overallScore = null;
      let overallLabel = "";
      const overallSectionMatch = compact.match(new RegExp(`Puntuaci[oó]n de reputaci[oó]n[\\s|A-Za-zÁÉÍÓÚáéíóú·]{0,120}?(\\d{1,3})[\\s|]+${scoreWord}`, "i"));
      if (overallSectionMatch) {
        const n = Number(overallSectionMatch[1]);
        if (n >= 0 && n <= 100) {
          overallScore = n;
          overallLabel = overallSectionMatch[2];
        }
      }
      if (overallScore === null) {
        const altOverall = compact.match(new RegExp(`(\\d{1,3})\\s+de\\s+100\\s*[·|]?\\s*${scoreWord}`, "i"));
        if (altOverall) {
          const n = Number(altOverall[1]);
          if (n >= 0 && n <= 100) {
            overallScore = n;
            overallLabel = altOverall[2];
          }
        }
      }

      const parseSubScore = (labelPattern) => {
        const withWord = compact.match(new RegExp(`${labelPattern}[\\s|]+${scoreWord}[\\s|]+(\\d{1,3})`, "i"));
        if (withWord) {
          const n = Number(withWord[2]);
          if (n >= 0 && n <= 100) return { label: withWord[1], score: n };
        }
        const numFirst = compact.match(new RegExp(`${labelPattern}[\\s|]+(\\d{1,3})[\\s|]+${scoreWord}`, "i"));
        if (numFirst) {
          const n = Number(numFirst[1]);
          if (n >= 0 && n <= 100) return { label: numFirst[2], score: n };
        }
        const numOnly = compact.match(new RegExp(`${labelPattern}[^0-9]{0,50}(\\d{1,3})`, "i"));
        if (numOnly) {
          const n = Number(numOnly[1]);
          if (n >= 0 && n <= 100) return { label: "", score: n };
        }
        return { label: "", score: null };
      };

      const ipRep = parseSubScore("Reputaci[oó]n de la IP");
      const brRep = parseSubScore("Reputaci[oó]n del navegador");

      const ipMatch = rawText.match(/\b((?:25[0-5]|2[0-4]\d|1?\d?\d)(?:\.(?:25[0-5]|2[0-4]\d|1?\d?\d)){3})\b/);
      const ipv6Line = lines.find((l) => /Sin direcci[oó]n IPv6/i.test(l)) || "";
      const ipv4 = ipMatch ? ipMatch[1] : "";

      let location = "";
      let isp = "";
      let connectionType = "";
      const connTypeMatch = compact.match(/(Centro de datos|Residencial|M[oó]vil|Proxy|VPN|Hosting)/i);
      if (connTypeMatch) connectionType = connTypeMatch[1];

      for (const l of lines) {
        if (!location && /,\s*(Estados Unidos|M[eé]xico|Espa[nñ]a|Colombia|Argentina|Brasil|Chile|Per[uú]|Canad[aá]|Francia|Alemania|Reino Unido|United States|Mexico|Spain|Brazil|Canada|Germany|France|United Kingdom)/i.test(l) && l.length < 80) {
          location = l.replace(/·\s*$/, "").trim();
        }
        if (!isp && /(Centro de datos|Residencial|M[oó]vil)/i.test(l) && l.includes("·")) {
          isp = l.split("·")[0].trim();
        }
      }

      const issuesMatch = rawText.match(/(\d+\s+problemas?\s+encontrados?(?:\s*·\s*[^.\n]+)?)/i);
      const issuesSummary = issuesMatch ? issuesMatch[1].trim() : "";

      const tzRegex = /((?:Africa|America|Asia|Atlantic|Australia|Europe|Indian|Pacific)\/[A-Za-z_]+(?:\/[A-Za-z_]+)?)/;
      const devLines = afterLabel(/^Tu dispositivo$/i, 5);
      const ipClockLines = afterLabel(/^Tu direcci[oó]n IP$/i, 5);
      const devTzMatch = devLines.join(" ").match(tzRegex);
      const ipTzMatch = ipClockLines.join(" ").match(tzRegex);
      const tzDiffMatch = rawText.match(/(\d+(?:[.,]\d+)?\s+horas?\s+de\s+diferencia)/i);

      const pickStatus = (labelRegex) => {
        const next = afterLabel(labelRegex, 2);
        return next.length > 0 ? next[0] : "";
      };

      const vpnProxyStatus = pickStatus(/^VPN o proxy$/i);
      const dnsLeakStatus = pickStatus(/^Fuga de DNS$/i);
      const webrtcStatus = pickStatus(/^Fuga de WebRTC$/i);
      const blacklistStatus = pickStatus(/^Listas negras$/i);
      const tzMatchStatus = pickStatus(/^Zona horaria frente a IP$/i);

      const bitsMatch = rawText.match(/~?\s*(\d{1,3}\s*bits)/i);
      const fpBits = bitsMatch ? `~${bitsMatch[1].replace(/^~\s*/, "")}` : "";
      const fpSummary = lines.find((l) => /(Firefox|Chrome|Safari)\s+\d+\s+en\s+Android/i.test(l)) || "";

      return {
        overallScore,
        overallLabel,
        ipScore: ipRep.score,
        ipLabel: ipRep.label,
        browserScore: brRep.score,
        browserLabel: brRep.label,
        issuesSummary,
        ip: ipv4,
        ipv6: ipv6Line,
        location,
        isp,
        connectionType,
        deviceClock: devLines.find((l) => /\d{1,2}:\d{2}:\d{2}/.test(l)) || devLines[0] || "",
        deviceTimezone: devTzMatch ? devTzMatch[1] : "",
        ipClock: ipClockLines.find((l) => /\d{1,2}:\d{2}:\d{2}/.test(l)) || ipClockLines[0] || "",
        ipTimezone: ipTzMatch ? ipTzMatch[1] : "",
        tzDifferenceLabel: tzDiffMatch ? tzDiffMatch[1] : "",
        vpnProxyStatus,
        dnsLeakStatus,
        webrtcStatus,
        blacklistStatus,
        tzMatchStatus,
        fingerprintBits: fpBits,
        fingerprintSummary: fpSummary,
        rawUrl: window.location ? window.location.href : ""
      };
    } catch (e) {
      return null;
    }
  }

  function startCheckMyIpPolling() {
    if (window.__mloginCheckMyIpPolling) return;
    window.__mloginCheckMyIpPolling = true;
    const isTop = (() => {
      try { return window.top === window; } catch (e) { return true; }
    })();
    if (!isTop) return;
    const host = (window.location && window.location.hostname ? window.location.hostname : "").toLowerCase();
    if (!host.endsWith("checkmyip.com")) return;

    let attempts = 0;
    const maxAttempts = 40;
    let sentFinal = false;

    const sendResult = (data) => {
      if (sentFinal) return;
      sentFinal = true;
      try {
        browser.runtime.sendNativeMessage("proxy_router_session", {
          type: "checkMyIpResult",
          isFinal: true,
          data: data || {}
        }).catch(() => {});
      } catch (e) {}
    };

    const tick = () => {
      if (sentFinal) return;
      attempts++;
      const data = extractCheckMyIpSnapshot();
      const hasScore = data && data.overallScore !== null;
      const hasPrivacy = data && (data.blacklistStatus || data.dnsLeakStatus || data.vpnProxyStatus);
      const pendingWords = /comprobando|analizando|calculando|ejecutando|checking|loading|\.\.\.|…/i;
      const privacyPending = pendingWords.test((data?.blacklistStatus || "") + " " + (data?.dnsLeakStatus || "") + " " + (data?.vpnProxyStatus || ""));
      const isComplete = !!(hasScore && hasPrivacy && !privacyPending);

      if (isComplete || attempts >= maxAttempts) {
        sendResult(data);
        return;
      }

      setTimeout(tick, 600);
    };

    const begin = () => setTimeout(tick, 1200);
    if (document.readyState === "loading") {
      document.addEventListener("DOMContentLoaded", begin, { once: true });
      setTimeout(begin, 3000);
    } else {
      begin();
    }
  }

  const probeOnce = (retriesLeft) => {
    try {
      browser.runtime
        .sendNativeMessage("proxy_router_session", {
          type: "probe",
          href: window.location ? window.location.href : ""
        })
        .then((response) => {
          if (response && response.spoof) {
            pushConfigUpdate(response.spoof);
          }
          if (response && response.isCheckMyIpProbe) {
            startCheckMyIpPolling();
          }
          if (response && response.contextId) {
            return browser.runtime.sendMessage({
              type: "bindTab",
              contextId: response.contextId
            });
          }
        })
        .catch(() => {
          if (retriesLeft > 0) {
            setTimeout(() => probeOnce(retriesLeft - 1), 350);
          }
        });
    } catch (e) {
      if (retriesLeft > 0) {
        setTimeout(() => probeOnce(retriesLeft - 1), 350);
      }
    }
  };
  probeOnce(2);
})();
