import { describe, expect, it } from "vitest";
import { HIDE_IP_KEY, readHideIp, writeHideIp } from "@/lib/hide-ip";

function memoryStore() {
  const data = new Map<string, string>();
  return {
    getItem: (k: string) => data.get(k) ?? null,
    setItem: (k: string, v: string) => void data.set(k, v),
  };
}

describe("hide IP preference", () => {
  it("hides IPs by default", () => {
    expect(readHideIp(memoryStore())).toBe(true);
    expect(readHideIp(undefined)).toBe(true);
  });

  it("remembers that the admin turned it off, and on again", () => {
    const store = memoryStore();
    writeHideIp(store, false);
    expect(store.getItem(HIDE_IP_KEY)).toBe("false");
    expect(readHideIp(store)).toBe(false);
    writeHideIp(store, true);
    expect(readHideIp(store)).toBe(true);
  });

  it("stays hidden when storage throws", () => {
    const broken = {
      getItem: () => {
        throw new Error("blocked");
      },
      setItem: () => {
        throw new Error("blocked");
      },
    };
    expect(readHideIp(broken)).toBe(true);
    expect(() => writeHideIp(broken, false)).not.toThrow();
  });
});
