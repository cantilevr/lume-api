export const clientCodes = ["client.api.unreachable", "client.api.unexpected"] as const;

export type ClientCode = (typeof clientCodes)[number];

export type FieldRefusal = {
  field: string;
  code: string;
  params: Record<string, unknown>;
};

type Details = {
  status: number | null;
  code: string;
  params?: Record<string, unknown>;
  fields?: FieldRefusal[];
  traceId: string | null;
  cause?: unknown;
};

export class LumeApiError extends Error {
  readonly status: number | null;
  readonly code: string;
  readonly params: Record<string, unknown>;
  readonly fields: FieldRefusal[];
  readonly traceId: string | null;

  constructor({ status, code, params = {}, fields = [], traceId, cause }: Details) {
    super(code, { cause });
    this.name = "LumeApiError";
    this.status = status;
    this.code = code;
    this.params = params;
    this.fields = fields;
    this.traceId = traceId;
  }
}

export function refusalCheck<Code extends string>(codes: readonly Code[]) {
  const known = new Set<string>([...codes, ...clientCodes]);
  return <Known extends Code | ClientCode>(
    error: unknown,
    code: Known,
  ): error is LumeApiError & { code: Known } => {
    if (!known.has(code)) throw new Error(`${code} is not a code this client knows`);
    return error instanceof LumeApiError && error.code === code;
  };
}
