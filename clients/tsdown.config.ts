import { defineConfig, type UserConfig } from "tsdown";

export default defineConfig(
  ["api-client", "admin-client"].map((client): UserConfig => ({
    cwd: client,
    name: client,
    entry: "src/index.ts",
    format: "esm",
    platform: "neutral",
    dts: { tsc: { eager: true } },
    deps: { alwaysBundle: ["@cantilevr/lume-api-mutator"] },
  })),
);
