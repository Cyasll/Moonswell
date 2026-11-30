import { SITE_CONFIG } from "../site-config.js";
import { applyLanguage, getDictionary, resolveInitialLang } from "./i18n.js";

let currentLang = resolveInitialLang();
let activeLightboxKey = null;

/* ==========================================================================
   1. Two-State Color Scheme Toggle (modern-web-guidance: dark-mode-toggle)
   ========================================================================== */

const COLOR_SCHEME_KEY = "color-scheme";
const darkMediaQuery = window.matchMedia("(prefers-color-scheme: dark)");
const motionQuery = window.matchMedia("(prefers-reduced-motion: no-preference)");

function prefersMotion() {
  return motionQuery.matches;
}

function getMetaColorScheme() {
  return document.querySelector('meta[name="color-scheme"]');
}

function readStoredScheme() {
  try {
    const value = localStorage.getItem(COLOR_SCHEME_KEY);
    return value === "light" || value === "dark" ? value : null;
  } catch (_) {
    return null;
  }
}

function applySchemeMeta(storedValue) {
  const meta = getMetaColorScheme();
  if (!meta) return;
  meta.content = storedValue ?? "light dark";
}

function initThemeToggle() {
  const button = document.getElementById("theme-toggle");
  if (!button) return;

  applySchemeMeta(readStoredScheme());

  button.addEventListener("click", () => {
    const systemScheme = darkMediaQuery.matches ? "dark" : "light";
    const stored = readStoredScheme();
    const currentRendered = stored ?? systemScheme;
    const target = currentRendered === "dark" ? "light" : "dark";

    const applyChange = () => {
      let nextStored = null;
      if (target !== systemScheme) {
        nextStored = target;
        try {
          localStorage.setItem(COLOR_SCHEME_KEY, target);
        } catch (_) {}
      } else {
        try {
          localStorage.removeItem(COLOR_SCHEME_KEY);
        } catch (_) {}
      }
      applySchemeMeta(nextStored);
    };

    const canWipe =
      typeof document.startViewTransition === "function" && prefersMotion();
    if (!canWipe) {
      applyChange();
      return;
    }

    /* Circular wipe expanding from the toggle button */
    const rect = button.getBoundingClientRect();
    const x = rect.left + rect.width / 2;
    const y = rect.top + rect.height / 2;
    const radius = Math.hypot(
      Math.max(x, window.innerWidth - x),
      Math.max(y, window.innerHeight - y)
    );
    const root = document.documentElement;
    root.classList.add("theme-vt");
    const transition = document.startViewTransition(applyChange);
    transition.ready
      .then(() => {
        root.animate(
          {
            clipPath: [`circle(0px at ${x}px ${y}px)`, `circle(${radius}px at ${x}px ${y}px)`],
          },
          {
            duration: 650,
            easing: "cubic-bezier(0.2, 0, 0, 1)",
            pseudoElement: "::view-transition-new(root)",
          }
        );
      })
      .catch(() => {});
    transition.finished.finally(() => root.classList.remove("theme-vt"));
  });

  window.addEventListener("storage", (event) => {
    if (event.key === COLOR_SCHEME_KEY) {
      const value = event.newValue === "light" || event.newValue === "dark" ? event.newValue : null;
      applySchemeMeta(value);
    }
  });
}

/* ==========================================================================
   2. Centralized Repository & Release State Renderer (site-config.js)
   ========================================================================== */

