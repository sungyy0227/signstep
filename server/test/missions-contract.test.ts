import { it, expect } from "vitest";
import { MISSIONS, MISSION_VERSION } from "../src/missions";
import taxonomy from "../src/taxonomy.json";
import catalog from "../../android/data/src/main/assets/missions/catalog.json";
import en from "../../android/data/src/main/assets/missions/en.json";
import ja from "../../android/data/src/main/assets/missions/ja.json";
import baseline from "./fixtures/mission-criteria.json";
it("mission IDs, taxonomy IDs and language packs match", () => {
  expect(catalog.version).toBe(MISSION_VERSION);
  expect(catalog.missions.map((x) => x.id).sort()).toEqual(
    Object.keys(MISSIONS).sort(),
  );
  for (const m of catalog.missions) {
    expect(MISSIONS[m.id].targetCategoryId).toBe((m as any).targetCategoryId);
    expect(taxonomy.categories.map((c) => c.id)).toContain(
      MISSIONS[m.id].targetCategoryId,
    );
    for (const pack of [en, ja]) {
      expect(pack.version).toBe(MISSION_VERSION);
      expect(pack.missions).toHaveProperty(m.id);
    }
  }
});
it("all prior judging criterion strings remain byte for byte identical", () => {
  for (const [id, text] of Object.entries(baseline))
    expect(MISSIONS[id].criterion).toBe(text);
  expect(Object.keys(baseline)).toHaveLength(5);
});
