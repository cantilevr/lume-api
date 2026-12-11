import { readFileSync } from "node:fs";
import { describe, expect, it } from "vitest";
import * as admin from "../admin-client/src/index.ts";
import * as app from "../api-client/src/index.ts";

type Operation = {
  operationId: string;
  security: Record<string, string[]>[];
  requestBody?: unknown;
  responses: { default: { content: Record<string, { schema: { allOf: object[] } }> } };
};

const specOf = (file: string) => JSON.parse(readFileSync(file, "utf8"));

const operationsOf = (spec: { paths: Record<string, Record<string, Operation>> }) =>
  Object.values(spec.paths).flatMap((methods) => Object.values(methods));

const codesOf = (operation: Operation) =>
  operation.responses.default.content["application/problem+json"]!.schema.allOf.flatMap(
    (part) =>
      (part as { properties?: { code?: { enum?: string[] } } }).properties?.code?.enum ?? [],
  );

const capitalized = (id: string) => id[0]!.toUpperCase() + id.slice(1);

describe.each([
  {
    name: "@cantilevr/lume-api-client",
    client: app as Record<string, unknown>,
    file: "../openapi.json",
    heldOutsideAccounts: true,
  },
  {
    name: "@cantilevr/lume-api-admin-client",
    client: admin as Record<string, unknown>,
    file: "../openapi-admin.json",
    heldOutsideAccounts: false,
  },
])("$name", ({ client, file, heldOutsideAccounts }) => {
  const spec = specOf(file);
  const operations = operationsOf(spec);

  it("has a function for each operation, named after its id", () => {
    for (const operation of operations) {
      expect(client[operation.operationId]).toBeTypeOf("function");
    }
  });

  it("has a Zod schema for each request body", () => {
    for (const operation of operations.filter((each) => each.requestBody)) {
      expect(
        (client.schemas as Record<string, unknown>)[`${capitalized(operation.operationId)}Body`],
      ).toHaveProperty("safeParse");
    }
  });

  it("lists the spec's permissions", () => {
    expect(Object.values(client.Permission as object)).toEqual(
      spec.components.schemas.Permission.enum,
    );
  });

  it.runIf(heldOutsideAccounts)("lists the permissions held outside any account", () => {
    const held = spec.components.schemas.Permission["x-held-outside-accounts"];
    expect(held).not.toHaveLength(0);
    expect(client.ownPermissions).toEqual(held);
  });

  it.skipIf(heldOutsideAccounts)("has no permissions held outside any account", () => {
    expect(client).not.toHaveProperty("ownPermissions");
  });

  it("gives each operation's permission by its id", () => {
    expect(client.permissionOf).toEqual(
      Object.fromEntries(
        operations.map((operation) => [
          operation.operationId,
          operation.security.flatMap((requirement) => Object.values(requirement).flat())[0],
        ]),
      ),
    );
  });

  it("gives each operation's refusal codes by its id", () => {
    expect(client.refusalsOf).toEqual(
      Object.fromEntries(
        operations.map((operation) => [operation.operationId, codesOf(operation)]),
      ),
    );
  });

  it("lists every refusal code in the spec once", () => {
    expect(client.refusalCodes).toEqual([...new Set(operations.flatMap(codesOf))].sort());
  });

  it("gives each request body's fields their value types", () => {
    expect(Object.keys(client.fieldsOf as object).sort()).toEqual(
      operations
        .filter((each) => each.requestBody)
        .map((each) => `${capitalized(each.operationId)}Body`)
        .sort(),
    );
  });
});

describe("The api client's addWine", () => {
  it("knows the value type of each of its fields, a translated text's under any language, a price's, and its lists'", () => {
    expect(app.fieldsOf.AddWineBody).toEqual({
      alcohol: "cellar.alcohol",
      grapes: "cellar.grapes",
      "grapes[]": "cellar.grape",
      "name.*": "listing.name",
      "notes.*": "listing.description",
      offers: "listing.offers",
      "offers[].label.*": "listing.label",
      "offers[].price.cents": "listing.offer.price.cents",
      "offers[].price.currency": "listing.offer.price.currency",
      "offers[].units": "listing.offer.units",
      "offers[].volumeMl": "listing.offer.volume",
      producer: "cellar.producer",
      region: "cellar.region",
      vintage: "cellar.vintage",
    });
  });
});

describe("The api client's wine bodies", () => {
  it("export the most grapes and offers a wine takes", () => {
    expect(app.schemas.addWineBodyGrapesMax).toBe(10);
    expect(app.schemas.changeWineBodyGrapesMax).toBe(10);
    expect(app.schemas.addWineBodyOffersMax).toBe(20);
    expect(app.schemas.changeWineBodyOffersMax).toBe(20);
  });

  it("know their lists' value types in both bodies", () => {
    expect(app.fieldsOf.ChangeWineBody).toMatchObject({
      grapes: "cellar.grapes",
      "grapes[]": "cellar.grape",
      offers: "listing.offers",
    });
  });
});

describe("The admin client's inviteOwner", () => {
  it("knows the value type of each of its fields", () => {
    expect(admin.fieldsOf.InviteOwnerBody).toEqual({
      "account.name": "account.name",
      "account.products[]": "account.product",
      "person.email": "email",
      "person.language": "language",
      "person.name": "identity.person.name",
    });
  });

  it("names the permission to invite an owner", () => {
    expect(admin.permissionOf.inviteOwner).toBe("account:owners:invite");
  });

  it("can be refused with its own codes and the machinery's", () => {
    expect(admin.refusalsOf.inviteOwner).toEqual(
      expect.arrayContaining(["account.invite.in_progress", "email.invalid", "server.error"]),
    );
  });

  describe("request schema", () => {
    const valid = {
      person: { email: "ana@casa.pt", name: "Ana", language: "pt" },
      account: { name: "Casa", products: ["cellar"] },
    };

    it("takes a request the API takes", () => {
      expect(admin.schemas.InviteOwnerBody.safeParse(valid).success).toBe(true);
      expect(
        admin.schemas.InviteOwnerBody.safeParse({ person: { email: "ana@casa.pt" } }).success,
      ).toBe(true);
    });

    it.each([
      ["a missing person", { account: valid.account }],
      ["an invalid email", { ...valid, person: { ...valid.person, email: "ana" } }],
      [
        "an email over 254 characters",
        { ...valid, person: { ...valid.person, email: `${"a".repeat(250)}@casa.pt` } },
      ],
      ["an empty name", { ...valid, person: { ...valid.person, name: "" } }],
      [
        "a name over 80 characters",
        { ...valid, person: { ...valid.person, name: "a".repeat(81) } },
      ],
      ["an unknown language", { ...valid, person: { ...valid.person, language: "fr" } }],
      ["an account name over 80 characters", { ...valid, account: { name: "a".repeat(81) } }],
    ])("refuses %s", (_, request) => {
      expect(admin.schemas.InviteOwnerBody.safeParse(request).success).toBe(false);
    });
  });
});
