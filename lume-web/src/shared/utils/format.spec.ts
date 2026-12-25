import { describe, expect, it } from "vitest";
import { formatDateTime, formatFileSize } from "./format";

describe("format utilities", () => {
  it("formats file sizes accurately across units", () => {
    expect(formatFileSize(0)).toBe("0 B");
    expect(formatFileSize(512)).toBe("512 B");
    expect(formatFileSize(1536)).toBe("1.5 KB");
    expect(formatFileSize(1024 * 1024 * 2)).toBe("2.0 MB");
  });

  it("handles empty and valid timestamps safely", () => {
    expect(formatDateTime(null)).toBe("—");
    expect(formatDateTime("invalid")).toBe("invalid");
    expect(formatDateTime("2026-12-04T06:00:00Z")).toContain("2026");
  });
});
