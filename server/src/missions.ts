export const MISSION_VERSION = "missions-v1";
export const MODEL = "jev-1.14.0";
export const POLICY_VERSION = "field-v1-draft";
export const MISSIONS: Readonly<Record<string, string>> = Object.freeze({
  cafe: "Find a cafe where you can buy a cup of coffee. A cafe selling prepared coffee qualifies; a vending machine or a shop selling only coffee beans does not.",
  bakery:
    "Find a shop where you can buy bread. A bakery or another shop visibly selling bread qualifies; a restaurant menu without evidence of bread sales does not.",
  bbq: "Find a restaurant where you can eat grilled meat. Grills, meat menus and dining tables can support the decision even without the target word on the sign. A butcher selling only raw meat does not qualify.",
  pharmacy:
    "Find a pharmacy where you can buy medicine. A pharmacy qualifies; a clinic or cosmetics shop alone does not.",
  "hanbok-rental":
    "Find a shop where you can rent a hanbok. Evidence of rentals is required; hanbok displays or sales alone do not establish rental service.",
});
