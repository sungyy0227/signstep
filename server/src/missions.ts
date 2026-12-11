export const MISSION_VERSION = "missions-v1";
export const MODEL = "jev-1.14.0";
export const POLICY_VERSION = "field-v1-draft";
export interface MissionDefinition {
  criterion: string;
  targetCategoryId: string;
  group?: string;
}
export const MISSIONS: Readonly<Record<string, MissionDefinition>> =
  Object.freeze({
    cafe: {
      criterion:
        "Find a café in the Korean sense of 카페: a shop where you can order freshly made drinks such as coffee, tea, bubble tea, juice or smoothies to drink there or take away. Coffee chains, tea and bubble-tea shops, and dessert cafés serving drinks qualify, even when the sign shows only a brand name. Places that use the word 카페 for a different main business do not qualify, such as study cafés, kids cafés, comic-book cafés or PC rooms. Vending machines, shops selling only coffee beans, convenience stores, bars and ordinary restaurants do not qualify.",
      targetCategoryId: "CAFE",
    },
    bakery: {
      criterion:
        "Find a shop where you can buy bread. A bakery or another shop visibly selling bread qualifies; a restaurant menu without evidence of bread sales does not.",
      targetCategoryId: "BAKERY",
    },
    bbq: {
      criterion:
        "Find a Korean barbecue restaurant (gogitjip) where diners grill meat such as pork belly, galbi or beef at their table. Table grills, meat-cut menus and dining tables can support the decision even without the target word on the sign. A butcher-restaurant where you buy meat and grill it at the table qualifies. A butcher selling only raw meat does not qualify, nor do restaurants mainly serving burgers, fried chicken, cutlets, soups or noodles.",
      targetCategoryId: "RESTAURANT",
    },
    pharmacy: {
      criterion:
        "Find a pharmacy where you can buy medicine. A pharmacy qualifies; a clinic or cosmetics shop alone does not.",
      targetCategoryId: "PHARMACY",
    },
    "hanbok-rental": {
      criterion:
        "Find a shop where you can rent a hanbok. Evidence of rentals is required; hanbok displays or sales alone do not establish rental service.",
      targetCategoryId: "HANBOK_RENTAL",
    },
  });
