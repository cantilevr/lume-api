import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { validate, version } from "uuid";
import { z } from "zod";
import * as admin from "../admin-client/src/index.ts";
import * as app from "../api-client/src/index.ts";
import { codeLookup } from "../mutator/src/code-of.ts";
import { lumeFetch } from "../mutator/src/fetch.ts";

const invite = { person: { email: "ana@casa.pt" } };
const invited = { account: "a-1", created: true, products: [] };

type Answer = Response | Error | ((init: RequestInit) => Response);

const json = (status: number, body: unknown, headers: Record<string, string> = {}) =>
  new Response(JSON.stringify(body), {
    status,
    headers: { "Content-Type": "application/json", ...headers },
  });

const problem = (status: number, code: string, extra: object = {}, headers = {}) =>
  new Response(JSON.stringify({ status, code, params: {}, ...extra }), {
    status,
    headers: { "Content-Type": "application/problem+json", ...headers },
  });

const stalled = (status: number, type: string) => (init: RequestInit) => {
  const body = new ReadableStream({
    start(controller) {
      controller.enqueue(new TextEncoder().encode('{"code":'));
      init.signal!.addEventListener("abort", () =>
        controller.error(new DOMException("aborted", "AbortError")),
      );
    },
  });
  return new Response(body, { status, headers: { "Content-Type": type } });
};

const watched = (status: number) => {
  const cancel = vi.fn();
  const body = new ReadableStream({ cancel });
  return { response: new Response(body, { status }), cancel };
};

const html = (status: number) =>
  new Response("<html>Bad gateway</html>", { status, headers: { "Content-Type": "text/html" } });

let answers: Answer[];
let fetchMock: ReturnType<typeof vi.fn>;

const sent = (call: number) => {
  const [url, init] = fetchMock.mock.calls[call] as [string, RequestInit];
  return { url, init, headers: new Headers(init.headers) };
};

const answering = (...queue: Answer[]) => {
  answers = queue;
};

function outcomeOf<T>(call: Promise<T>): Promise<{ value?: T; error?: unknown }> {
  return call.then(
    (value) => ({ value }),
    (error: unknown) => ({ error }),
  );
}

async function settle<T>(call: Promise<T>): Promise<{ value?: T; error?: unknown }> {
  const outcome = outcomeOf(call);
  await vi.runAllTimersAsync();
  return outcome;
}

beforeEach(() => {
  vi.useFakeTimers();
  admin.configure({ baseUrl: "https://api.test" });
  answers = [];
  fetchMock = vi.fn(async (_url: string, init: RequestInit) => {
    const next = answers.shift();
    if (!next) {
      return new Promise<Response>((_, reject) =>
        init.signal!.addEventListener("abort", () =>
          reject(new DOMException("aborted", "AbortError")),
        ),
      );
    }
    if (next instanceof Error) throw next;
    if (typeof next === "function") return next(init);
    return next;
  });
  vi.stubGlobal("fetch", fetchMock);
});

