import { codeLookup, refusalCheck } from "@cantilevr/lume-api-mutator";
import * as schemas from "./generated/api.zod.ts";
import { codesOf, fieldsOf, refusalCodes, refusalsOf } from "./generated/extras.ts";

export * from "./generated/api.ts";
export * from "./generated/extras.ts";
export { schemas };
export {
  configure,
  LumeApiError,
  clientCodes,
  type ClientCode,
  type FieldRefusal,
  type LumeRequestInit,
  type Settings,
} from "@cantilevr/lume-api-mutator";

export const codeOf = codeLookup(schemas, fieldsOf, codesOf, refusalsOf);

export const isRefusal = refusalCheck(refusalCodes);
