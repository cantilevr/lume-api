import { readFileSync, writeFileSync } from "node:fs";

type Schema = {
  $ref?: string;
  type?: string | string[];
  properties?: Record<string, Schema>;
  items?: Schema;
  additionalProperties?: Schema | boolean;
  oneOf?: Schema[];
  anyOf?: Schema[];
  "x-held-outside-accounts"?: string[];
  "x-codes"?: Record<string, string>;
  "x-value-type"?: string;
};

type Operation = {
  operationId: string;
  security?: Record<string, string[]>[];
  requestBody?: { content?: Record<string, { schema?: Schema }> };
  responses: Record<string, { content?: Record<string, { schema?: unknown }> }>;
};

type Spec = {
  paths: Record<string, Record<string, Operation>>;
  components?: { schemas?: Record<string, Schema> };
};

type Extras = {
  permissionOf: Record<string, string>;
  refusalsOf: Record<string, string[]>;
  refusalCodes: string[];
  fieldsOf: Record<string, Record<string, string>>;
  codesOf: Record<string, Record<string, string>>;
  ownPermissions?: string[];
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
  const fieldsOf = Object.fromEntries(
    operations.flatMap((operation) => {
      const body = operation.requestBody?.content?.["application/json"]?.schema;
      if (!body) return [];
      const name = `${operation.operationId[0]!.toUpperCase()}${operation.operationId.slice(1)}Body`;
      return [[name, Object.fromEntries(valueTypesIn(body, "", spec))]];
    }),
  );
  const codesOf = Object.fromEntries(
    Object.entries(spec.components?.schemas ?? {}).flatMap(([name, schema]) =>
      schema["x-codes"] ? [[name, schema["x-codes"]]] : [],
    ),
  );
  const ownPermissions = spec.components?.schemas?.Permission?.["x-held-outside-accounts"];
  return { permissionOf, refusalsOf, refusalCodes, fieldsOf, codesOf, ownPermissions };
}

function valueTypesIn(schema: Schema, path: string, spec: Spec): [string, string][] {
  if (schema.$ref) {
    const name = schema.$ref.replace("#/components/schemas/", "");
    const target = spec.components?.schemas?.[name];
    if (!target) throw new Error(`${schema.$ref} isn't in the spec`);
    if (isObject(target)) return valueTypesIn(target, path, spec);
    const items = target.items ? valueTypesIn(target.items, `${path}[]`, spec) : [];
    return [[path, name], ...items];
  }
  const named: [string, string][] = schema["x-value-type"] ? [[path, schema["x-value-type"]]] : [];
  const options = [...(schema.oneOf ?? []), ...(schema.anyOf ?? [])];
  if (options.length) return options.flatMap((option) => valueTypesIn(option, path, spec));
  if (schema.items) return [...named, ...valueTypesIn(schema.items, `${path}[]`, spec)];
  if (typeof schema.additionalProperties === "object") {
    return valueTypesIn(schema.additionalProperties, path ? `${path}.*` : "*", spec);
  }
  return Object.entries(schema.properties ?? {}).flatMap(([field, property]) =>
    valueTypesIn(property, path ? `${path}.${field}` : field, spec),
  );
}

function isObject(schema: Schema): boolean {
  return schema.type === "object" || schema.properties !== undefined;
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

function render({
  permissionOf,
  refusalsOf,
  refusalCodes,
  fieldsOf,
  codesOf,
  ownPermissions,
}: Extras): string {
  const json = (value: unknown) => JSON.stringify(value, null, 2);
  const own = ownPermissions
    ? `\nexport const ownPermissions: readonly Permission[] = ${json(ownPermissions)}\n`
    : "";
  return `import type { Permission } from './api.ts'

export const permissionOf = ${json(permissionOf)} as const satisfies Record<string, Permission>

export const refusalsOf = ${json(refusalsOf)} as const

export const refusalCodes = ${json(refusalCodes)} as const

export const fieldsOf: Record<string, Record<string, string>> = ${json(fieldsOf)}

export const codesOf: Record<string, Record<string, string>> = ${json(codesOf)}

export type RefusalCode = ${refusalCodes.length ? refusalCodes.map((code) => `'${code}'`).join(" | ") : "never"}
${own}`;
}

for (const [dir, spec] of Object.entries(clients)) {
  const extras = extrasOf(JSON.parse(readFileSync(spec, "utf8")));
  writeFileSync(`${dir}/src/generated/extras.ts`, render(extras));
}
