import type { Permission } from './api.ts'

export const permissionOf = {} as const satisfies Record<string, Permission>

export const refusalsOf = {} as const

export const refusalCodes = [] as const

export type RefusalCode = never
