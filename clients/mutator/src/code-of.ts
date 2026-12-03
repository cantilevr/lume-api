export type Issue = {
  code: string;
  path: readonly PropertyKey[];
  input?: unknown;
  minimum?: number | bigint;
  expected?: string;
  errors?: Issue[][];
};

type Fields = Record<string, Record<string, string>>;

const MALFORMED = "request.field.malformed";

export function codeLookup<Schemas extends Record<string, unknown>>(
  schemas: Schemas,
  fieldsOf: Fields,
) {
  const bySchema = new Map<unknown, Record<string, string>>(
    Object.entries(fieldsOf).map(([name, fields]) => [schemas[name], fields]),
  );
  return (issue: Issue, schema: Schemas[keyof Schemas]): string => {
    const fields = bySchema.get(schema);
    if (!fields) throw new Error("codeOf was given a schema that isn't a request body");
    return codeIn(issue, fields);
  };
}

function codeIn(issue: Issue, fields: Record<string, string>): string {
  if (issue.code === "invalid_union") {
    const chosen = issue.errors?.find((option) => option[0]?.expected !== "null")?.[0];
    if (!chosen) return MALFORMED;
    return codeIn({ ...chosen, path: [...issue.path, ...chosen.path] }, fields);
  }
  const value = fields[keyOf(issue.path)];
  if (!value) return MALFORMED;
  if (typeof issue.input === "string" && issue.input.trim() === "") return `${value}.required`;
  switch (issue.code) {
    case "invalid_type":
      return issue.input === undefined ? `${value}.required` : MALFORMED;
    case "too_small":
      return Number(issue.minimum) <= 1 ? `${value}.required` : `${value}.too_short`;
    case "too_big":
      return `${value}.too_long`;
    default:
      return `${value}.invalid`;
  }
}

function keyOf(path: readonly PropertyKey[]): string {
  return path.reduce<string>(
    (key, part) =>
      typeof part === "number" ? `${key}[]` : key ? `${key}.${String(part)}` : String(part),
    "",
  );
}
