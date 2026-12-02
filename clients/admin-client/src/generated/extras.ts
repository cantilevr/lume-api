import type { Permission } from './api.ts'

export const permissionOf = {
  "inviteOwner": "account:owners:invite"
} as const satisfies Record<string, Permission>

export const refusalsOf = {
  "inviteOwner": [
    "email.required",
    "email.too_long",
    "email.invalid",
    "identity.person.name.too_long",
    "identity.person.name.required",
    "language.invalid",
    "account.name.too_long",
    "account.name.required",
    "account.product.unknown",
    "account.invite.in_progress",
    "request.malformed",
    "request.field.malformed",
    "request.field.unknown",
    "request.idempotency_key.missing",
    "request.idempotency_key.invalid",
    "command.occurred_at.invalid",
    "auth.required",
    "access.denied",
    "product.off",
    "request.route_unknown",
    "request.method_not_allowed",
    "conflict.stale",
    "command.in_progress",
    "command.already_done",
    "request.unsupported_type",
    "request.invalid",
    "command.id_reused",
    "server.error",
    "server.unavailable"
  ]
} as const

export const refusalCodes = [
  "access.denied",
  "account.invite.in_progress",
  "account.name.required",
  "account.name.too_long",
  "account.product.unknown",
  "auth.required",
  "command.already_done",
  "command.id_reused",
  "command.in_progress",
  "command.occurred_at.invalid",
  "conflict.stale",
  "email.invalid",
  "email.required",
  "email.too_long",
  "identity.person.name.required",
  "identity.person.name.too_long",
  "language.invalid",
  "product.off",
  "request.field.malformed",
  "request.field.unknown",
  "request.idempotency_key.invalid",
  "request.idempotency_key.missing",
  "request.invalid",
  "request.malformed",
  "request.method_not_allowed",
  "request.route_unknown",
  "request.unsupported_type",
  "server.error",
  "server.unavailable"
] as const

export type RefusalCode = 'access.denied' | 'account.invite.in_progress' | 'account.name.required' | 'account.name.too_long' | 'account.product.unknown' | 'auth.required' | 'command.already_done' | 'command.id_reused' | 'command.in_progress' | 'command.occurred_at.invalid' | 'conflict.stale' | 'email.invalid' | 'email.required' | 'email.too_long' | 'identity.person.name.required' | 'identity.person.name.too_long' | 'language.invalid' | 'product.off' | 'request.field.malformed' | 'request.field.unknown' | 'request.idempotency_key.invalid' | 'request.idempotency_key.missing' | 'request.invalid' | 'request.malformed' | 'request.method_not_allowed' | 'request.route_unknown' | 'request.unsupported_type' | 'server.error' | 'server.unavailable'
