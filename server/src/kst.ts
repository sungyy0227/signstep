const DAY_MS = 86400000;
const KST_OFFSET_MS = 9 * 3600000;
export function kstDay(nowMs: number): number {
  return Math.floor((nowMs + KST_OFFSET_MS) / DAY_MS);
}
export function nextKstMidnight(nowMs: number): number {
  return (kstDay(nowMs) + 1) * DAY_MS - KST_OFFSET_MS;
}
