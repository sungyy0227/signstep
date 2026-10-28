import { cloudflareTest } from "@cloudflare/vitest-plugin";
import { defineConfig } from "vitest/config";
import { readFileSync } from "node:fs";
const config = JSON.parse(
  readFileSync(new URL("./wrangler.jsonc", import.meta.url), "utf8"),
);
// Reuse the production class/date, without loading .dev.vars or any real credentials.
export default defineConfig({
  plugins: [
    cloudflareTest({
      main: config.main,
      miniflare: {
        compatibilityDate: config.compatibility_date,
        durableObjects: Object.fromEntries(
          config.durable_objects.bindings.map(
            (b: { name: string; class_name: string }) => [
              b.name,
              { className: b.class_name, useSQLite: true },
            ],
          ),
        ),
        bindings: {
          JEV_API_KEY: "fixture-only",
          OPENAI_API_KEY: "fixture-openai",
          DEMO_SIGNING_KEY: "fixture-signing-key-at-least-32-characters",
          SERVICE_ENABLED: "true",
          REVOKED_JTIS: "",
        },
      },
    }),
  ],
});