function renderSiteConfig(dict) {
  for (const el of document.querySelectorAll("[data-config-version]")) {
    el.textContent = SITE_CONFIG.version;
  }

  const releaseUrl = SITE_CONFIG.releaseReady ? SITE_CONFIG.links.releaseLatest.trim() : "";
  const isLive = Boolean(releaseUrl);

  const navCta = document.getElementById("nav-download-cta");
  if (navCta) {
    const label = navCta.querySelector("[data-download-label]");
    if (isLive) {
      navCta.href = releaseUrl;
      navCta.target = "_blank";
      navCta.rel = "noopener noreferrer";
      navCta.classList.add("is-live");
      if (label) label.textContent = dict.nav.downloadReady;
    } else {
      navCta.href = "#notes";
      navCta.removeAttribute("target");
      navCta.removeAttribute("rel");
      navCta.classList.remove("is-live");
      if (label) label.textContent = dict.nav.downloadPending;
    }
  }

  const heroCta = document.getElementById("hero-download-cta");
  const heroDownloadNote = document.getElementById("hero-download-note");
  if (heroCta) {
    const label = heroCta.querySelector("[data-download-label]");
    if (isLive) {
      heroCta.href = releaseUrl;
      heroCta.target = "_blank";
      heroCta.rel = "noopener noreferrer";
      heroCta.classList.remove("is-pending");
      if (label) label.textContent = dict.hero.ctaDownloadReady;
    } else {
      heroCta.href = "#notes";
      heroCta.removeAttribute("target");
      heroCta.removeAttribute("rel");
      heroCta.classList.add("is-pending");
      if (label) label.textContent = dict.hero.ctaDownloadPending;
    }
  }

  if (heroDownloadNote) {
    heroDownloadNote.textContent = isLive ? dict.hero.ctaReadyNote : dict.hero.ctaPendingNote;
  }

  const footerList = document.getElementById("footer-links-list");
  const footerBadge = document.getElementById("footer-pending-badge");
  if (footerList) {
    footerList.replaceChildren();
    const keys = ["repository", "releaseLatest", "readme", "privacy", "brandPolicy"];
    let anyActive = false;

    for (const key of keys) {
      const li = document.createElement("li");
      const href = SITE_CONFIG.releaseReady ? (SITE_CONFIG.links[key] || "").trim() : "";
      const text = dict.footer.linkLabels[key];

      if (href) {
        anyActive = true;
        const a = document.createElement("a");
        a.href = href;
        a.target = "_blank";
        a.rel = "noopener noreferrer";
        a.textContent = text;
        li.appendChild(a);
      } else {
        const span = document.createElement("span");
        span.className = "footer-link-pending";
        span.textContent = text;
        li.appendChild(span);
      }
      footerList.appendChild(li);
    }

    if (footerBadge) {
      footerBadge.hidden = anyActive;
    }
  }
}

/* ==========================================================================
   3. Interactive Moon-Phase & Tide-Ripple Thinking Level Slider
   ========================================================================== */

// Shadow-disc x positions from level 0 (new moon) to 5 (full moon)
const MOON_SHADOW_CX = [18, 22, 26, 30, 35, 48];

function syncThinkingWidget(dict) {
  const widget = document.getElementById("moon-widget");
  const slider = document.getElementById("thinking-range");
  if (!widget || !slider) return;

  const level = Math.max(0, Math.min(5, Number(slider.value || 0)));
  const ratio = level / 5;
  const info = dict.craft.thinking.levels[level];

  widget.dataset.level = String(level);
  widget.style.setProperty("--moon-level", String(level));
  widget.style.setProperty("--moon-ratio", String(ratio));

  /* Sync custom properties for slider guide fallback when typed attr() is unsupported */
  slider.style.setProperty("--attr-min", slider.min || "0");
  slider.style.setProperty("--attr-max", slider.max || "5");
  slider.style.setProperty("--control-value", String(level));
  if (info) {
    slider.setAttribute("aria-valuetext", `${info.title} (${info.badge})`);
  }

  const shadowDisc = document.getElementById("moon-shadow-disc");
  if (shadowDisc) {
    shadowDisc.setAttribute("cx", String(MOON_SHADOW_CX[level]));
  }

  const titleEl = document.getElementById("moon-level-title");
  const descEl = document.getElementById("moon-level-desc");
  const badgeEl = document.getElementById("moon-level-badge");
  if (info) {
    if (titleEl) titleEl.textContent = info.title;
    if (descEl) descEl.textContent = info.desc;
    if (badgeEl) badgeEl.textContent = info.badge;
  }

  for (const btn of widget.querySelectorAll("[data-level-pick]")) {
    const isActive = Number(btn.dataset.levelPick) === level;
    btn.classList.toggle("is-active", isActive);
    btn.setAttribute("aria-pressed", String(isActive));
  }
}

