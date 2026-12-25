import { describe, expect, it } from "vitest";
import { toEntityId, toEntityIdOrRoot, toEntityIds } from "./id";

describe("entity id precision helpers", () => {
  it("converts safe integers to numbers while preserving 64-bit Snowflake IDs as strings", () => {
    expect(toEntityId("42")).toBe(42);
    expect(toEntityId("1892345678901234567")).toBe("1892345678901234567");
    expect(toEntityId("")).toBeNull();
    expect(toEntityId(null)).toBeNull();
  });

  it("handles root defaults and array normalization", () => {
    expect(toEntityIdOrRoot("")).toBe(0);
    expect(toEntityIdOrRoot("1892345678901234567")).toBe("1892345678901234567");
    expect(toEntityIds(["1", "1892345678901234567", ""])).toEqual([1, "1892345678901234567"]);
  });
});
