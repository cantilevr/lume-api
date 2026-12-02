import { readFileSync } from "node:fs";
import { defineConfig } from "orval";

const clients = {
  "api-client": { spec: "../openapi.json", client: "react-query" },
  "admin-client": { spec: "../openapi-admin.json", client: "fetch" },
} as const;

const hasOperations = (spec: string) =>
  Object.keys(JSON.parse(readFileSync(spec, "utf8")).paths).length > 0;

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
          },
        },
      ],
      ...(hasOperations(spec)
        ? [
            [
              `${dir}-zod`,
              {
                input: spec,
                output: {
                  target: `${dir}/src/generated/api.zod.ts`,
                  client: "zod",
                },
              },
            ],
          ]
        : []),
    ]),
  ),
);
