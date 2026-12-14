export type Issue = {
  code: string;
  path: readonly PropertyKey[];
  input?: unknown;
  minimum?: number | bigint;
  origin?: string;
  expected?: string;
  errors?: Issue[][];
  params?: { rule?: string };
};

type Fields = Record<string, Record<string, string>>;

type Codes = Record<string, Record<string, string>>;

type Refusals = Record<string, readonly string[]>;

type Body = { fields: Record<string, string>; refusals: readonly string[] };

const MALFORMED = "request.field.malformed";

export function codeLookup<Schemas extends Record<string, unknown>>(
  schemas: Schemas,
  fieldsOf: Fields,
  codesOf: Codes = {},
  refusalsOf: Refusals = {},
) {
  const bySchema = new Map<unknown, Body>(
    Object.entries(fieldsOf).map(([name, fields]) => [
      schemas[name],
      { fields, refusals: refusalsOf[operationOf(name)] ?? [] },
    ]),
  );
  return (issue: Issue, schema: Schemas[keyof Schemas]): string => {
    const body = bySchema.get(schema);
    if (!body) throw new Error("codeOf was given a schema that isn't a request body");
    return codeIn(issue, body, codesOf);
  };
}

function codeIn(issue: Issue, body: Body, codesOf: Codes): string {
  if (issue.code === "invalid_union") {
    const chosen = issue.errors?.find((option) => option[0]?.expected !== "null")?.[0];
    if (!chosen) return MALFORMED;
    return codeIn({ ...chosen, path: [...issue.path, ...chosen.path] }, body, codesOf);
  }
  const value = body.fields[keyOf(issue.path, Object.keys(body.fields))];
  if (!value) return MALFORMED;
  const rule = ruleOf(issue);
  if (!rule) return MALFORMED;
  const code = codeFor(value, rule, codesOf);
  if (rule !== "required" || body.refusals.includes(code)) return code;
  const invalid = codeFor(value, "invalid", codesOf);
  return body.refusals.includes(invalid) ? invalid : code;
}

function codeFor(value: string, rule: string, codesOf: Codes): string {
  return codesOf[value]?.[rule] ?? `${value}.${rule}`;
}

function operationOf(body: string): string {
  return `${body[0]!.toLowerCase()}${body.slice(1, -"Body".length)}`;
}

function ruleOf(issue: Issue): string | undefined {
  if (typeof issue.input === "string" && issue.input.trim() === "") return "required";
  switch (issue.code) {
    case "invalid_type":
      return issue.input === undefined ? "required" : undefined;
    case "too_small":
      if (isNumber(issue)) return "too_small";
      return Number(issue.minimum) <= 1 ? "required" : "too_short";
    case "custom":
      return issue.params?.rule === "duplicate" ? "duplicate" : "invalid";
    case "too_big":
      if (issue.origin === "array") return "too_many";
      return isNumber(issue) ? "too_large" : "too_long";
    default:
      return "invalid";
  }
}

function isNumber(issue: Issue): boolean {
  return issue.origin === "number" || issue.origin === "bigint";
}

function keyOf(path: readonly PropertyKey[], fields: readonly string[]): string {
  return path.reduce<string>((key, part) => {
    if (typeof part === "number") return `${key}[]`;
    const field = joined(key, String(part));
    return fields.some((each) => holds(each, field)) ? field : joined(key, "*");
  }, "");
}

function joined(key: string, part: string): string {
  return key ? `${key}.${part}` : part;
}

function holds(field: string, key: string): boolean {
  return field === key || field.startsWith(`${key}.`) || field.startsWith(`${key}[`);
}
