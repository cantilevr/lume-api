import { defineConfig } from "orval";

const clients = {
  "api-client": { spec: "../openapi.json", client: "react-query" },
  "admin-client": { spec: "../openapi-admin.json", client: "fetch" },
} as const;

export default defineConfig(
  Object.fromEntries(
    Object.entries(clients).flatMap(([dir, { spec, client }]) => [
      [
        dir,
        {
          input: spec,
          output: {
            target: `${dir}/src/generated/api.ts`,
            client,
            httpClient: "fetch",
            clean: true,
            override: {
              mutator: { path: "./mutator/src/fetch.ts", name: "lumeFetch" },
              fetch: { includeHttpResponseReturnType: false },
            },
          },
        },
      ],
      [
        `${dir}-zod`,
        {
          input: spec,
          output: { target: `${dir}/src/generated/api.zod.ts`, client: "zod" },
        },
      ],
    ]),
  ),
);
