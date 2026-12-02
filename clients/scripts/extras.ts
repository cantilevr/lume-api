import { existsSync, readFileSync, writeFileSync } from "node:fs";

type Operation = {
  operationId: string;
  security?: Record<string, string[]>[];
  responses: Record<string, { content?: Record<string, { schema?: unknown }> }>;
};

type Spec = { paths: Record<string, Record<string, Operation>> };

type Extras = {
  permissionOf: Record<string, string>;
  refusalsOf: Record<string, string[]>;
  refusalCodes: string[];
};

const clients = {
  "api-client": "../openapi.json",
  "admin-client": "../openapi-admin.json",
};

function extrasOf(spec: Spec): Extras {
  const operations = Object.values(spec.paths).flatMap((methods) => Object.values(methods));
  const permissionOf = Object.fromEntries(
    operations.map((operation) => [operation.operationId, permissionIn(operation)]),
  );
  const refusalsOf = Object.fromEntries(
    operations.map((operation) => [operation.operationId, refusalsIn(operation)]),
  );
  const refusalCodes = [...new Set(Object.values(refusalsOf).flat())].sort();
  return { permissionOf, refusalsOf, refusalCodes };
}

function permissionIn(operation: Operation): string {
  const scopes = (operation.security ?? []).flatMap((requirement) =>
    Object.values(requirement).flat(),
  );
  if (scopes.length !== 1) {
    throw new Error(`${operation.operationId} names ${scopes.length} permissions, not one`);
  }
  return scopes[0]!;
}

function refusalsIn(operation: Operation): string[] {
  const schema = operation.responses.default?.content?.["application/problem+json"]?.schema as
    { allOf?: { properties?: { code?: { enum?: string[] } } }[] } | undefined;
  const codes = schema?.allOf?.flatMap((part) => part.properties?.code?.enum ?? []);
  if (!codes?.length) throw new Error(`${operation.operationId} lists no refusal codes`);
  return codes;
}

function render({ permissionOf, refusalsOf, refusalCodes }: Extras): string {
  const json = (value: unknown) => JSON.stringify(value, null, 2);
  return `import type { Permission } from './api.ts'

export const permissionOf = ${json(permissionOf)} as const satisfies Record<string, Permission>

export const refusalsOf = ${json(refusalsOf)} as const

export const refusalCodes = ${json(refusalCodes)} as const

export type RefusalCode = ${refusalCodes.length ? refusalCodes.map((code) => `'${code}'`).join(" | ") : "never"}
`;
}

for (const [dir, spec] of Object.entries(clients)) {
  const extras = extrasOf(JSON.parse(readFileSync(spec, "utf8")));
  writeFileSync(`${dir}/src/generated/extras.ts`, render(extras));
  const zod = `${dir}/src/generated/api.zod.ts`;
  if (!existsSync(zod)) writeFileSync(zod, "export {}\n");
}
