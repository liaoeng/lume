import { beforeEach, describe, expect, it } from "vitest";
import { useTheme } from "./useTheme";

describe("useTheme composable", () => {
  beforeEach(() => {
    localStorage.clear();
    document.documentElement.removeAttribute("data-theme");
    document.documentElement.classList.remove("dark");
  });

  it("switches theme presets and color mode on document root", () => {
    const { setTheme, setMode, toggleMode, theme, mode } = useTheme();

    setTheme("teal");
    expect(theme.value).toBe("teal");
    expect(document.documentElement.getAttribute("data-theme")).toBe("teal");

    setMode("dark");
    expect(mode.value).toBe("dark");
    expect(document.documentElement.classList.contains("dark")).toBe(true);

    toggleMode();
    expect(mode.value).toBe("light");
    expect(document.documentElement.classList.contains("dark")).toBe(false);
  });
});
