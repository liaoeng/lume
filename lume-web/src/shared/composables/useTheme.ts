import { ref } from "vue";

export type ThemePreset = "champagne" | "graphite" | "teal";
export type ColorMode = "light" | "dark";

export interface ThemeMeta {
  id: ThemePreset;
  label: string;
  swatch: string;
  description: string;
}

export const THEME_PRESETS: ThemeMeta[] = [
  { id: "champagne", label: "暖香槟金", swatch: "#B89356", description: "默认暖光质感" },
  { id: "graphite", label: "极简石墨", swatch: "#18181B", description: "克制中性高对比" },
  { id: "teal", label: "雾霭青", swatch: "#0D9488", description: "清澈通透冷光" },
];

const THEME_KEY = "lume_theme_preset";
const MODE_KEY = "lume_color_mode";

const theme = ref<ThemePreset>("champagne");
const mode = ref<ColorMode>("light");
let initialized = false;

function applyDomState() {
  const root = document.documentElement;
  root.setAttribute("data-theme", theme.value);
  root.classList.toggle("dark", mode.value === "dark");
}

export function initTheme() {
  if (initialized) {
    return;
  }
  initialized = true;
  const savedTheme = localStorage.getItem(THEME_KEY) as ThemePreset | null;
  if (savedTheme && THEME_PRESETS.some((item) => item.id === savedTheme)) {
    theme.value = savedTheme;
  }
  const savedMode = localStorage.getItem(MODE_KEY) as ColorMode | null;
  if (savedMode === "light" || savedMode === "dark") {
    mode.value = savedMode;
  } else if (window.matchMedia?.("(prefers-color-scheme: dark)").matches) {
    mode.value = "dark";
  }
  applyDomState();
}

export function useTheme() {
  initTheme();

  function setTheme(next: ThemePreset) {
    theme.value = next;
    localStorage.setItem(THEME_KEY, next);
    applyDomState();
  }

  function setMode(next: ColorMode) {
    mode.value = next;
    localStorage.setItem(MODE_KEY, next);
    applyDomState();
  }

  function toggleMode() {
    setMode(mode.value === "dark" ? "light" : "dark");
  }

  return {
    theme,
    mode,
    presets: THEME_PRESETS,
    setTheme,
    setMode,
    toggleMode,
  };
}
