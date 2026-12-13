import { v7 } from "uuid";
import { LumeApiError, type FieldRefusal } from "./error.ts";

export type Settings = {
  baseUrl: string;
  headers: Record<string, string>;
  retries: number;
  attemptTimeoutMs: number;
  callTimeoutMs: number;
};

export type LumeRequestInit = RequestInit & { retry?: boolean };

const defaults: Settings = {
  baseUrl: "",
  headers: {},
  retries: 4,
  attemptTimeoutMs: 5_000,
  callTimeoutMs: 10_000,
};

let settings: Settings = defaults;

export function configure(changes: Partial<Settings>): void {
  const given = Object.fromEntries(
    Object.entries(changes).filter(([, value]) => value !== undefined),
  );
  settings = { ...defaults, ...given };
}

export type ErrorType<_Problem> = LumeApiError;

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
  const deadline = timeout(settings.callTimeoutMs);
  const cancel = signal ? AbortSignal.any([signal, deadline.signal]) : deadline.signal;
  try {
    for (let attempt = 0; ; attempt++) {
      const outcome = await send<T>(
        settings.baseUrl + url,
        { ...request, headers },
        signal,
        cancel,
      );
      if (!("error" in outcome)) return outcome.data;
      if (!outcome.retry || attempt >= retries || deadline.signal.aborted) throw outcome.error;
      try {
        await wait(jittered(waitBefore(attempt + 1)), cancel);
      } catch (reason) {
        if (signal?.aborted) throw reason;
        throw outcome.error;
      }
    }
  } finally {
    deadline.clear();
  }
}

async function send<T>(
  url: string,
  request: RequestInit,
  signal: AbortSignal | null | undefined,
  cancel: AbortSignal,
): Promise<{ data: T } | Attempt> {
  const limit = timeout(settings.attemptTimeoutMs);
  try {
    let response: Response;
    let body: string;
    try {
      response = await fetch(url, {
        ...request,
        credentials: "include",
        signal: AbortSignal.any([cancel, limit.signal]),
      });
      body = await bodyOf(response);
    } catch (cause) {
      if (signal?.aborted) throw signal.reason;
      return unreachable(null, null, cause);
    }
    return response.ok ? dataOf<T>(response, body) : refusalOf(response, body);
  } finally {
    limit.clear();
  }
}

function timeout(ms: number): { signal: AbortSignal; clear: () => void } {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), ms);
  return { signal: controller.signal, clear: () => clearTimeout(timer) };
}

async function bodyOf(response: Response): Promise<string> {
  const read =
    !noBody.has(response.status) &&
    !gatewayFailures.has(response.status) &&
    (response.ok || isProblem(response));
  if (read) return response.text();
  await response.body?.cancel().catch(() => undefined);
  return "";
}

function isProblem(response: Response): boolean {
  return (response.headers.get("Content-Type") ?? "").includes("application/problem+json");
}

function dataOf<T>(response: Response, body: string): { data: T } | Attempt {
  if (!body) return { data: undefined as T };
  try {
    return { data: JSON.parse(body) as T };
  } catch {
    return unexpected(response);
  }
}

function refusalOf(response: Response, body: string): Attempt {
  const { status } = response;
  const traceId = response.headers.get("Lume-Trace-Id");
  if (gatewayFailures.has(status)) return unreachable(status, traceId);
  const problem = problemIn(body);
  if (!problem?.code) return unexpected(response);
  return {
    retry: status === 409 && retriedConflicts.has(problem.code),
    error: new LumeApiError({
      status,
      code: problem.code,
      params: problem.params ?? {},
      fields: problem.errors ?? [],
      traceId: traceId ?? problem.traceId ?? null,
    }),
  };
}

function problemIn(body: string): Problem | undefined {
  try {
    return body ? (JSON.parse(body) as Problem) : undefined;
  } catch {
    return undefined;
  }
}

function unreachable(status: number | null, traceId: string | null, cause?: unknown): Attempt {
  return {
    retry: true,
    error: new LumeApiError({ status, code: "client.api.unreachable", traceId, cause }),
  };
}

function unexpected(response: Response): Attempt {
  return {
    retry: false,
    error: new LumeApiError({
      status: response.status,
      code: "client.api.unexpected",
      traceId: response.headers.get("Lume-Trace-Id"),
    }),
  };
}

function waitBefore(retry: number): number {
  return retry === 1 ? 250 : 1000 * 2 ** (retry - 2);
}

function jittered(ms: number): number {
  return Math.round(ms / 2 + Math.random() * (ms / 2));
}

function wait(ms: number, signal: AbortSignal): Promise<void> {
  return new Promise((resolve, reject) => {
    if (signal.aborted) return reject(signal.reason);
    const timer = setTimeout(() => {
      signal.removeEventListener("abort", stop);
      resolve();
    }, ms);
    const stop = () => {
      clearTimeout(timer);
      reject(signal.reason);
    };
    signal.addEventListener("abort", stop, { once: true });
  });
}