function initThinkingPlayground() {
  const widget = document.getElementById("moon-widget");
  const slider = document.getElementById("thinking-range");
  if (!widget || !slider) return;

  slider.addEventListener("input", () => {
    syncThinkingWidget(getDictionary(currentLang));
  });

  for (const btn of widget.querySelectorAll("[data-level-pick]")) {
    btn.addEventListener("click", () => {
      slider.value = btn.dataset.levelPick || "5";
      syncThinkingWidget(getDictionary(currentLang));
    });
  }

  for (const styleBtn of widget.querySelectorAll("[data-capsule-style]")) {
    styleBtn.addEventListener("click", () => {
      const style = styleBtn.dataset.capsuleStyle === "dot" ? "dot" : "moon";
      widget.dataset.style = style;
      for (const other of widget.querySelectorAll("[data-capsule-style]")) {
        const active = other === styleBtn;
        other.classList.toggle("is-active", active);
        other.setAttribute("aria-pressed", String(active));
      }
    });
  }
}

/* ==========================================================================
   4. Native <dialog> Lightbox (light-dismiss + top-layer exit fallback)
   ========================================================================== */

let supportsDisplayTransition;
function canTransitionDisplay() {
  if (supportsDisplayTransition !== undefined) return supportsDisplayTransition;
  if (!window.CSS?.supports?.("transition-behavior", "allow-discrete") || !document.body) {
    return false;
  }
  const probe = document.createElement("div");
  probe.style.cssText = "transition: display 1s allow-discrete !important; display: block;";
  document.body.appendChild(probe);
  getComputedStyle(probe).display;
  probe.style.display = "none";
  supportsDisplayTransition = getComputedStyle(probe).display === "block";
  probe.remove();
  return supportsDisplayTransition;
}

function supportsTopLayerExit() {
  return Boolean(window.CSS?.supports?.("overlay", "auto")) && canTransitionDisplay();
}

async function closeDialogSmoothly(dialog) {
  if (!dialog.open) return;

  if (!supportsTopLayerExit()) {
    if (dialog.hasAttribute("data-closing")) return;
    dialog.setAttribute("data-closing", "");
    const animations = dialog.getAnimations({ subtree: true });
    if (animations.length > 0) {
      await Promise.race([
        Promise.allSettled(animations.map((a) => a.finished)),
        new Promise((resolve) => setTimeout(resolve, 600)),
      ]);
    }
    if (!dialog.hasAttribute("data-closing")) return;
    dialog.removeAttribute("data-closing");
  }

  dialog.close();
}

function populateLightbox(key, dict) {
  const media = dict.media[key];
  if (!media) return;

  const img = document.getElementById("lightbox-image");
  const title = document.getElementById("lightbox-title");
  const caption = document.getElementById("lightbox-caption");

  if (img) {
    img.src = media.src;
    img.alt = media.alt;
  }
  if (title) title.textContent = media.title;
  if (caption) caption.textContent = media.caption;
}