afterEach(() => {
  vi.useRealTimers();
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

describe("Every request", () => {
  it("goes to the configured address, with the configured headers and credentials included", async () => {
    admin.configure({ baseUrl: "https://api.test", headers: { "Lume-Api-Key": "k" } });
    answering(json(201, invited));

    await settle(admin.inviteOwner(invite));

    expect(sent(0).url).toBe("https://api.test/admin/invites");
    expect(sent(0).init.credentials).toBe("include");
    expect(sent(0).headers.get("Lume-Api-Key")).toBe("k");
  });

  it("answers the data itself", async () => {
    answering(json(201, invited));

    const { value } = await settle(admin.inviteOwner(invite));

    expect(value).toEqual(invited);
  });

  it("answers nothing for a 204", async () => {
    answering(new Response(null, { status: 204 }));

    const { value } = await settle(lumeFetch("/nothing", { method: "DELETE" }));

    expect(value).toBeUndefined();
  });

  it("that changes something sends an Idempotency-Key, a UUIDv7", async () => {
    answering(json(201, invited));

    await settle(admin.inviteOwner(invite));

    const key = sent(0).headers.get("Idempotency-Key")!;
    expect(validate(key) && version(key)).toBe(7);
  });

  it("that changes something sends a new key each time it's called", async () => {
    answering(json(201, invited), json(201, invited));

    await settle(admin.inviteOwner(invite));
    await settle(admin.inviteOwner(invite));

    expect(sent(0).headers.get("Idempotency-Key")).not.toBe(sent(1).headers.get("Idempotency-Key"));
  });

  it.each(["GET", "HEAD"])("sent with %s has no Idempotency-Key", async (method) => {
    answering(json(200, {}));

    await settle(lumeFetch("/things", { method }));

    expect(sent(0).headers.has("Idempotency-Key")).toBe(false);
  });
});

describe("Retries", () => {
  it.each<[string, Answer]>([
    ["no answer", new TypeError("fetch failed")],
    ["a 502", html(502)],
    ["a 503", html(503)],
    ["a 504", html(504)],
    ["a 409 command.in_progress", problem(409, "command.in_progress")],
    ["a 409 account.invite.in_progress", problem(409, "account.invite.in_progress")],
  ])("retry %s with the same Idempotency-Key", async (_, failure) => {
    answering(failure, json(201, invited));

    const { value } = await settle(admin.inviteOwner(invite));

    expect(value).toEqual(invited);
    expect(fetchMock).toHaveBeenCalledTimes(2);
    expect(sent(1).headers.get("Idempotency-Key")).toBe(sent(0).headers.get("Idempotency-Key"));
  });

  it.each<[string, Answer]>([
    [
      "a 429",
      problem(
        429,
        "identity.link.too_soon",
        { params: { retryAfter: 60 } },
        { "Retry-After": "60" },
      ),
    ],
    ["a 409 conflict.stale", problem(409, "conflict.stale")],
    ["a 422", problem(422, "request.invalid")],
    ["a 500", problem(500, "server.error")],
  ])("don't happen after %s", async (_, failure) => {
    answering(failure);

    await settle(admin.inviteOwner(invite));

    expect(fetchMock).toHaveBeenCalledTimes(1);
  });

  it.each([
    [0, [125, 500, 1000, 2000]],
    [0.999_999, [250, 1000, 2000, 4000]],
  ])(
    "wait 250 ms, 1, 2 then 4 seconds, between half and all of it (random %d)",
    async (random, waits) => {
      vi.spyOn(Math, "random").mockReturnValue(random);
      answering(html(503), html(503), html(503), html(503), json(201, invited));
      const call = admin.inviteOwner(invite);
      await vi.advanceTimersByTimeAsync(0);

      for (const [retry, wait] of waits.entries()) {
        expect(fetchMock).toHaveBeenCalledTimes(retry + 1);
        await vi.advanceTimersByTimeAsync(Math.floor(wait) - 1);
        expect(fetchMock).toHaveBeenCalledTimes(retry + 1);
        await vi.advanceTimersByTimeAsync(1);
      }
      expect(fetchMock).toHaveBeenCalledTimes(5);
      await expect(call).resolves.toEqual(invited);
    },
  );

  it("ignore Retry-After", async () => {
    vi.spyOn(Math, "random").mockReturnValue(0.999_999);
    answering(problem(409, "command.in_progress", {}, { "Retry-After": "60" }), json(201, invited));
    const call = admin.inviteOwner(invite);

    await vi.advanceTimersByTimeAsync(250);

    expect(fetchMock).toHaveBeenCalledTimes(2);
    await expect(call).resolves.toEqual(invited);
  });

  it("stop after 4, 5 attempts in all", async () => {
    answering(html(503), html(503), html(503), html(503), html(503), json(201, invited));

    const { error } = await settle(admin.inviteOwner(invite));

    expect(fetchMock).toHaveBeenCalledTimes(5);
    expect(error).toMatchObject({ code: "client.api.unreachable", status: 503 });
  });

  it("abandon an attempt with no answer after 5 seconds, and retry it with the same key", async () => {
    vi.spyOn(Math, "random").mockReturnValue(0.999_999);
    answering();
    const call = outcomeOf(admin.inviteOwner(invite));
    await vi.advanceTimersByTimeAsync(4_999);
    expect(fetchMock).toHaveBeenCalledTimes(1);

    answering(json(201, invited));
    await vi.advanceTimersByTimeAsync(1);
    await vi.advanceTimersByTimeAsync(250);

    expect((await call).value).toEqual(invited);
    expect(fetchMock).toHaveBeenCalledTimes(2);
    expect(sent(1).headers.get("Idempotency-Key")).toBe(sent(0).headers.get("Idempotency-Key"));
  });

  it.each([
    ["a write", () => admin.inviteOwner(invite)],
    ["a read", () => lumeFetch("/slow")],
  ])("give %s with no answer up after 10 seconds", async (_, request) => {
    const call = outcomeOf(request());
    let done = false;
    void call.then(() => (done = true));

    await vi.advanceTimersByTimeAsync(9_999);
    expect(done).toBe(false);
    await vi.advanceTimersByTimeAsync(1);

    expect((await call).error).toMatchObject({ code: "client.api.unreachable", status: null });
    expect(fetchMock).toHaveBeenCalledTimes(2);
  });

  it("retry 503s with backoff after an abandoned attempt, and succeed within the 10 seconds", async () => {
    vi.spyOn(Math, "random").mockReturnValue(0.999_999);
    answering();
    const call = outcomeOf(admin.inviteOwner(invite));
    await vi.advanceTimersByTimeAsync(5_000);
    answering(html(503), html(503), json(201, invited));

    await vi.advanceTimersByTimeAsync(250 + 1000 + 1_999);
    expect(fetchMock).toHaveBeenCalledTimes(3);
    await vi.advanceTimersByTimeAsync(1);

    expect((await call).value).toEqual(invited);
    expect(fetchMock).toHaveBeenCalledTimes(4);
  });

  it("throw the last attempt's failure when the call runs out of time while waiting", async () => {
    vi.spyOn(Math, "random").mockReturnValue(0.999_999);
    admin.configure({ baseUrl: "https://api.test", callTimeoutMs: 1000 });
    answering(html(503), problem(409, "command.in_progress"), json(201, invited));
    const call = outcomeOf(admin.inviteOwner(invite));
    let done = false;
    void call.then(() => (done = true));

    await vi.advanceTimersByTimeAsync(999);
    expect(done).toBe(false);
    await vi.advanceTimersByTimeAsync(1);

    expect((await call).error).toMatchObject({ status: 409, code: "command.in_progress" });
    expect(fetchMock).toHaveBeenCalledTimes(2);
  });

  it("are off with retry: false", async () => {
    answering(html(503), json(201, invited));

    const { error } = await settle(admin.inviteOwner(invite, { retry: false }));

    expect(fetchMock).toHaveBeenCalledTimes(1);
    expect(error).toMatchObject({ code: "client.api.unreachable" });
  });

  it("can be configured in number", async () => {
    admin.configure({ baseUrl: "https://api.test", retries: 1 });
    answering(html(503), html(503), json(201, invited));

    const { error } = await settle(admin.inviteOwner(invite));

    expect(fetchMock).toHaveBeenCalledTimes(2);
    expect(error).toMatchObject({ code: "client.api.unreachable" });
  });

  it("wait for a configured attempt timeout", async () => {
    admin.configure({ baseUrl: "https://api.test", attemptTimeoutMs: 1000 });
    answering();
    const call = outcomeOf(lumeFetch("/slow", { retry: false }));
    let done = false;
    void call.then(() => (done = true));

    await vi.advanceTimersByTimeAsync(999);
    expect(done).toBe(false);
    await vi.advanceTimersByTimeAsync(1);

    expect((await call).error).toMatchObject({ code: "client.api.unreachable" });
  });

  it("keep their defaults when configure is given undefined", async () => {
    vi.spyOn(Math, "random").mockReturnValue(0.999_999);
    admin.configure({
      baseUrl: "https://api.test",
      retries: undefined,
      attemptTimeoutMs: undefined,
      callTimeoutMs: undefined,
    });
    const call = outcomeOf(admin.inviteOwner(invite));
    let done = false;
    void call.then(() => (done = true));

    await vi.advanceTimersByTimeAsync(5_000 + 250);
    expect(fetchMock).toHaveBeenCalledTimes(2);
    await vi.advanceTimersByTimeAsync(4_749);
    expect(done).toBe(false);
    await vi.advanceTimersByTimeAsync(1);

    expect((await call).error).toMatchObject({ code: "client.api.unreachable" });
    expect(sent(0).url).toBe("https://api.test/admin/invites");
  });

  it("retry an attempt that times out while its refusal is read", async () => {
    answering(stalled(409, "application/problem+json"));
    const call = outcomeOf(admin.inviteOwner(invite));
    await vi.advanceTimersByTimeAsync(5_000);
    answering(json(201, invited));

    await vi.advanceTimersByTimeAsync(250);

    expect((await call).value).toEqual(invited);
    expect(fetchMock).toHaveBeenCalledTimes(2);
  });
});

describe("Failures", () => {
  it("a refusal throws LumeApiError with its status, code, params, fields and trace id", async () => {
    answering(
      problem(
        422,
        "request.invalid",
        {
          params: { max: 80 },
          errors: [
            { field: "person.name", code: "identity.person.name.too_long", params: { max: 80 } },
          ],
        },
        { "Lume-Trace-Id": "trace-1" },
      ),
    );

    const { error } = await settle(admin.inviteOwner(invite));

    expect(error).toBeInstanceOf(admin.LumeApiError);
    expect(error).toMatchObject({
      status: 422,
      code: "request.invalid",
      params: { max: 80 },
      fields: [
        { field: "person.name", code: "identity.person.name.too_long", params: { max: 80 } },
      ],
      traceId: "trace-1",
    });
  });

  it("a 5xx takes its trace id from the body when the header is missing", async () => {
    answering(problem(500, "server.error", { traceId: "trace-2" }));

    const { error } = await settle(admin.inviteOwner(invite));

    expect(error).toMatchObject({ status: 500, code: "server.error", traceId: "trace-2" });
  });

  it("no answer throws client.api.unreachable, with no status and the cause", async () => {
    const cause = new TypeError("fetch failed");
    answering(cause, cause, cause, cause, cause);

    const { error } = await settle(admin.inviteOwner(invite));

    expect(error).toMatchObject({
      status: null,
      code: "client.api.unreachable",
      traceId: null,
      cause,
    });
  });

  it("an answer that isn't a problem throws client.api.unexpected, with its status", async () => {
    answering(html(500));

    const { error } = await settle(admin.inviteOwner(invite));

    expect(error).toMatchObject({ status: 500, code: "client.api.unexpected" });
    expect(fetchMock).toHaveBeenCalledTimes(1);
  });

  it("a 2xx that isn't JSON throws client.api.unexpected, with its status, without retrying", async () => {
    answering(new Response("<html>Console</html>", { status: 200 }));

    const { error } = await settle(admin.inviteOwner(invite));

    expect(error).toMatchObject({ status: 200, code: "client.api.unexpected" });
    expect(fetchMock).toHaveBeenCalledTimes(1);
  });

  it.each([502, 500])("a %d's body that isn't read is cancelled", async (status) => {
    const { response, cancel } = watched(status);
    answering(response);

    await settle(admin.inviteOwner(invite, { retry: false }));

    expect(cancel).toHaveBeenCalled();
  });

  it("a call cancelled while its refusal is read rethrows the cancellation", async () => {
    const caller = new AbortController();
    answering(stalled(409, "application/problem+json"));
    const call = outcomeOf(admin.inviteOwner(invite, { signal: caller.signal }));
    await vi.advanceTimersByTimeAsync(10);

    caller.abort();

    expect((await call).error).toBe(caller.signal.reason);
    expect(fetchMock).toHaveBeenCalledTimes(1);
  });

  it("a call its caller cancels rethrows the cancellation, without retrying", async () => {
    const caller = new AbortController();
    answering();
    const call = outcomeOf(admin.inviteOwner(invite, { signal: caller.signal }));
    await vi.advanceTimersByTimeAsync(10);

    caller.abort();

    expect((await call).error).toBe(caller.signal.reason);
    expect(fetchMock).toHaveBeenCalledTimes(1);
  });

  it("a call cancelled while it waits to retry stops at once", async () => {
    const caller = new AbortController();
    answering(html(503));
    const call = outcomeOf(admin.inviteOwner(invite, { signal: caller.signal }));
    await vi.advanceTimersByTimeAsync(10);

    caller.abort();

    expect((await call).error).toBe(caller.signal.reason);
    expect(fetchMock).toHaveBeenCalledTimes(1);
  });
});

describe("isRefusal", () => {
  it("tells whether an error is that refusal", async () => {
    answering(problem(409, "conflict.stale"));
    const { error } = await settle(admin.inviteOwner(invite));

    expect(admin.isRefusal(error, "conflict.stale")).toBe(true);
    expect(admin.isRefusal(error, "account.invite.in_progress")).toBe(false);
    expect(admin.isRefusal(new Error("conflict.stale"), "conflict.stale")).toBe(false);
  });

  it("leaves an error that isn't that refusal typed as LumeApiError", () => {
    const error = new admin.LumeApiError({
      status: 409,
      code: "command.in_progress",
      traceId: null,
    });

    const code = admin.isRefusal(error, "conflict.stale") ? "stale" : error.code;

    expect(code).toBe("command.in_progress");
  });

  it("accepts the client's own codes", () => {
    expect(admin.isRefusal(new Error(), "client.api.unreachable")).toBe(false);
  });

  it("accepts only known codes", () => {
    // @ts-expect-error a code no spec has
    expect(() => admin.isRefusal(new Error(), "no.such.code")).toThrow();
  });
});

describe("codeOf", () => {
  const body = admin.schemas.InviteOwnerBody;
  const valid = { person: { email: "ana@casa.pt", name: "Ana" }, account: { name: "Casa" } };

  const codesOf = (request: unknown) =>
    body
      .safeParse(request, { reportInput: true })
      .error!.issues.map((issue) => admin.codeOf(issue, body));

  it.each([
    [
      "a name over 80 characters",
      { person: { ...valid.person, name: "a".repeat(81) } },
      "identity.person.name.too_long",
    ],
    ["an empty name", { person: { ...valid.person, name: "" } }, "identity.person.name.required"],
    ["an empty account name", { ...valid, account: { name: "" } }, "account.name.required"],
    ["an invalid email", { person: { email: "ana" } }, "email.invalid"],
    ["an empty email", { person: { email: "  " } }, "email.required"],
    ["a missing email", { person: {} }, "email.required"],
    ["an unknown language", { person: { ...valid.person, language: "fr" } }, "language.invalid"],
    ["an empty language", { person: { ...valid.person, language: "" } }, "language.invalid"],
    ["a blank language", { person: { ...valid.person, language: " " } }, "language.invalid"],
    [
      "a name of the wrong type",
      { person: { ...valid.person, name: 5 } },
      "request.field.malformed",
    ],
    ["a missing person", {}, "request.field.malformed"],
  ])("gives %s its lume code", (_, request, code) => {
    expect(codesOf(request)).toEqual([code]);
  });

  describe("where the endpoint requires the field", () => {
    const change = app.schemas.ChangeMeBody;

    it.each(["", " "])("gives a blank language %j language.required", (language) => {
      const issues = change.safeParse({ language }, { reportInput: true }).error!.issues;

      expect(issues.map((issue) => app.codeOf(issue, change))).toEqual(["language.required"]);
    });
  });

  describe("for a list of languages", () => {
    const languages = app.schemas.ChangeLanguagesBody;
    const codesIn = (list: unknown[]) =>
      languages
        .safeParse({ version: 1, languages: list }, { reportInput: true })
        .error!.issues.map((issue) => ({
          field: issue.path.join("."),
          code: app.codeOf(issue, languages),
        }));

    it.each([
      ["none", [], "languages", "languages.required"],
      ["a language twice", ["pt", "pt"], "languages", "languages.duplicate"],
      ["three of pt and en", ["pt", "en", "pt"], "languages", "languages.duplicate"],
      ["a language other than pt or en", ["pt", "fr"], "languages.1", "language.invalid"],
      ["a blank language", [" "], "languages.0", "language.invalid"],
    ])("gives %s what the API gives", (_, list, field, code) => {
      expect(codesIn(list)).toEqual([{ field, code }]);
    });

    it("takes one or two of pt and en, in either order", () => {
      for (const list of [["pt"], ["en"], ["pt", "en"], ["en", "pt"]]) {
        expect(languages.safeParse({ version: 1, languages: list }).success).toBe(true);
      }
    });
  });

  describe("where the endpoint never answers the field's required code", () => {
    const details = app.schemas.ChangeAccountDetailsBody;

    it.each(["", " "])("gives a blank whatsapp %j account.whatsapp.invalid", (whatsapp) => {
      const issues = details.safeParse({ version: 1, whatsapp }, { reportInput: true }).error!
        .issues;

      expect(issues.map((issue) => app.codeOf(issue, details))).toEqual([
        "account.whatsapp.invalid",
      ]);
    });
  });

  describe("with codes its schema names", () => {
    const upload = app.schemas.PrepareLogoUploadBody;
    const codeIn = (request: unknown) =>
      upload
        .safeParse(request, { reportInput: true })
        .error!.issues.map((issue) => app.codeOf(issue, upload));

    it.each([
      [
        "a type that isn't an image",
        { contentType: "image/gif", size: 1 },
        "account.logo.wrong_type",
      ],
      ["an empty type", { contentType: "", size: 1 }, "account.logo.wrong_type"],
      ["a size over 2 MB", { contentType: "image/png", size: 2097153 }, "account.logo.too_large"],
    ])("gives the API's code for %s", (_, request, code) => {
      expect(codeIn(request)).toEqual([code]);
    });

    it("takes an image of exactly 2 MB", () => {
      expect(upload.safeParse({ contentType: "image/webp", size: 2097152 }).success).toBe(true);
    });
  });

  describe("for a wine", () => {
    const wine = app.schemas.AddWineBody;
    const offer = { price: { cents: 1200, currency: "EUR" }, units: 1, volumeMl: 750 };
    const valid = { grapes: ["Touriga Nacional"], offers: [offer] };
    const refusalsIn = (request: unknown) =>
      wine
        .safeParse({ ...valid, ...(request as object) }, { reportInput: true })
        .error!.issues.map((issue) => ({
          field: issue.path.join("."),
          code: app.codeOf(issue, wine),
        }));

    it.each([
      ["a vintage before 1800", { vintage: 1799 }, "vintage", "cellar.vintage.invalid"],
      [
        "no units",
        { offers: [{ ...offer, units: 0 }] },
        "offers.0.units",
        "listing.offer.units_invalid",
      ],
      [
        "no volume",
        { offers: [{ ...offer, volumeMl: 0 }] },
        "offers.0.volumeMl",
        "listing.quantity.invalid",
      ],
      [
        "a price of 0",
        { offers: [{ ...offer, price: { cents: 0, currency: "EUR" } }] },
        "offers.0.price.cents",
        "listing.offer.price_invalid",
      ],
      [
        "a price below 0",
        { offers: [{ ...offer, price: { cents: -1, currency: "EUR" } }] },
        "offers.0.price.cents",
        "listing.offer.price_invalid",
      ],
      [
        "a price without its cents",
        { offers: [{ ...offer, price: { currency: "EUR" } }] },
        "offers.0.price.cents",
        "request.field.malformed",
      ],
      [
        "a price in another currency",
        { offers: [{ ...offer, price: { cents: 1200, currency: "USD" } }] },
        "offers.0.price.currency",
        "request.field.malformed",
      ],
      ["an alcohol below 0", { alcohol: -1 }, "alcohol", "cellar.alcohol.invalid"],
      ["an alcohol over 25%", { alcohol: 251 }, "alcohol", "cellar.alcohol.invalid"],
    ])("gives %s the code its schema names", (_, request, field, code) => {
      expect(refusalsIn(request)).toEqual([{ field, code }]);
    });

    it.each([
      [
        "a Portuguese name over 120 characters",
        { name: { pt: "a".repeat(121) } },
        "name.pt",
        "listing.name.too_long",
      ],
      [
        "English notes over 2000 characters",
        { notes: { en: "a".repeat(2001) } },
        "notes.en",
        "listing.description.too_long",
      ],
      [
        "an offer's Portuguese label over 80 characters",
        { offers: [{ ...offer, label: { pt: "a".repeat(81) } }] },
        "offers.0.label.pt",
        "listing.label.too_long",
      ],
    ])("gives %s its text's code, on its language", (_, request, field, code) => {
      expect(refusalsIn(request)).toEqual([{ field, code }]);
    });

    it("gives an empty grape its own code, as before the grapes had a maximum", () => {
      expect(refusalsIn({ grapes: [""] })).toEqual([
        { field: "grapes.0", code: "cellar.grape.required" },
      ]);
    });

    describe.each([
      ["AddWineBody", app.schemas.AddWineBody, {}],
      ["ChangeWineBody", app.schemas.ChangeWineBody, { version: 1 }],
    ] as const)("in %s", (_, body, extra) => {
      const refusalsOf = (request: object) =>
        body
          .safeParse({ ...valid, ...extra, ...request }, { reportInput: true })
          .error!.issues.map((issue) => ({
            field: issue.path.join("."),
            code: app.codeOf(issue, body),
          }));
      const grapes = (count: number) => Array.from({ length: count }, (_, i) => `Grape ${i}`);
      const offers = (count: number) =>
        Array.from({ length: count }, (_, i) => ({ ...offer, volumeMl: 100 + i }));

      it("gives 11 grapes cellar.grapes.too_many", () => {
        expect(refusalsOf({ grapes: grapes(11) })).toEqual([
          { field: "grapes", code: "cellar.grapes.too_many" },
        ]);
      });

      it("gives 21 offers listing.offers.too_many", () => {
        expect(refusalsOf({ offers: offers(21) })).toEqual([
          { field: "offers", code: "listing.offers.too_many" },
        ]);
      });

      it("takes 10 grapes and 20 offers", () => {
        expect(
          body.safeParse({ ...valid, ...extra, grapes: grapes(10), offers: offers(20) }).success,
        ).toBe(true);
      });
    });

    it("takes a vintage of 1800 and a name of 120 characters", () => {
      expect(
        wine.safeParse({ ...valid, vintage: 1800, name: { pt: "a".repeat(120) } }).success,
      ).toBe(true);
    });
  });

  describe("for any request", () => {
    const Body = z.object({
      name: z.record(z.string(), z.string().max(120)),
      count: z.int().min(2),
    });
    const codeOf = codeLookup({ Body }, { Body: { "name.*": "listing.name", count: "count" } });
    const valid = { name: { pt: "Vinho" }, count: 2 };
    const codesIn = (request: object) =>
      Body.safeParse({ ...valid, ...request }, { reportInput: true }).error!.issues.map((issue) =>
        codeOf(issue, Body),
      );

    it("gives a text over its maximum, in a map that isn't nullable, its code", () => {
      expect(codesIn({ name: { pt: "a".repeat(121) } })).toEqual(["listing.name.too_long"]);
    });

    it("gives a number below its minimum, with no code of its own, <schema>.too_small", () => {
      expect(codesIn({ count: 1 })).toEqual(["count.too_small"]);
    });

    it("gives a value in a map of lists or of objects its code", () => {
      const Nested = z.object({
        lists: z.record(z.string(), z.array(z.string().max(3))),
        objects: z.record(z.string(), z.object({ text: z.string().max(3) })),
      });
      const nested = codeLookup(
        { Nested },
        { Nested: { "lists.*[]": "list.text", "objects.*.text": "object.text" } },
      );
      const issues = Nested.safeParse(
        { lists: { pt: ["long"] }, objects: { pt: { text: "long" } } },
        { reportInput: true },
      ).error!.issues;

      expect(issues.map((issue) => nested(issue, Nested))).toEqual([
        "list.text.too_long",
        "object.text.too_long",
      ]);
    });

    it("gives a map that isn't one request.field.malformed", () => {
      expect(codesIn({ name: "Vinho" })).toEqual(["request.field.malformed"]);
    });
  });

  it("refuses a schema that isn't a request body", () => {
    const issue = body.safeParse({}).error!.issues[0]!;

    expect(() => admin.codeOf(issue, admin.schemas.InviteOwnerResponse)).toThrow();
  });
});
