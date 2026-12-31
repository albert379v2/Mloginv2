(() => {
  if (window.__mloginPageShieldInstalled) return;
  window.__mloginPageShieldInstalled = true;

  const defaultCfg = {
    antiFingerprint: true,
    blockWebRtc: true,
    hardwareConcurrency: 8,
    webglVendor: "Qualcomm",
    webglRenderer: "Adreno (TM) 650, or similar",
    seed: 0,
    geoMode: "PROMPT",
    geoLatitude: null,
    geoLongitude: null,
    canvasMode: "REAL",
    webglImageMode: "REAL",
    webglMetaMode: "MASK",
    audioMode: "NOISE"
  };

  const cfg = Object.assign({}, defaultCfg, window.__mloginPreSpoof || {});
  let geoConfigVersion = 0;
  const geoPermNotifiers = new Set();
  window.addEventListener("__mloginCfg", (ev) => {
    try {
      if (ev && typeof ev.detail === "string") {
        const next = JSON.parse(ev.detail);
        const geoChanged =
          (Object.prototype.hasOwnProperty.call(next, "geoMode") && next.geoMode !== cfg.geoMode) ||
          (Object.prototype.hasOwnProperty.call(next, "geoLatitude") && next.geoLatitude !== cfg.geoLatitude) ||
          (Object.prototype.hasOwnProperty.call(next, "geoLongitude") && next.geoLongitude !== cfg.geoLongitude);
        Object.assign(cfg, next);
        if (geoChanged) {
          geoConfigVersion++;
          geoPermNotifiers.forEach((fn) => {
            try { fn(); } catch (e) {}
          });
        }
      }
    } catch (e) {}
  });

  function mulberry32(a) {
    let t = a >>> 0;
    return function() {
      t += 0x6D2B79F5;
      let r = Math.imul(t ^ (t >>> 15), 1 | t);
      r ^= r + Math.imul(r ^ (r >>> 7), 61 | r);
      return ((r ^ (r >>> 14)) >>> 0) / 4294967296;
    };
  }

  function applyDeterministicCanvasNoise(imgData, seed, width, height) {
    const data = imgData.data;
    const totalPixels = Math.floor(data.length / 4);
    if (totalPixels <= 0) return;
    const rng = mulberry32((Number(seed) ^ (width * 73856093) ^ (height * 19349663)) >>> 0);
    const steps = Math.min(24, totalPixels);
    for (let i = 0; i < steps; i++) {
      const pIdx = Math.floor(rng() * totalPixels) * 4;
      if (data[pIdx + 3] === 0) continue;
      const channel = Math.floor(rng() * 3);
      const delta = rng() > 0.5 ? 1 : -1;
      const cur = data[pIdx + channel];
      data[pIdx + channel] = cur === 255 ? 254 : (cur === 0 ? 1 : cur + delta);
    }
  }

  function formatFirefoxRenderer(raw) {
    const trimmed = String(raw || "").trim();
    if (!trimmed) return "";
    return /,\s*or similar$/i.test(trimmed) ? trimmed : `${trimmed}, or similar`;
  }

  function applyDeterministicPixelNoise(pixels, seed, width, height) {
    if (!pixels || typeof pixels.length !== "number" || pixels.length < 4) return;
    const totalPixels = Math.floor(pixels.length / 4);
    if (totalPixels <= 0) return;
    const rng = mulberry32((Number(seed) ^ ((width || 1) * 2654435761) ^ ((height || 1) * 83492791)) >>> 0);
    const steps = Math.min(16, totalPixels);
    for (let i = 0; i < steps; i++) {
      const pIdx = Math.floor(rng() * totalPixels) * 4;
      if (pixels[pIdx + 3] === 0) continue;
      const channel = Math.floor(rng() * 3);
      const delta = rng() > 0.5 ? 1 : -1;
      const cur = pixels[pIdx + channel];
      pixels[pIdx + channel] = cur === 255 ? 254 : (cur === 0 ? 1 : cur + delta);
    }
  }

  function patchWindow(win) {
    try {
      if (!win || win.__mloginWindowPatched) return;
      win.__mloginWindowPatched = true;

      const fnToStringMap = new WeakMap();
      const origFnToString = (win.Function && win.Function.prototype && typeof win.Function.prototype.toString === "function")
        ? win.Function.prototype.toString
        : null;
      const sampleNativeStr = (() => {
        try {
          return origFnToString ? origFnToString.call(origFnToString) : "";
        } catch (e) {
          return "";
        }
      })();
      const nativeTail = sampleNativeStr.indexOf("{\n") >= 0
        ? "() {\n    [native code]\n}"
        : "() { [native code] }";

      const markNative = (fn, name) => {
        if (typeof fn !== "function") return fn;
        const label = typeof name === "string" ? name : (fn.name || "");
        try {
          Object.defineProperty(fn, "name", { value: label, configurable: true });
        } catch (e) {}
        try {
          fnToStringMap.set(fn, "function " + label + nativeTail);
        } catch (e) {}
        return fn;
      };

      if (origFnToString) {
        const wrappedToString = function() {
          if (fnToStringMap.has(this)) {
            return fnToStringMap.get(this);
          }
          return origFnToString.apply(this, arguments);
        };
        markNative(wrappedToString, "toString");
        try {
          Object.defineProperty(win.Function.prototype, "toString", {
            value: wrappedToString,
            writable: true,
            enumerable: false,
            configurable: true
          });
        } catch (e) {}
      }

      const defGetter = (proto, prop, getter) => {
        if (!proto) return;
        const origDesc = Object.getOwnPropertyDescriptor(proto, prop);
        const getterFn = markNative(function() {
          return getter(this, origDesc);
        }, "get " + prop);
        try {
          Object.defineProperty(proto, prop, {
            get: getterFn,
            enumerable: origDesc ? origDesc.enumerable : true,
            configurable: true
          });
        } catch (e) {}
      };

      const hasExplicitLocale = (locales) =>
        locales !== undefined && locales !== null &&
        !(Array.isArray(locales) && locales.length === 0);
      const effectiveLocales = (locales) =>
        (!hasExplicitLocale(locales) && cfg.localeCode) ? cfg.localeCode : locales;

      // Locale & Navigator
      if (win.Navigator && win.Navigator.prototype) {
        const NavP = win.Navigator.prototype;
        defGetter(NavP, "language", (self, orig) => {
          if (cfg.localeCode) return cfg.localeCode;
          return orig && orig.get ? orig.get.call(self) : "en-US";
        });
        defGetter(NavP, "languages", (self, orig) => {
          if (cfg.localeCode) {
            const base = cfg.localeCode.split("-")[0];
            return Object.freeze(base && base !== cfg.localeCode ? [cfg.localeCode, base] : [cfg.localeCode]);
          }
          return orig && orig.get ? orig.get.call(self) : ["en-US", "en"];
        });
        defGetter(NavP, "webdriver", (self, orig) => {
          if (cfg.antiFingerprint) return false;
          return orig && orig.get ? orig.get.call(self) : false;
        });
        defGetter(NavP, "platform", (self, orig) => {
          if (cfg.antiFingerprint && cfg.platform) return cfg.platform;
          return orig && orig.get ? orig.get.call(self) : "Linux armv8l";
        });
        defGetter(NavP, "hardwareConcurrency", (self, orig) => {
          if (cfg.antiFingerprint && cfg.hardwareConcurrency > 0) return cfg.hardwareConcurrency;
          return orig && orig.get ? orig.get.call(self) : 8;
        });
      }

      // Per-profile timezone & Intl locale alignment (keeps Intl, Date offset,
      // Date.prototype formatting/getters, Date(), and multi-arg new Date aligned)
      if (win.Intl && win.Intl.DateTimeFormat && win.Intl.DateTimeFormat.prototype) {
        const OrigDTF = win.Intl.DateTimeFormat;
        const origResolved = OrigDTF.prototype.resolvedOptions;
        const OrigDate = win.Date;
        const origGetTime = OrigDate && OrigDate.prototype ? OrigDate.prototype.getTime : null;
        const origSetTime = OrigDate && OrigDate.prototype ? OrigDate.prototype.setTime : null;
        const origOffset = OrigDate && OrigDate.prototype ? OrigDate.prototype.getTimezoneOffset : null;
        const MONTH_SHORT = ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"];
        const WEEKDAY_TO_INDEX = { Sun: 0, Mon: 1, Tue: 2, Wed: 3, Thu: 4, Fri: 5, Sat: 6 };
        const dtfCache = new Map();

        const getFormatter = (tz) => {
          if (dtfCache.has(tz)) return dtfCache.get(tz);
          try {
            const fmt = new OrigDTF("en-US", {
              timeZone: tz,
              era: "short",
              hour12: false,
              hourCycle: "h23",
              weekday: "short",
              year: "numeric",
              month: "2-digit",
              day: "2-digit",
              hour: "2-digit",
              minute: "2-digit",
              second: "2-digit",
              timeZoneName: "long"
            });
            dtfCache.set(tz, fmt);
            return fmt;
          } catch (e) {
            dtfCache.set(tz, null);
            return null;
          }
        };

        const hasExplicitTzInString = (str) => {
          const s = String(str || "").trim();
          if (!s) return true;
          if (/^[+-]?\d{4,6}(-\d{2}(-\d{2})?)?$/.test(s)) return true;
          if (/(?:Z|[+-]\d{2}:?\d{2}|\b(?:UTC|GMT|[ECMP][SD]T)\b)\s*$/i.test(s)) return true;
          if (/\bGMT[+-]\d{2,4}\b/i.test(s)) return true;
          return false;
        };

        const getZonedParts = (dateOrMs, tz) => {
          try {
            const ms = typeof dateOrMs === "number" ? dateOrMs : origGetTime.call(dateOrMs);
            if (!Number.isFinite(ms)) return null;
            const fmt = getFormatter(tz);
            if (!fmt) return null;
            const parts = fmt.formatToParts(new OrigDate(ms));
            const map = {};
            for (const p of parts) map[p.type] = p.value;
            let year = Number(map.year);
            if (map.era && /^b/i.test(map.era) && Number.isFinite(year)) {
              year = 1 - year;
            }
            const month = Number(map.month);
            const day = Number(map.day);
            const hourRaw = Number(map.hour);
            const hour = hourRaw === 24 ? 0 : hourRaw;
            const minute = Number(map.minute);
            const second = Number(map.second);
            if (
              !Number.isFinite(year) || !Number.isFinite(month) || !Number.isFinite(day) ||
              !Number.isFinite(hour) || !Number.isFinite(minute) || !Number.isFinite(second)
            ) {
              return null;
            }
            const asUtcDate = new OrigDate(0);
            asUtcDate.setUTCFullYear(year, month - 1, day);
            asUtcDate.setUTCHours(hour, minute, second, 0);
            const truncatedMs = Math.floor(ms / 1000) * 1000;
            const offsetMin = Math.round((truncatedMs - origGetTime.call(asUtcDate)) / 60000);
            const weekdayStr = map.weekday || "";
            const weekdayIdx = Object.prototype.hasOwnProperty.call(WEEKDAY_TO_INDEX, weekdayStr)
              ? WEEKDAY_TO_INDEX[weekdayStr]
              : asUtcDate.getUTCDay();
            return {
              year: year,
              month: month,
              day: day,
              hour: hour,
              minute: minute,
              second: second,
              weekday: weekdayStr || ["Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"][weekdayIdx],
              weekdayIdx: weekdayIdx,
              offsetMin: offsetMin,
              tzName: map.timeZoneName || tz
            };
          } catch (e) {
            return null;
          }
        };

        const pad2 = (n) => (n < 10 ? "0" + n : String(n));
        const pad4 = (n) => {
          if (n < 0) return "-" + String(Math.abs(n)).padStart(4, "0");
          return String(n).padStart(4, "0");
        };
        const formatGmtOffset = (offsetMin) => {
          const sign = offsetMin <= 0 ? "+" : "-";
          const abs = Math.abs(offsetMin);
          return "GMT" + sign + pad2(Math.floor(abs / 60)) + pad2(abs % 60);
        };
        const formatDatePart = (zp) =>
          zp.weekday + " " + MONTH_SHORT[zp.month - 1] + " " + pad2(zp.day) + " " + pad4(zp.year);
        const formatTimePart = (zp) =>
          pad2(zp.hour) + ":" + pad2(zp.minute) + ":" + pad2(zp.second) + " " +
          formatGmtOffset(zp.offsetMin) + " (" + zp.tzName + ")";

        if (origResolved) {
          OrigDTF.prototype.resolvedOptions = markNative(function() {
            const res = origResolved.call(this);
            if (cfg.timezone && !this.__mloginHasExplicitTz) {
              res.timeZone = cfg.timezone;
            }
            return res;
          }, "resolvedOptions");
        }

        const WrappedDTF = function(locales, options) {
          const hasExplicit = options && options.timeZone !== undefined;
          const nextOpts = (cfg.timezone && !hasExplicit)
            ? Object.assign({}, options || {}, { timeZone: cfg.timezone })
            : options;
          const nextLocales = effectiveLocales(locales);
          let inst;
          try {
            inst = new OrigDTF(nextLocales, nextOpts);
          } catch (e) {
            inst = new OrigDTF(locales, nextOpts);
          }
          try {
            Object.defineProperty(inst, "__mloginHasExplicitTz", { value: !!hasExplicit });
          } catch (e) {}
          return inst;
        };
        WrappedDTF.prototype = OrigDTF.prototype;
        WrappedDTF.supportedLocalesOf = markNative(
          OrigDTF.supportedLocalesOf.bind(OrigDTF),
          "supportedLocalesOf"
        );
        markNative(WrappedDTF, "DateTimeFormat");
        try {
          win.Intl.DateTimeFormat = WrappedDTF;
        } catch (e) {}

        if (OrigDate && OrigDate.prototype && origGetTime && origOffset) {
          const DateP = OrigDate.prototype;

          DateP.getTimezoneOffset = markNative(function() {
            const ms = origGetTime.call(this);
            if (cfg.timezone && Number.isFinite(ms)) {
              const zp = getZonedParts(ms, cfg.timezone);
              if (zp !== null) return zp.offsetMin;
            }
            return origOffset.call(this);
          }, "getTimezoneOffset");

          const origToString = DateP.toString;
          if (origToString) {
            DateP.toString = markNative(function() {
              const ms = origGetTime.call(this);
              if (cfg.timezone && Number.isFinite(ms)) {
                const zp = getZonedParts(ms, cfg.timezone);
                if (zp !== null) return formatDatePart(zp) + " " + formatTimePart(zp);
              }
              return origToString.call(this);
            }, "toString");
          }

          const origToDateString = DateP.toDateString;
          if (origToDateString) {
            DateP.toDateString = markNative(function() {
              const ms = origGetTime.call(this);
              if (cfg.timezone && Number.isFinite(ms)) {
                const zp = getZonedParts(ms, cfg.timezone);
                if (zp !== null) return formatDatePart(zp);
              }
              return origToDateString.call(this);
            }, "toDateString");
          }

          const origToTimeString = DateP.toTimeString;
          if (origToTimeString) {
            DateP.toTimeString = markNative(function() {
              const ms = origGetTime.call(this);
              if (cfg.timezone && Number.isFinite(ms)) {
                const zp = getZonedParts(ms, cfg.timezone);
                if (zp !== null) return formatTimePart(zp);
              }
              return origToTimeString.call(this);
            }, "toTimeString");
          }

          const wrapLocaleMethod = (methodName) => {
            const origMethod = DateP[methodName];
            if (!origMethod) return;
            DateP[methodName] = markNative(function(locales, options) {
              const ms = origGetTime.call(this);
              if (Number.isFinite(ms)) {
                const nextLocales = effectiveLocales(locales);
                const hasExplicit = options && typeof options === "object" && options.timeZone !== undefined;
                const shouldAddTz = !!(cfg.timezone && !hasExplicit && (options === undefined || options === null || typeof options === "object"));
                const shouldAddLocale = nextLocales !== locales;
                if (shouldAddTz || shouldAddLocale) {
                  const nextOpts = shouldAddTz
                    ? Object.assign({}, options || {}, { timeZone: cfg.timezone })
                    : options;
                  try {
                    return origMethod.call(this, nextLocales, nextOpts);
                  } catch (e) {}
                }
              }
              return origMethod.apply(this, arguments);
            }, methodName);
          };
          wrapLocaleMethod("toLocaleString");
          wrapLocaleMethod("toLocaleDateString");
          wrapLocaleMethod("toLocaleTimeString");

          const wrapLocalGetter = (methodName, extractor) => {
            const origGetter = DateP[methodName];
            if (!origGetter) return;
            DateP[methodName] = markNative(function() {
              const ms = origGetTime.call(this);
              if (cfg.timezone && Number.isFinite(ms)) {
                const zp = getZonedParts(ms, cfg.timezone);
                if (zp !== null) return extractor(zp);
              }
              return origGetter.call(this);
            }, methodName);
          };
          wrapLocalGetter("getFullYear", (zp) => zp.year);
          wrapLocalGetter("getYear", (zp) => zp.year - 1900);
          wrapLocalGetter("getMonth", (zp) => zp.month - 1);
          wrapLocalGetter("getDate", (zp) => zp.day);
          wrapLocalGetter("getDay", (zp) => zp.weekdayIdx);
          wrapLocalGetter("getHours", (zp) => zp.hour);
          wrapLocalGetter("getMinutes", (zp) => zp.minute);
          wrapLocalGetter("getSeconds", (zp) => zp.second);

          const adjustLocalMsToTz = (t0, tz) => {
            if (!tz || !Number.isFinite(t0)) return t0;
            const realOff = origOffset.call(new OrigDate(t0));
            const zp1 = getZonedParts(t0, tz);
            if (zp1 === null || zp1.offsetMin === realOff) return t0;
            let adjusted = t0 + (zp1.offsetMin - realOff) * 60000;
            const zp2 = getZonedParts(adjusted, tz);
            if (zp2 !== null && zp2.offsetMin !== zp1.offsetMin) {
              adjusted = t0 + (zp2.offsetMin - realOff) * 60000;
            }
            return adjusted;
          };

          const origParse = OrigDate.parse;
          if (typeof origParse === "function") {
            const wrappedParse = markNative(function(dateStr) {
              const t0 = origParse.apply(OrigDate, arguments);
              if (
                cfg.timezone &&
                arguments.length >= 1 &&
                typeof dateStr === "string" &&
                Number.isFinite(t0) &&
                !hasExplicitTzInString(dateStr)
              ) {
                return adjustLocalMsToTz(t0, cfg.timezone);
              }
              return t0;
            }, "parse");
            try {
              Object.defineProperty(OrigDate, "parse", {
                value: wrappedParse,
                writable: true,
                enumerable: false,
                configurable: true
              });
            } catch (e) {}
          }

          if (typeof win.Proxy === "function" && origSetTime) {
            try {
              const WrappedDate = new win.Proxy(OrigDate, {
                apply: function() {
                  return DateP.toString.call(new OrigDate());
                },
                construct: function(target, args, newTarget) {
                  const inst = Reflect.construct(target, args, newTarget);
                  if (cfg.timezone) {
                    const needsAdjust =
                      args.length >= 2 ||
                      (args.length === 1 && typeof args[0] === "string" && !hasExplicitTzInString(args[0]));
                    if (needsAdjust) {
                      const t0 = origGetTime.call(inst);
                      const adjusted = adjustLocalMsToTz(t0, cfg.timezone);
                      if (adjusted !== t0) {
                        origSetTime.call(inst, adjusted);
                      }
                    }
                  }
                  return inst;
                }
              });
              markNative(WrappedDate, "Date");
              win.Date = WrappedDate;
              try {
                Object.defineProperty(DateP, "constructor", {
                  value: WrappedDate,
                  writable: true,
                  enumerable: false,
                  configurable: true
                });
              } catch (e) {}
            } catch (e) {}
          }
        }

        const wrapIntlCtor = (ctorName) => {
          if (!win.Intl || typeof win.Intl[ctorName] !== "function") return;
          const OrigCtor = win.Intl[ctorName];
          const WrappedCtor = function(locales, options) {
            const nextLocales = effectiveLocales(locales);
            try {
              return new OrigCtor(nextLocales, options);
            } catch (e) {
              return new OrigCtor(locales, options);
            }
          };
          WrappedCtor.prototype = OrigCtor.prototype;
          if (typeof OrigCtor.supportedLocalesOf === "function") {
            WrappedCtor.supportedLocalesOf = markNative(
              OrigCtor.supportedLocalesOf.bind(OrigCtor),
              "supportedLocalesOf"
            );
          }
          markNative(WrappedCtor, ctorName);
          try {
            win.Intl[ctorName] = WrappedCtor;
          } catch (e) {}
        };
        wrapIntlCtor("NumberFormat");
        wrapIntlCtor("RelativeTimeFormat");
        wrapIntlCtor("PluralRules");
        wrapIntlCtor("Collator");
        wrapIntlCtor("ListFormat");
        wrapIntlCtor("DisplayNames");
        wrapIntlCtor("Segmenter");
      }

      // Screen dimensions & DPR
      if (win.Screen && win.Screen.prototype) {
        const ScrP = win.Screen.prototype;
        defGetter(ScrP, "width", (self, orig) =>
          (cfg.antiFingerprint && cfg.screenWidth > 0) ? cfg.screenWidth : (orig && orig.get ? orig.get.call(self) : 393)
        );
        defGetter(ScrP, "height", (self, orig) =>
          (cfg.antiFingerprint && cfg.screenHeight > 0) ? cfg.screenHeight : (orig && orig.get ? orig.get.call(self) : 873)
        );
        defGetter(ScrP, "availWidth", (self, orig) =>
          (cfg.antiFingerprint && cfg.screenWidth > 0) ? cfg.screenWidth : (orig && orig.get ? orig.get.call(self) : 393)
        );
        defGetter(ScrP, "availHeight", (self, orig) =>
          (cfg.antiFingerprint && cfg.screenHeight > 0) ? cfg.screenHeight : (orig && orig.get ? orig.get.call(self) : 873)
        );
      }

      defGetter(win, "devicePixelRatio", (self, orig) =>
        (cfg.antiFingerprint && cfg.pixelRatio > 0) ? cfg.pixelRatio : (orig && orig.get ? orig.get.call(self) : 2.75)
      );

      // WebGL Vendor / Renderer (Firefox reports ", or similar" on both
      // gl.RENDERER (7937) and UNMASKED_RENDERER_WEBGL (37446), and keeps
      // gl.VENDOR (7936) as "Mozilla").
      const patchWebGL = (Proto) => {
        if (!Proto || !Proto.prototype) return;
        if (Proto.prototype.getParameter) {
          const origGetParam = Proto.prototype.getParameter;
          Proto.prototype.getParameter = markNative(function(param) {
            if (cfg.antiFingerprint && cfg.webglMetaMode !== "REAL") {
              if (param === 37445 && cfg.webglVendor) return cfg.webglVendor;
              if ((param === 37446 || param === 7937) && cfg.webglRenderer) {
                return formatFirefoxRenderer(cfg.webglRenderer);
              }
            }
            return origGetParam.apply(this, arguments);
          }, "getParameter");
        }
        if (Proto.prototype.readPixels) {
          const origReadPixels = Proto.prototype.readPixels;
          Proto.prototype.readPixels = markNative(function(x, y, width, height, format, type, pixels) {
            const ret = origReadPixels.apply(this, arguments);
            try {
              if (
                cfg.antiFingerprint &&
                cfg.webglImageMode === "NOISE" &&
                cfg.seed &&
                pixels &&
                typeof Uint8Array === "function" &&
                pixels instanceof Uint8Array
              ) {
                applyDeterministicPixelNoise(pixels, cfg.seed, Number(width) || 0, Number(height) || 0);
              }
            } catch (e) {}
            return ret;
          }, "readPixels");
        }
      };
      patchWebGL(win.WebGLRenderingContext);
      patchWebGL(win.WebGL2RenderingContext);

      // Canvas mode: REAL (default, untouched), NOISE (deterministic seed), BLOCK (empty transparent)
      if (win.HTMLCanvasElement && win.HTMLCanvasElement.prototype) {
        const origToDataURL = win.HTMLCanvasElement.prototype.toDataURL;
        const origToBlob = win.HTMLCanvasElement.prototype.toBlob;

        const makeBlankClone = (canvas) => {
          try {
            const clone = win.document.createElement("canvas");
            clone.width = canvas.width;
            clone.height = canvas.height;
            return clone;
          } catch (e) {
            return null;
          }
        };

        const makeNoisyClone = (canvas) => {
          if (!cfg.antiFingerprint || cfg.canvasMode !== "NOISE" || !cfg.seed || canvas.width <= 0 || canvas.height <= 0) {
            return null;
          }
          try {
            const ctx2d = canvas.getContext("2d");
            if (!ctx2d) return null;
            const clone = win.document.createElement("canvas");
            clone.width = canvas.width;
            clone.height = canvas.height;
            const cloneCtx = clone.getContext("2d");
            if (!cloneCtx) return null;
            cloneCtx.drawImage(canvas, 0, 0);
            const img = cloneCtx.getImageData(0, 0, clone.width, clone.height);
            applyDeterministicCanvasNoise(img, cfg.seed, clone.width, clone.height);
            cloneCtx.putImageData(img, 0, 0);
            return clone;
          } catch (e) {
            return null;
          }
        };

        win.HTMLCanvasElement.prototype.toDataURL = markNative(function() {
          if (cfg.antiFingerprint && cfg.canvasMode === "BLOCK") {
            const blank = makeBlankClone(this);
            if (blank) return origToDataURL.apply(blank, arguments);
            return "data:,";
          }
          const clone = makeNoisyClone(this);
          if (clone) return origToDataURL.apply(clone, arguments);
          return origToDataURL.apply(this, arguments);
        }, "toDataURL");

        if (origToBlob) {
          win.HTMLCanvasElement.prototype.toBlob = markNative(function() {
            if (cfg.antiFingerprint && cfg.canvasMode === "BLOCK") {
              const blank = makeBlankClone(this);
              if (blank) return origToBlob.apply(blank, arguments);
            }
            const clone = makeNoisyClone(this);
            if (clone) return origToBlob.apply(clone, arguments);
            return origToBlob.apply(this, arguments);
          }, "toBlob");
        }
      }

      if (win.CanvasRenderingContext2D && win.CanvasRenderingContext2D.prototype) {
        const origGetImageData = win.CanvasRenderingContext2D.prototype.getImageData;
        win.CanvasRenderingContext2D.prototype.getImageData = markNative(function() {
          const img = origGetImageData.apply(this, arguments);
          if (cfg.antiFingerprint && img && img.data) {
            if (cfg.canvasMode === "BLOCK") {
              try {
                img.data.fill(0);
              } catch (e) {}
            } else if (cfg.canvasMode === "NOISE" && cfg.seed && this.canvas && this.canvas.width > 0 && this.canvas.height > 0) {
              try {
                applyDeterministicCanvasNoise(img, cfg.seed, this.canvas.width, this.canvas.height);
              } catch (e) {}
            }
          }
          return img;
        }, "getImageData");
      }

      // AudioBuffer deterministic noise (skipped when audioMode === "REAL")
      if (win.AudioBuffer && win.AudioBuffer.prototype && win.AudioBuffer.prototype.getChannelData) {
        const origGetChannelData = win.AudioBuffer.prototype.getChannelData;
        const noisyBuffers = new WeakSet();
        win.AudioBuffer.prototype.getChannelData = markNative(function(channel) {
          const data = origGetChannelData.apply(this, arguments);
          if (cfg.antiFingerprint && cfg.audioMode === "NOISE" && cfg.seed && data && data.length > 0 && !noisyBuffers.has(data)) {
            noisyBuffers.add(data);
            try {
              const rng = mulberry32((Number(cfg.seed) + Number(channel || 0) * 31337) >>> 0);
              const count = Math.min(16, data.length);
              for (let i = 0; i < count; i++) {
                const idx = Math.floor(rng() * data.length);
                data[idx] = data[idx] + (rng() - 0.5) * 1e-6;
              }
            } catch (e) {}
          }
          return data;
        }, "getChannelData");
      }

      // WebRTC blocking / leak guard
      const wrapRtc = (propName) => {
        const OrigRtc = win[propName];
        if (!OrigRtc) return;
        const GuardedRtc = function(...args) {
          if (cfg.blockWebRtc) {
            throw new win.DOMException("The request is not allowed by the user agent or the platform in the current context.", "NotAllowedError");
          }
          return new OrigRtc(...args);
        };
        GuardedRtc.prototype = OrigRtc.prototype;
        markNative(GuardedRtc, propName);
        try {
          win[propName] = GuardedRtc;
        } catch (e) {}
      };
      wrapRtc("RTCPeerConnection");
      wrapRtc("webkitRTCPeerConnection");
      wrapRtc("mozRTCPeerConnection");

      // Per-profile Geolocation & Permissions spoofing (never leaks real GPS
      // when geoMode is BLOCK or valid spoofed coordinates are configured)
      const hasSpoofedGeo = () =>
        typeof cfg.geoLatitude === "number" &&
        typeof cfg.geoLongitude === "number" &&
        Number.isFinite(cfg.geoLatitude) &&
        Number.isFinite(cfg.geoLongitude) &&
        cfg.geoLatitude >= -90 && cfg.geoLatitude <= 90 &&
        cfg.geoLongitude >= -180 && cfg.geoLongitude <= 180;

      const makeGeoError = (code, message) => ({
        code: code,
        message: message,
        PERMISSION_DENIED: 1,
        POSITION_UNAVAILABLE: 2,
        TIMEOUT: 3
      });

      const makeGeoPosition = () => ({
        coords: {
          latitude: cfg.geoLatitude,
          longitude: cfg.geoLongitude,
          accuracy: 25 + (Math.abs(Number(cfg.seed) || 0) % 40),
          altitude: null,
          altitudeAccuracy: null,
          heading: null,
          speed: null
        },
        timestamp: Date.now()
      });

      let geoDecision = null;
      let geoDecisionVersion = geoConfigVersion;
      let geoAskSeq = 0;
      let geoAskInFlight = false;
      let geoAskWaiters = [];
      const pendingGeoAsks = new Map();
      const geoPermUpdaters = [];
      const currentGeoPermState = () => {
        if (cfg.geoMode === "BLOCK") return "denied";
        if (cfg.geoMode === "ALLOW" && hasSpoofedGeo()) return "granted";
        if (hasSpoofedGeo()) {
          syncGeoDecisionVersion();
          return geoDecision || "prompt";
        }
        return null;
      };
      const notifyGeoPermStatuses = () => {
        const nextState = currentGeoPermState();
        if (!nextState) return;
        for (let i = 0; i < geoPermUpdaters.length; i++) {
          try {
            geoPermUpdaters[i](nextState);
          } catch (e) {}
        }
      };
      geoPermNotifiers.add(notifyGeoPermStatuses);

      const syncGeoDecisionVersion = () => {
        if (geoDecisionVersion !== geoConfigVersion) {
          geoDecisionVersion = geoConfigVersion;
          geoDecision = null;
        }
      };

      const flushGeoWaiters = (outcome) => {
        const waiters = geoAskWaiters;
        geoAskWaiters = [];
        geoAskInFlight = false;
        for (let i = 0; i < waiters.length; i++) {
          try {
            waiters[i](outcome);
          } catch (e) {}
        }
      };

      try {
        win.addEventListener("__mloginGeoAnswer", (ev) => {
          try {
            if (!ev || typeof ev.detail !== "string") return;
            const payload = JSON.parse(ev.detail);
            const cb = pendingGeoAsks.get(payload.id);
            if (!cb) return;
            pendingGeoAsks.delete(payload.id);
            cb(payload.allowed ? "granted" : "denied");
          } catch (e) {}
        });
      } catch (e) {}

      const askGeoPermission = (cb) => {
        syncGeoDecisionVersion();
        if (geoDecision === "granted" || geoDecision === "denied") {
          const cached = geoDecision;
          win.setTimeout(() => cb(cached), 0);
          return;
        }
        geoAskWaiters.push(cb);
        if (geoAskInFlight) return;
        geoAskInFlight = true;
        const id = ++geoAskSeq;
        const reqVersion = geoConfigVersion;
        let settled = false;
        let timeoutId = null;
        const finish = (outcome) => {
          if (settled) return;
          settled = true;
          pendingGeoAsks.delete(id);
          if (timeoutId !== null) {
            try { win.clearTimeout(timeoutId); } catch (e) {}
            timeoutId = null;
          }
          if (reqVersion === geoConfigVersion && (outcome === "granted" || outcome === "denied")) {
            geoDecisionVersion = reqVersion;
            geoDecision = outcome;
            notifyGeoPermStatuses();
          }
          flushGeoWaiters(outcome);
        };
        pendingGeoAsks.set(id, finish);
        const origin = (win.location && win.location.origin) ? win.location.origin : "";
        try {
          win.dispatchEvent(new win.CustomEvent("__mloginGeoAsk", {
            detail: JSON.stringify({ id: id, origin: origin })
          }));
        } catch (e) {
          finish("denied");
          return;
        }
        try {
          timeoutId = win.setTimeout(() => finish("timeout"), 60000);
        } catch (e) {}
      };

      const geoTarget = (win.Geolocation && win.Geolocation.prototype)
        ? win.Geolocation.prototype
        : (win.navigator && win.navigator.geolocation ? win.navigator.geolocation : null);

      if (geoTarget) {
        const origGetCurrent = geoTarget.getCurrentPosition;
        const origWatch = geoTarget.watchPosition;
        const origClear = geoTarget.clearWatch;
        let nextVirtualWatchId = 100000;
        const watchRegistry = new Map();

        const resolveSpoofedGeo = (successCb, errorCb, watchEntry) => {
          const mode = cfg.geoMode || "PROMPT";
          if (mode === "BLOCK") {
            const t = win.setTimeout(() => {
              if (watchEntry) watchEntry.timer = null;
              if (watchEntry && watchEntry.cleared) return;
              if (typeof errorCb === "function") {
                errorCb(makeGeoError(1, "User denied Geolocation"));
              }
            }, 0);
            if (watchEntry) watchEntry.timer = t;
            return;
          }
          if (mode === "ALLOW") {
            const t = win.setTimeout(() => {
              if (watchEntry) watchEntry.timer = null;
              if (watchEntry && watchEntry.cleared) return;
              if (typeof successCb === "function") {
                successCb(makeGeoPosition());
              }
            }, 0);
            if (watchEntry) watchEntry.timer = t;
            return;
          }
          askGeoPermission((outcome) => {
            if (watchEntry && watchEntry.cleared) return;
            if (outcome === "granted") {
              if (typeof successCb === "function") {
                successCb(makeGeoPosition());
              }
            } else if (typeof errorCb === "function") {
              if (outcome === "timeout") {
                errorCb(makeGeoError(3, "Geolocation permission request timed out"));
              } else {
                errorCb(makeGeoError(1, "User denied Geolocation"));
              }
            }
          });
        };

        geoTarget.getCurrentPosition = markNative(function(successCb, errorCb, options) {
          if (cfg.geoMode === "BLOCK" || hasSpoofedGeo()) {
            resolveSpoofedGeo(successCb, errorCb, null);
            return;
          }
          if (typeof origGetCurrent === "function") {
            return origGetCurrent.apply(this, arguments);
          }
          if (typeof errorCb === "function") {
            win.setTimeout(() => errorCb(makeGeoError(2, "Position unavailable")), 0);
          }
        }, "getCurrentPosition");

        geoTarget.watchPosition = markNative(function(successCb, errorCb, options) {
          if (cfg.geoMode === "BLOCK" || hasSpoofedGeo()) {
            const vid = nextVirtualWatchId++;
            const entry = { native: false, timer: null, cleared: false, nativeId: null };
            watchRegistry.set(vid, entry);
            resolveSpoofedGeo(successCb, errorCb, entry);
            return vid;
          }
          if (typeof origWatch === "function") {
            const nativeId = origWatch.apply(this, arguments);
            const vid = nextVirtualWatchId++;
            watchRegistry.set(vid, { native: true, timer: null, cleared: false, nativeId: nativeId });
            return vid;
          }
          return nextVirtualWatchId++;
        }, "watchPosition");

        geoTarget.clearWatch = markNative(function(watchId) {
          const entry = watchRegistry.get(watchId);
          if (entry) {
            entry.cleared = true;
            watchRegistry.delete(watchId);
            if (entry.timer !== null) {
              try { win.clearTimeout(entry.timer); } catch (e) {}
            }
            if (entry.native && typeof origClear === "function") {
              return origClear.call(this, entry.nativeId);
            }
            return;
          }
          if (typeof origClear === "function") {
            return origClear.apply(this, arguments);
          }
        }, "clearWatch");
      }

      const permProto = (win.Permissions && win.Permissions.prototype)
        ? win.Permissions.prototype
        : (win.navigator && win.navigator.permissions ? win.navigator.permissions : null);
      if (permProto && typeof permProto.query === "function") {
        const origPermQuery = permProto.query;
        const makePermStatus = (initialState) => {
          let state = initialState;
          const changeListeners = new Set();
          const status = {
            name: "geolocation",
            get state() { return state; },
            onchange: null,
            addEventListener: function(type, fn) {
              if (type === "change" && typeof fn === "function") {
                changeListeners.add(fn);
              }
            },
            removeEventListener: function(type, fn) {
              if (type === "change") {
                changeListeners.delete(fn);
              }
            },
            dispatchEvent: function(ev) {
              if (!ev || ev.type !== "change") return false;
              if (typeof status.onchange === "function") {
                try { status.onchange.call(status, ev); } catch (e) {}
              }
              changeListeners.forEach((fn) => {
                try { fn.call(status, ev); } catch (e) {}
              });
              return true;
            }
          };
          geoPermUpdaters.push(function(nextState) {
            if (nextState === state) return;
            state = nextState;
            const ev = { type: "change", target: status, currentTarget: status };
            if (typeof status.onchange === "function") {
              try { status.onchange.call(status, ev); } catch (e) {}
            }
            changeListeners.forEach((fn) => {
              try { fn.call(status, ev); } catch (e) {}
            });
          });
          if (geoPermUpdaters.length > 16) {
            geoPermUpdaters.shift();
          }
          return status;
        };
        permProto.query = markNative(function(descriptor) {
          try {
            if (descriptor && descriptor.name === "geolocation") {
              const resolved = currentGeoPermState();
              if (resolved) {
                return win.Promise.resolve(makePermStatus(resolved));
              }
            }
          } catch (e) {}
          return origPermQuery.apply(this, arguments);
        }, "query");
      }

      // Propagate core profile consistency (timezone, Intl/locale, hardwareConcurrency,
      // platform, Function.prototype.toString) into blob: and same-origin classic Workers
      const OrigWorker = win.Worker;
      const OrigBlob = win.Blob;
      const URLCtor = win.URL;
      if (
        typeof OrigWorker === "function" &&
        typeof OrigBlob === "function" &&
        URLCtor &&
        typeof URLCtor.createObjectURL === "function" &&
        typeof URLCtor.revokeObjectURL === "function"
      ) {
        const origCreateObjectURL = URLCtor.createObjectURL;
        const origRevokeObjectURL = URLCtor.revokeObjectURL;
        const blobRegistry = new Map();
        const MAX_TRACKED_BLOBS = 64;

        URLCtor.createObjectURL = markNative(function(obj) {
          const url = origCreateObjectURL.apply(this, arguments);
          try {
            if (
              typeof url === "string" &&
              url.indexOf("blob:") === 0 &&
              obj instanceof OrigBlob &&
              (!obj.type || /javascript|ecmascript|text\/plain/i.test(obj.type))
            ) {
              if (blobRegistry.size >= MAX_TRACKED_BLOBS) {
                const oldestKey = blobRegistry.keys().next().value;
                if (oldestKey !== undefined) blobRegistry.delete(oldestKey);
              }
              blobRegistry.set(url, obj);
            }
          } catch (e) {}
          return url;
        }, "createObjectURL");

        URLCtor.revokeObjectURL = markNative(function(url) {
          try {
            if (typeof url === "string") blobRegistry.delete(url);
          } catch (e) {}
          return origRevokeObjectURL.apply(this, arguments);
        }, "revokeObjectURL");

        function applyWorkerSpoof(g, c) {
          try {
            if (!g || g.__mloginWorkerPatched) return;
            g.__mloginWorkerPatched = true;

            const fnMap = new g.WeakMap();
            const origFnToStr = (g.Function && g.Function.prototype && typeof g.Function.prototype.toString === "function")
              ? g.Function.prototype.toString
              : null;
            let sample = "";
            try { sample = origFnToStr ? origFnToStr.call(origFnToStr) : ""; } catch (e) {}
            const tail = sample.indexOf("{\n") >= 0 ? "() {\n    [native code]\n}" : "() { [native code] }";
            const mark = function(fn, name) {
              if (typeof fn !== "function") return fn;
              const label = typeof name === "string" ? name : (fn.name || "");
              try { g.Object.defineProperty(fn, "name", { value: label, configurable: true }); } catch (e) {}
              try { fnMap.set(fn, "function " + label + tail); } catch (e) {}
              return fn;
            };
            if (origFnToStr) {
              const wrappedToStr = function() {
                if (fnMap.has(this)) return fnMap.get(this);
                return origFnToStr.apply(this, arguments);
              };
              mark(wrappedToStr, "toString");
              try {
                g.Object.defineProperty(g.Function.prototype, "toString", {
                  value: wrappedToStr, writable: true, enumerable: false, configurable: true
                });
              } catch (e) {}
            }

            const defWGetter = function(proto, prop, getter) {
              if (!proto) return;
              const origDesc = g.Object.getOwnPropertyDescriptor(proto, prop);
              const fn = mark(function() { return getter(this, origDesc); }, "get " + prop);
              try {
                g.Object.defineProperty(proto, prop, {
                  get: fn,
                  enumerable: origDesc ? origDesc.enumerable : true,
                  configurable: true
                });
              } catch (e) {}
            };

            const hasExplicitLoc = function(loc) {
              return loc !== undefined && loc !== null && !(g.Array.isArray(loc) && loc.length === 0);
            };
            const effLoc = function(loc) {
              return (!hasExplicitLoc(loc) && c.localeCode) ? c.localeCode : loc;
            };

            const navProto = (g.WorkerNavigator && g.WorkerNavigator.prototype)
              ? g.WorkerNavigator.prototype
              : (g.navigator || null);
            if (navProto) {
              defWGetter(navProto, "language", function(self, orig) {
                if (c.localeCode) return c.localeCode;
                return orig && orig.get ? orig.get.call(self) : "en-US";
              });
              defWGetter(navProto, "languages", function(self, orig) {
                if (c.localeCode) {
                  const base = c.localeCode.split("-")[0];
                  return g.Object.freeze(base && base !== c.localeCode ? [c.localeCode, base] : [c.localeCode]);
                }
                return orig && orig.get ? orig.get.call(self) : ["en-US", "en"];
              });
              defWGetter(navProto, "platform", function(self, orig) {
                if (c.antiFingerprint && c.platform) return c.platform;
                return orig && orig.get ? orig.get.call(self) : "Linux armv8l";
              });
              defWGetter(navProto, "hardwareConcurrency", function(self, orig) {
                if (c.antiFingerprint && c.hardwareConcurrency > 0) return c.hardwareConcurrency;
                return orig && orig.get ? orig.get.call(self) : 8;
              });
            }

            if (g.Intl && g.Intl.DateTimeFormat && g.Intl.DateTimeFormat.prototype) {
              const OrigDTF = g.Intl.DateTimeFormat;
              const origResolved = OrigDTF.prototype.resolvedOptions;
              const OrigDate = g.Date;
              const origGetTime = OrigDate && OrigDate.prototype ? OrigDate.prototype.getTime : null;
              const origSetTime = OrigDate && OrigDate.prototype ? OrigDate.prototype.setTime : null;
              const origOffset = OrigDate && OrigDate.prototype ? OrigDate.prototype.getTimezoneOffset : null;
              const MONTH_SHORT = ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"];
              const WEEKDAY_IDX = { Sun: 0, Mon: 1, Tue: 2, Wed: 3, Thu: 4, Fri: 5, Sat: 6 };
              const dtfCache = new g.Map();

              const getFmt = function(tz) {
                if (dtfCache.has(tz)) return dtfCache.get(tz);
                try {
                  const fmt = new OrigDTF("en-US", {
                    timeZone: tz, era: "short", hour12: false, hourCycle: "h23",
                    weekday: "short", year: "numeric", month: "2-digit", day: "2-digit",
                    hour: "2-digit", minute: "2-digit", second: "2-digit", timeZoneName: "long"
                  });
                  dtfCache.set(tz, fmt);
                  return fmt;
                } catch (e) {
                  dtfCache.set(tz, null);
                  return null;
                }
              };

              const hasExpTzStr = function(str) {
                const s = String(str || "").trim();
                if (!s) return true;
                if (/^[+-]?\d{4,6}(-\d{2}(-\d{2})?)?$/.test(s)) return true;
                if (/(?:Z|[+-]\d{2}:?\d{2}|\b(?:UTC|GMT|[ECMP][SD]T)\b)\s*$/i.test(s)) return true;
                if (/\bGMT[+-]\d{2,4}\b/i.test(s)) return true;
                return false;
              };

              const getParts = function(dateOrMs, tz) {
                try {
                  const ms = typeof dateOrMs === "number" ? dateOrMs : origGetTime.call(dateOrMs);
                  if (!g.Number.isFinite(ms)) return null;
                  const fmt = getFmt(tz);
                  if (!fmt) return null;
                  const parts = fmt.formatToParts(new OrigDate(ms));
                  const m = {};
                  for (let i = 0; i < parts.length; i++) m[parts[i].type] = parts[i].value;
                  let y = g.Number(m.year);
                  if (m.era && /^b/i.test(m.era) && g.Number.isFinite(y)) y = 1 - y;
                  const mo = g.Number(m.month);
                  const d = g.Number(m.day);
                  const hrRaw = g.Number(m.hour);
                  const hr = hrRaw === 24 ? 0 : hrRaw;
                  const mi = g.Number(m.minute);
                  const sc = g.Number(m.second);
                  if (!g.Number.isFinite(y) || !g.Number.isFinite(mo) || !g.Number.isFinite(d) ||
                      !g.Number.isFinite(hr) || !g.Number.isFinite(mi) || !g.Number.isFinite(sc)) return null;
                  const asUtc = new OrigDate(0);
                  asUtc.setUTCFullYear(y, mo - 1, d);
                  asUtc.setUTCHours(hr, mi, sc, 0);
                  const trunc = g.Math.floor(ms / 1000) * 1000;
                  const offsetMin = g.Math.round((trunc - origGetTime.call(asUtc)) / 60000);
                  const wd = m.weekday || "";
                  const wdIdx = g.Object.prototype.hasOwnProperty.call(WEEKDAY_IDX, wd) ? WEEKDAY_IDX[wd] : asUtc.getUTCDay();
                  return {
                    year: y, month: mo, day: d, hour: hr, minute: mi, second: sc,
                    weekday: wd || ["Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"][wdIdx],
                    weekdayIdx: wdIdx, offsetMin: offsetMin, tzName: m.timeZoneName || tz
                  };
                } catch (e) { return null; }
              };

              const pad2 = function(n) { return n < 10 ? "0" + n : String(n); };
              const pad4 = function(n) { return n < 0 ? "-" + String(g.Math.abs(n)).padStart(4, "0") : String(n).padStart(4, "0"); };
              const fmtGmt = function(off) {
                const s = off <= 0 ? "+" : "-";
                const a = g.Math.abs(off);
                return "GMT" + s + pad2(g.Math.floor(a / 60)) + pad2(a % 60);
              };
              const fmtDate = function(zp) { return zp.weekday + " " + MONTH_SHORT[zp.month - 1] + " " + pad2(zp.day) + " " + pad4(zp.year); };
              const fmtTime = function(zp) { return pad2(zp.hour) + ":" + pad2(zp.minute) + ":" + pad2(zp.second) + " " + fmtGmt(zp.offsetMin) + " (" + zp.tzName + ")"; };

              if (origResolved) {
                OrigDTF.prototype.resolvedOptions = mark(function() {
                  const res = origResolved.call(this);
                  if (c.timezone && !this.__mloginHasExplicitTz) res.timeZone = c.timezone;
                  return res;
                }, "resolvedOptions");
              }

              const WDTF = function(locales, options) {
                const hasExpTz = options && options.timeZone !== undefined;
                const nextOpts = (c.timezone && !hasExpTz) ? g.Object.assign({}, options || {}, { timeZone: c.timezone }) : options;
                const nextLoc = effLoc(locales);
                let inst;
                try { inst = new OrigDTF(nextLoc, nextOpts); } catch (e) { inst = new OrigDTF(locales, nextOpts); }
                try { g.Object.defineProperty(inst, "__mloginHasExplicitTz", { value: !!hasExpTz }); } catch (e) {}
                return inst;
              };
              WDTF.prototype = OrigDTF.prototype;
              WDTF.supportedLocalesOf = mark(OrigDTF.supportedLocalesOf.bind(OrigDTF), "supportedLocalesOf");
              mark(WDTF, "DateTimeFormat");
              try { g.Intl.DateTimeFormat = WDTF; } catch (e) {}

              if (OrigDate && OrigDate.prototype && origGetTime && origOffset) {
                const DP = OrigDate.prototype;
                DP.getTimezoneOffset = mark(function() {
                  const ms = origGetTime.call(this);
                  if (c.timezone && g.Number.isFinite(ms)) {
                    const zp = getParts(ms, c.timezone);
                    if (zp !== null) return zp.offsetMin;
                  }
                  return origOffset.call(this);
                }, "getTimezoneOffset");
                const origToStr = DP.toString;
                if (origToStr) {
                  DP.toString = mark(function() {
                    const ms = origGetTime.call(this);
                    if (c.timezone && g.Number.isFinite(ms)) {
                      const zp = getParts(ms, c.timezone);
                      if (zp !== null) return fmtDate(zp) + " " + fmtTime(zp);
                    }
                    return origToStr.call(this);
                  }, "toString");
                }
                const origToDS = DP.toDateString;
                if (origToDS) {
                  DP.toDateString = mark(function() {
                    const ms = origGetTime.call(this);
                    if (c.timezone && g.Number.isFinite(ms)) {
                      const zp = getParts(ms, c.timezone);
                      if (zp !== null) return fmtDate(zp);
                    }
                    return origToDS.call(this);
                  }, "toDateString");
                }
                const origToTS = DP.toTimeString;
                if (origToTS) {
                  DP.toTimeString = mark(function() {
                    const ms = origGetTime.call(this);
                    if (c.timezone && g.Number.isFinite(ms)) {
                      const zp = getParts(ms, c.timezone);
                      if (zp !== null) return fmtTime(zp);
                    }
                    return origToTS.call(this);
                  }, "toTimeString");
                }
                const wrapLocM = function(name) {
                  const om = DP[name];
                  if (!om) return;
                  DP[name] = mark(function(locales, options) {
                    const ms = origGetTime.call(this);
                    if (g.Number.isFinite(ms)) {
                      const nl = effLoc(locales);
                      const hasExp = options && typeof options === "object" && options.timeZone !== undefined;
                      const addTz = !!(c.timezone && !hasExp && (options === undefined || options === null || typeof options === "object"));
                      if (addTz || nl !== locales) {
                        const no = addTz ? g.Object.assign({}, options || {}, { timeZone: c.timezone }) : options;
                        try { return om.call(this, nl, no); } catch (e) {}
                      }
                    }
                    return om.apply(this, arguments);
                  }, name);
                };
                wrapLocM("toLocaleString");
                wrapLocM("toLocaleDateString");
                wrapLocM("toLocaleTimeString");
                const wrapG = function(name, ex) {
                  const og = DP[name];
                  if (!og) return;
                  DP[name] = mark(function() {
                    const ms = origGetTime.call(this);
                    if (c.timezone && g.Number.isFinite(ms)) {
                      const zp = getParts(ms, c.timezone);
                      if (zp !== null) return ex(zp);
                    }
                    return og.call(this);
                  }, name);
                };
                wrapG("getFullYear", function(zp) { return zp.year; });
                wrapG("getYear", function(zp) { return zp.year - 1900; });
                wrapG("getMonth", function(zp) { return zp.month - 1; });
                wrapG("getDate", function(zp) { return zp.day; });
                wrapG("getDay", function(zp) { return zp.weekdayIdx; });
                wrapG("getHours", function(zp) { return zp.hour; });
                wrapG("getMinutes", function(zp) { return zp.minute; });
                wrapG("getSeconds", function(zp) { return zp.second; });

                const adjLocalMs = function(t0, tz) {
                  if (!tz || !g.Number.isFinite(t0)) return t0;
                  const rOff = origOffset.call(new OrigDate(t0));
                  const zp1 = getParts(t0, tz);
                  if (zp1 === null || zp1.offsetMin === rOff) return t0;
                  let adj = t0 + (zp1.offsetMin - rOff) * 60000;
                  const zp2 = getParts(adj, tz);
                  if (zp2 !== null && zp2.offsetMin !== zp1.offsetMin) adj = t0 + (zp2.offsetMin - rOff) * 60000;
                  return adj;
                };

                const origParseW = OrigDate.parse;
                if (typeof origParseW === "function") {
                  const wp = mark(function(ds) {
                    const t0 = origParseW.apply(OrigDate, arguments);
                    if (c.timezone && arguments.length >= 1 && typeof ds === "string" && g.Number.isFinite(t0) && !hasExpTzStr(ds)) {
                      return adjLocalMs(t0, c.timezone);
                    }
                    return t0;
                  }, "parse");
                  try { g.Object.defineProperty(OrigDate, "parse", { value: wp, writable: true, enumerable: false, configurable: true }); } catch (e) {}
                }

                if (typeof g.Proxy === "function" && origSetTime) {
                  try {
                    const WDate = new g.Proxy(OrigDate, {
                      apply: function() { return DP.toString.call(new OrigDate()); },
                      construct: function(target, args, newTarget) {
                        const inst = g.Reflect.construct(target, args, newTarget);
                        if (c.timezone) {
                          const needsAdj =
                            args.length >= 2 ||
                            (args.length === 1 && typeof args[0] === "string" && !hasExpTzStr(args[0]));
                          if (needsAdj) {
                            const t0 = origGetTime.call(inst);
                            const adj = adjLocalMs(t0, c.timezone);
                            if (adj !== t0) origSetTime.call(inst, adj);
                          }
                        }
                        return inst;
                      }
                    });
                    mark(WDate, "Date");
                    g.Date = WDate;
                    try { g.Object.defineProperty(DP, "constructor", { value: WDate, writable: true, enumerable: false, configurable: true }); } catch (e) {}
                  } catch (e) {}
                }
              }

              const wrapIC = function(name) {
                if (!g.Intl || typeof g.Intl[name] !== "function") return;
                const OC = g.Intl[name];
                const WC = function(locales, options) {
                  const nl = effLoc(locales);
                  try { return new OC(nl, options); } catch (e) { return new OC(locales, options); }
                };
                WC.prototype = OC.prototype;
                if (typeof OC.supportedLocalesOf === "function") {
                  WC.supportedLocalesOf = mark(OC.supportedLocalesOf.bind(OC), "supportedLocalesOf");
                }
                mark(WC, name);
                try { g.Intl[name] = WC; } catch (e) {}
              };
              wrapIC("NumberFormat");
              wrapIC("RelativeTimeFormat");
              wrapIC("PluralRules");
              wrapIC("Collator");
              wrapIC("ListFormat");
              wrapIC("DisplayNames");
              wrapIC("Segmenter");
            }
          } catch (e) {}
        }

        const buildWorkerBootstrap = () => {
          const snapshot = {
            timezone: cfg.timezone || "",
            localeCode: cfg.localeCode || "",
            platform: cfg.platform || "",
            hardwareConcurrency: Number(cfg.hardwareConcurrency) || 0,
            antiFingerprint: !!cfg.antiFingerprint
          };
          return "(" + applyWorkerSpoof.toString() + ")(self," + JSON.stringify(snapshot) + ");\n";
        };

        const scheduleTempRevoke = (tempUrl) => {
          try {
            win.setTimeout(() => {
              try { origRevokeObjectURL.call(URLCtor, tempUrl); } catch (e) {}
            }, 15000);
          } catch (e) {}
        };

        const buildWorkerWrapperBlob = (scriptURL, options) => {
          const urlStr = String(scriptURL || "");
          const isModule = !!(options && options.type === "module");
          if (urlStr.indexOf("blob:") === 0) {
            const origBlob = blobRegistry.get(urlStr);
            if (origBlob) {
              return new OrigBlob(
                [buildWorkerBootstrap(), origBlob],
                { type: origBlob.type || "application/javascript" }
              );
            }
          } else if (urlStr && urlStr.indexOf("data:") !== 0 && win.location && win.location.href) {
            const parsed = new URLCtor(urlStr, win.location.href);
            const isHttp = parsed.protocol === "http:" || parsed.protocol === "https:";
            if (isHttp && parsed.origin === win.location.origin) {
              const loader = isModule
                ? "\nimport(" + JSON.stringify(parsed.href) + ");\n"
                : "\nimportScripts(" + JSON.stringify(parsed.href) + ");\n";
              return new OrigBlob([buildWorkerBootstrap() + loader], { type: "application/javascript" });
            }
          }
          return null;
        };

        const wrapWorkerCtor = (ctorName, OrigCtor) => {
          if (typeof OrigCtor !== "function") return;
          const WrappedCtor = function(scriptURL, options) {
            if (!new.target) {
              throw new win.TypeError("Failed to construct '" + ctorName + "': Please use the 'new' operator.");
            }
            if (!cfg.timezone && !cfg.localeCode && !cfg.antiFingerprint) {
              return Reflect.construct(OrigCtor, arguments, new.target);
            }
            let tempUrl = null;
            try {
              const wrappedBlob = buildWorkerWrapperBlob(scriptURL, options);
              if (wrappedBlob) {
                tempUrl = origCreateObjectURL.call(URLCtor, wrappedBlob);
                const workerArgs = options === undefined ? [tempUrl] : [tempUrl, options];
                const worker = Reflect.construct(OrigCtor, workerArgs, new.target);
                scheduleTempRevoke(tempUrl);
                return worker;
              }
            } catch (e) {
              if (tempUrl) {
                try { origRevokeObjectURL.call(URLCtor, tempUrl); } catch (e2) {}
              }
            }
            return Reflect.construct(OrigCtor, arguments, new.target);
          };
          WrappedCtor.prototype = OrigCtor.prototype;
          markNative(WrappedCtor, ctorName);
          try {
            Object.defineProperty(win, ctorName, {
              value: WrappedCtor,
              writable: true,
              enumerable: false,
              configurable: true
            });
          } catch (e) {}
        };

        wrapWorkerCtor("Worker", OrigWorker);
        if (typeof win.SharedWorker === "function") {
          wrapWorkerCtor("SharedWorker", win.SharedWorker);
        }
      }

      // Propagate synchronously into dynamically created about:blank / srcdoc iframes
      if (win.HTMLIFrameElement && win.HTMLIFrameElement.prototype) {
        const cwDesc = Object.getOwnPropertyDescriptor(win.HTMLIFrameElement.prototype, "contentWindow");
        if (cwDesc && cwDesc.get) {
          Object.defineProperty(win.HTMLIFrameElement.prototype, "contentWindow", {
            get: markNative(function() {
              const subWin = cwDesc.get.call(this);
              if (subWin) patchWindow(subWin);
              return subWin;
            }, "get contentWindow"),
            enumerable: cwDesc.enumerable,
            configurable: true
          });
        }
        const cdDesc = Object.getOwnPropertyDescriptor(win.HTMLIFrameElement.prototype, "contentDocument");
        if (cdDesc && cdDesc.get) {
          Object.defineProperty(win.HTMLIFrameElement.prototype, "contentDocument", {
            get: markNative(function() {
              const subDoc = cdDesc.get.call(this);
              if (subDoc && subDoc.defaultView) patchWindow(subDoc.defaultView);
              return subDoc;
            }, "get contentDocument"),
            enumerable: cdDesc.enumerable,
            configurable: true
          });
        }
      }
    } catch (e) {}
  }

  patchWindow(window);

  try {
    window.dispatchEvent(new window.CustomEvent("__mloginShieldReady"));
  } catch (e) {}
})();