function initLightbox() {
  const dialog = document.getElementById("lightbox");
  const closeBtn = document.getElementById("lightbox-close");
  if (!dialog) return;

  for (const trigger of document.querySelectorAll("[data-lightbox-key]")) {
    trigger.addEventListener("click", () => {
      const key = trigger.dataset.lightboxKey;
      if (!key) return;
      activeLightboxKey = key;
      populateLightbox(key, getDictionary(currentLang));
      dialog.removeAttribute("data-closing");
      if (!dialog.open) {
        dialog.showModal();
      }
    });
  }

  closeBtn?.addEventListener("click", () => {
    closeDialogSmoothly(dialog);
  });

  dialog.addEventListener("cancel", (event) => {
    if (!supportsTopLayerExit()) {
      event.preventDefault();
      closeDialogSmoothly(dialog);
    }
  });

  dialog.addEventListener("close", () => {
    activeLightboxKey = null;
    dialog.removeAttribute("data-closing");
  });

  /* Mandatory Safari fallback for <dialog closedby="any"> */
  if (!("closedBy" in HTMLDialogElement.prototype)) {
    dialog.addEventListener("click", (event) => {
      if (event.target !== dialog) return;
      const rect = dialog.getBoundingClientRect();
      const inside =
        rect.top <= event.clientY &&
        event.clientY <= rect.top + rect.height &&
        rect.left <= event.clientX &&
        event.clientX <= rect.left + rect.width;
      if (inside) return;
      closeDialogSmoothly(dialog);
    });
  }
}

/* ==========================================================================
   5. Video Lazy-Loading Fallback & Step Timeline Sync
   ========================================================================== */

function initLazyVideoFallback() {
  const supportsLazyMedia = Object.hasOwn(HTMLMediaElement.prototype, "loading");
  if (supportsLazyMedia) return;

  const lazyVideos = document.querySelectorAll('video[loading="lazy"]');
  if (lazyVideos.length === 0 || !("IntersectionObserver" in window)) return;

  const observer = new IntersectionObserver(
    (entries, obs) => {
      for (const entry of entries) {
        if (!entry.isIntersecting) continue;
        const video = entry.target;
        if (video.dataset.poster) {
          video.poster = video.dataset.poster;
          delete video.dataset.poster;
        }
        if (video.dataset.preload) {
          video.preload = video.dataset.preload;
          delete video.dataset.preload;
        }
        video.load();
        obs.unobserve(video);
      }
    },
    { rootMargin: "240px 0px" }
  );

  for (const video of lazyVideos) {
    if (video.hasAttribute("poster")) {
      video.dataset.poster = video.getAttribute("poster");
      video.removeAttribute("poster");
    }
    if (video.hasAttribute("preload") && video.getAttribute("preload") !== "none") {
      video.dataset.preload = video.getAttribute("preload");
    }
    video.preload = "none";
    observer.observe(video);
  }
}

function isTimeSeekable(video, targetTime) {
  if (!video.seekable || video.seekable.length === 0) return false;
  for (let i = 0; i < video.seekable.length; i += 1) {
    if (targetTime >= video.seekable.start(i) && targetTime <= video.seekable.end(i)) {
      return true;
    }
  }
  return false;
}

function initPhoneUseTimeline() {
  const video = document.getElementById("phone-use-video");
  const buttons = Array.from(document.querySelectorAll("#phone-use-timeline .step-btn"));
  if (!video || buttons.length === 0) return;

  let pendingSeekTime = null;

  function setActiveButton(activeBtn) {
    for (const btn of buttons) {
      if (btn === activeBtn) {
        btn.setAttribute("aria-current", "step");
      } else {
        btn.removeAttribute("aria-current");
      }
    }
  }

  function flushPendingSeek() {
    if (pendingSeekTime === null) return false;
    if (video.readyState < 1) return false;
    if (!isTimeSeekable(video, pendingSeekTime)) return false;

    const target = pendingSeekTime;
    pendingSeekTime = null;
    video.currentTime = target;
    return true;
  }

  function startPlayback() {
    const playPromise = video.play();
    if (playPromise && typeof playPromise.catch === "function") {
      playPromise.catch(() => {});
    }
  }

  for (const eventName of ["loadedmetadata", "loadeddata", "canplay", "progress"]) {
    video.addEventListener(eventName, () => {
      flushPendingSeek();
    });
  }

  for (const btn of buttons) {
    btn.addEventListener("click", () => {
      const seekTime = Number(btn.dataset.seek || 0);
      setActiveButton(btn);
      pendingSeekTime = seekTime;

      if (video.dataset.poster) {
        video.poster = video.dataset.poster;
        delete video.dataset.poster;
      }

      if (flushPendingSeek()) {
        startPlayback();
        return;
      }

      video.preload = "auto";
      if (video.readyState === 0) {
        video.load();
      }
      startPlayback();
    });
  }

  video.addEventListener("timeupdate", () => {
    if (pendingSeekTime !== null) {
      if (!flushPendingSeek()) return;
    }
    const t = video.currentTime;
    const matched =
      buttons.find((btn) => {
        const start = Number(btn.dataset.seek || 0);
        const end = Number(btn.dataset.end || 99);
        return t >= start && t < end;
      }) || buttons[buttons.length - 1];
    if (matched) setActiveButton(matched);
  });
}

