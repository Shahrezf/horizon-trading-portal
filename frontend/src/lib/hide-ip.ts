// "Hide IP addresses" on the admin audit table (G4, FR-12). A screen-sharing aid, not a
// security control: the API still returns IPs to admins. Kept in this browser only, and on
// unless the admin turned it off.

export const HIDE_IP_KEY = "horizon.admin.hideIp";

type Store = Pick<Storage, "getItem" | "setItem">;

/** True unless "false" was saved. A storage that throws (private mode) counts as hidden. */
export function readHideIp(store: Store | undefined): boolean {
  try {
    return store?.getItem(HIDE_IP_KEY) !== "false";
  } catch {
    return true;
  }
}

/** Saves the choice; ignores a storage that refuses writes. */
export function writeHideIp(store: Store | undefined, hide: boolean) {
  try {
    store?.setItem(HIDE_IP_KEY, String(hide));
  } catch {
    // The page keeps the choice in memory until it is reloaded
  }
}
