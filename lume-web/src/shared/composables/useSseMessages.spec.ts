import { describe, expect, it } from "vitest";
import { computeReconnectDelayMs, normalizeSseBuffer } from "./useSseMessages";

describe("useSseMessages helpers", () => {
  it("applies exponential backoff with cap and jitter", () => {
    expect(computeReconnectDelayMs(0, 0)).toBe(3_000);
    expect(computeReconnectDelayMs(1, 0)).toBe(6_000);
    expect(computeReconnectDelayMs(2, 0)).toBe(12_000);
    expect(computeReconnectDelayMs(5, 0)).toBe(60_000);
    expect(computeReconnectDelayMs(0, 0.5)).toBe(3_500);
  });

  it("normalizes CRLF split across chunk boundaries", () => {
    const first = normalizeSseBuffer('event: message\r\ndata: {"id":1}\r');
    expect(first.events).toEqual([]);
    const second = normalizeSseBuffer(`${first.remainder}\n\r\nevent: ping`);
    expect(second.events).toEqual(['event: message\ndata: {"id":1}']);
    expect(second.remainder).toBe("event: ping");
  });
});