/* ==========================================================================
   6. Motion: reveals, count-up, ripple, tilt, scroll-spy, video FX
   ========================================================================== */

function animateCount(el) {
  const target = Number(el.dataset.count);
  if (!Number.isFinite(target)) return;
  const decimals = Number(el.dataset.decimals || 0);
  const suffix = el.dataset.suffix || "";
  const duration = 1200;
  const start = performance.now();

  function tick(now) {
    const t = Math.min(1, (now - start) / duration);
    const eased = 1 - Math.pow(1 - t, 3);
    el.textContent = `${(target * eased).toFixed(decimals)}${suffix}`;
    if (t < 1) requestAnimationFrame(tick);
  }

  el.textContent = `${(0).toFixed(decimals)}${suffix}`;
  requestAnimationFrame(tick);
}

function initReveal() {
  const items = Array.from(document.querySelectorAll(".reveal-on-scroll"));
  const motionOn = document.documentElement.classList.contains("motion-ok");

  if (!motionOn || !("IntersectionObserver" in window)) {
    for (const item of items) item.classList.add("is-visible");
    return;
  }

  const observer = new IntersectionObserver(
    (entries, obs) => {
      for (const entry of entries) {
        if (!entry.isIntersecting) continue;
        const el = entry.target;
        el.classList.add("is-visible");
        obs.unobserve(el);

        for (const counter of el.querySelectorAll("[data-count]")) {
          setTimeout(() => animateCount(counter), 520);
        }
      }
    },
    { threshold: 0.14, rootMargin: "0px 0px -6% 0px" }
  );

  for (const item of items) observer.observe(item);
}

function initRipples() {
  const selector =
    ".m3-btn,.m3-chip,.m3-tonal-btn,.m3-nav-cta,.m3-icon-btn,.m3-seg-btn,.moon-tick-btn,.text-action-btn,.step-btn";

  document.addEventListener("pointerdown", (event) => {
    if (!prefersMotion() || event.button !== 0) return;
    const host = event.target instanceof Element ? event.target.closest(selector) : null;
    if (!host) return;

    const rect = host.getBoundingClientRect();
    const size =
      Math.hypot(
        Math.max(event.clientX - rect.left, rect.right - event.clientX),
        Math.max(event.clientY - rect.top, rect.bottom - event.clientY)
      ) * 2;

    const ripple = document.createElement("span");
    ripple.className = "ripple";
    ripple.setAttribute("aria-hidden", "true");
    ripple.style.cssText = `width:${size}px;height:${size}px;left:${
      event.clientX - rect.left - size / 2
    }px;top:${event.clientY - rect.top - size / 2}px`;
    host.appendChild(ripple);
    ripple.addEventListener("animationend", () => ripple.remove(), { once: true });
  });
}

