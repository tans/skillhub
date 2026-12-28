import type { AuthMethod } from '@/api/types'

/** Only select the backend-advertised, same-origin OneAuth authorization entry. */
export function findOneAuthEntry(methods?: AuthMethod[]): AuthMethod | undefined {
  return methods?.find((method) =>
    method.methodType === 'OAUTH_REDIRECT'
    && method.provider === 'oneauth'
    && typeof method.actionUrl === 'string'
    && (method.actionUrl === '/oauth2/authorization/oneauth/start'
      || method.actionUrl.startsWith('/oauth2/authorization/oneauth/start?')),
  )
}
