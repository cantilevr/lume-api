import { v7 } from "uuid";
import { LumeApiError, type FieldRefusal } from "./error.ts";

export type Settings = {
  baseUrl: string;
  headers: Record<string, string>;
  retries: number;
  timeoutMs: number;
};

export type LumeRequestInit = RequestInit & { retry?: boolean };

const defaults: Settings = { baseUrl: "", headers: {}, retries: 4, timeoutMs: 30_000 };

let settings: Settings = defaults;

export function configure(changes: Partial<Settings>): void {
  settings = { ...defaults, ...changes };
}

const unchanging = new Set(["GET", "HEAD"]);
const gatewayFailures = new Set([502, 503, 504]);
const retriedConflicts = new Set(["command.in_progress", "account.invite.in_progress"]);
const noBody = new Set([204, 205, 304]);

type Problem = {
  code?: string;
  params?: Record<string, unknown>;
  errors?: FieldRefusal[];
  traceId?: string;
};

type Attempt = { retry: boolean; error: LumeApiError };

export async function lumeFetch<T>(url: string, init: LumeRequestInit = {}): Promise<T> {
  const { retry = true, signal, ...request } = init;
  const headers = new Headers(settings.headers);
  new Headers(request.headers).forEach((value, name) => headers.set(name, value));
  if (!unchanging.has((request.method ?? "GET").toUpperCase())) {
    headers.set("Idempotency-Key", v7());
  }
  const retries = retry ? settings.retries : 0;
  for (let attempt = 0; ; attempt++) {
    const outcome = await send<T>(settings.baseUrl + url, { ...request, headers }, signal);
    if (!("error" in outcome)) return outcome.data;
    if (!outcome.retry || attempt >= retries) throw outcome.error;
    await wait(jittered(waitBefore(attempt + 1)), signal);
  }
}

async function send<T>(
  url: string,
  request: RequestInit,
  signal: AbortSignal | null | undefined,
): Promise<{ data: T } | Attempt> {
  const timeout = new AbortController();
  const timer = setTimeout(() => timeout.abort(), settings.timeoutMs);
  try {
    const response = await fetch(url, {
      ...request,
      credentials: "include",
      signal: signal ? AbortSignal.any([signal, timeout.signal]) : timeout.signal,
    });
    if (response.ok) return { data: await dataOf<T>(response) };
    return await refusalOf(response);
  } catch (cause) {
    if (signal?.aborted) throw signal.reason;
    return {
      retry: true,
      error: new LumeApiError({
        status: null,
        code: "client.api.unreachable",
        traceId: null,
        cause,
      }),
    };
  } finally {
    clearTimeout(timer);
  }
}

async function dataOf<T>(response: Response): Promise<T> {
  const body = noBody.has(response.status) ? "" : await response.text();
  return (body ? JSON.parse(body) : undefined) as T;
}

async function refusalOf(response: Response): Promise<Attempt> {
  const { status } = response;
  const headerTraceId = response.headers.get("Lume-Trace-Id");
  if (gatewayFailures.has(status)) {
    return {
      retry: true,
      error: new LumeApiError({
        status,
        code: "client.api.unreachable",
        traceId: headerTraceId,
      }),
    };
  }
  const type = response.headers.get("Content-Type") ?? "";
  const problem = type.includes("application/problem+json")
    ? ((await response.json().catch(() => undefined)) as Problem | undefined)
    : undefined;
  if (!problem?.code) {
    return {
      retry: false,
      error: new LumeApiError({
        status,
        code: "client.api.unexpected",
        traceId: headerTraceId,
      }),
    };
  }
  return {
    retry: status === 409 && retriedConflicts.has(problem.code),
    error: new LumeApiError({
      status,
      code: problem.code,
      params: problem.params ?? {},
      fields: problem.errors ?? [],
      traceId: headerTraceId ?? problem.traceId ?? null,
    }),
  };
}

function waitBefore(retry: number): number {
  return retry === 1 ? 250 : 1000 * 2 ** (retry - 2);
}

function jittered(ms: number): number {
  return Math.round(ms / 2 + Math.random() * (ms / 2));
}

function wait(ms: number, signal: AbortSignal | null | undefined): Promise<void> {
  return new Promise((resolve, reject) => {
    if (signal?.aborted) return reject(signal.reason);
    const timer = setTimeout(() => {
      signal?.removeEventListener("abort", stop);
      resolve();
    }, ms);
    const stop = () => {
      clearTimeout(timer);
      reject(signal!.reason);
    };
    signal?.addEventListener("abort", stop, { once: true });
  });
}