function initHeroTilt() {
  if (!window.matchMedia("(hover: hover) and (pointer: fine)").matches) return;
  const stage = document.querySelector(".hero-stage");
  const target = stage?.querySelector(".device-figure--hero .device-bezel-wrap");
  if (!stage || !target) return;

  let frame = 0;
  stage.addEventListener("pointermove", (event) => {
    if (!prefersMotion()) return;
    const rect = stage.getBoundingClientRect();
    const nx = Math.max(-1, Math.min(1, (event.clientX - (rect.left + rect.width / 2)) / (rect.width / 2)));
    const ny = Math.max(-1, Math.min(1, (event.clientY - (rect.top + rect.height / 2)) / (rect.height / 2)));
    cancelAnimationFrame(frame);
    frame = requestAnimationFrame(() => {
      target.style.setProperty("--ry", `${(nx * 8).toFixed(2)}deg`);
      target.style.setProperty("--rx", `${(-ny * 6).toFixed(2)}deg`);
    });
  });

  stage.addEventListener("pointerleave", () => {
    cancelAnimationFrame(frame);
    target.style.setProperty("--rx", "0deg");
    target.style.setProperty("--ry", "0deg");
  });
}

function initScrollSpy() {
  if (!("IntersectionObserver" in window)) return;
  const links = Array.from(document.querySelectorAll('.m3-nav-pill a[href^="#"]'));
  const sections = new Map();
  for (const link of links) {
    const section = document.querySelector(link.getAttribute("href"));
    if (section) sections.set(section, link);
  }

  const observer = new IntersectionObserver(
    (entries) => {
      for (const entry of entries) {
        if (!entry.isIntersecting) continue;
        for (const link of links) link.removeAttribute("aria-current");
        sections.get(entry.target)?.setAttribute("aria-current", "location");
      }
    },
    { rootMargin: "-45% 0px -50% 0px" }
  );

  for (const section of sections.keys()) observer.observe(section);
}

function initVideoFx() {
  const video = document.getElementById("phone-use-video");
  const frame = document.querySelector(".device-frame--video");
  const buttons = Array.from(document.querySelectorAll("#phone-use-timeline .step-btn"));
  if (!video || buttons.length === 0) return;

  let raf = 0;

  function updateProgress() {
    const t = video.currentTime;
    for (const btn of buttons) {
      const start = Number(btn.dataset.seek || 0);
      const end = Number(btn.dataset.end || start + 1);
      const p = t <= start ? 0 : t >= end ? 1 : (t - start) / (end - start);
      btn.style.setProperty("--p", p.toFixed(3));
      btn.classList.toggle("is-done", p >= 1);
    }
  }

  function loop() {
    updateProgress();
    raf = requestAnimationFrame(loop);
  }

  video.addEventListener("play", () => {
    frame?.classList.add("is-playing");
    cancelAnimationFrame(raf);
    raf = requestAnimationFrame(loop);
  });

  for (const eventName of ["pause", "ended"]) {
    video.addEventListener(eventName, () => {
      frame?.classList.remove("is-playing");
      cancelAnimationFrame(raf);
      updateProgress();
    });
  }

  video.addEventListener("seeked", updateProgress);
  updateProgress();
}

/* ==========================================================================
   7. Language Switcher & Bootstrap
   ========================================================================== */

function initLanguageToggle() {
  const button = document.getElementById("lang-toggle");
  if (!button) return;

  button.addEventListener("click", () => {
    currentLang = currentLang === "zh-CN" ? "en" : "zh-CN";
    const dict = applyLanguage(currentLang, { persist: true });
    renderSiteConfig(dict);
    syncThinkingWidget(dict);
    if (activeLightboxKey) {
      populateLightbox(activeLightboxKey, dict);
    }
  });
}

function init() {
  document.documentElement.classList.add("js-ready");
  initThemeToggle();
  initLazyVideoFallback();
  const dict = applyLanguage(currentLang, { persist: false });
  renderSiteConfig(dict);
  initThinkingPlayground();
  syncThinkingWidget(dict);
  initLightbox();
  initPhoneUseTimeline();
  initLanguageToggle();
  initReveal();
  initRipples();
  initHeroTilt();
  initScrollSpy();
  initVideoFx();
}

init();
