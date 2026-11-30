import { CONTENT_ZH } from "./content.zh-CN.js";
import { CONTENT_EN } from "./content.en.js";

const DICTIONARIES = {
  "zh-CN": CONTENT_ZH,
  en: CONTENT_EN,
};

const STORAGE_KEY = "moonswell-lang";

function getByPath(obj, path) {
  return path.split(".").reduce((acc, part) => (acc == null ? undefined : acc[part]), obj);
}

export function resolveInitialLang() {
  const params = new URLSearchParams(window.location.search);
  const queryLang = params.get("lang");
  if (queryLang === "en" || queryLang === "zh-CN") {
    return queryLang;
  }

  try {
    const saved = localStorage.getItem(STORAGE_KEY);
    if (saved === "en" || saved === "zh-CN") {
      return saved;
    }
  } catch (_) {}

  return "zh-CN";
}

export function getDictionary(lang) {
  return DICTIONARIES[lang] || CONTENT_ZH;
}

export function applyLanguage(lang, { persist = false } = {}) {
  const dict = getDictionary(lang);
  document.documentElement.lang = dict.lang;
  document.title = dict.meta.title;

  const descMeta = document.querySelector('meta[name="description"]');
  if (descMeta) {
    descMeta.setAttribute("content", dict.meta.description);
  }

  for (const el of document.querySelectorAll("[data-i18n]")) {
    const value = getByPath(dict, el.dataset.i18n);
    if (typeof value === "string") {
      el.textContent = value;
    }
  }

  for (const el of document.querySelectorAll("[data-i18n-aria-label]")) {
    const value = getByPath(dict, el.dataset.i18nAriaLabel);
    if (typeof value === "string") {
      el.setAttribute("aria-label", value);
    }
  }

  for (const img of document.querySelectorAll("[data-i18n-alt]")) {
    const value = getByPath(dict, img.dataset.i18nAlt);
    if (typeof value === "string") {
      img.alt = value;
    }
  }

  for (const img of document.querySelectorAll("[data-media-alt]")) {
    const media = dict.media[img.dataset.mediaAlt];
    if (media) {
      img.alt = media.alt;
    }
  }

  for (const trigger of document.querySelectorAll("[data-lightbox-key]")) {
    const media = dict.media[trigger.dataset.lightboxKey];
    if (media && !trigger.classList.contains("text-action-btn")) {
      trigger.setAttribute("aria-label", `${dict.a11y.openFullscreenPrefix}${media.title}`);
    }
  }

  const langBtn = document.getElementById("lang-toggle");
  if (langBtn) {
    langBtn.setAttribute("aria-label", dict.a11y.switchLang);
  }

  syncVideoCaptions(dict.lang);

  if (persist) {
    try {
      localStorage.setItem(STORAGE_KEY, dict.lang);
    } catch (_) {}

    try {
      const url = new URL(window.location.href);
      if (dict.lang === "zh-CN") {
        url.searchParams.delete("lang");
      } else {
        url.searchParams.set("lang", dict.lang);
      }
      window.history.replaceState(null, "", url.toString());
    } catch (_) {}
  }

  return dict;
}

function syncVideoCaptions(lang) {
  const video = document.getElementById("phone-use-video");
  if (!video) return;

  const applyTracks = () => {
    if (!video.textTracks) return;
    for (const track of video.textTracks) {
      if (track.kind !== "captions") continue;
      const isMatch = track.language === lang || (lang === "en" && track.language.startsWith("en"));
      track.mode = isMatch ? "showing" : "disabled";
    }
  };

  applyTracks();
  if (video.readyState < 1) {
    video.addEventListener("loadedmetadata", applyTracks, { once: true });
  }
}
