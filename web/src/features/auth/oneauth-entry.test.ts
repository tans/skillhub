import { describe, expect, it } from 'vitest'
import type { AuthMethod } from '@/api/types'
import { findOneAuthEntry } from './oneauth-entry'

const oneAuth: AuthMethod = {
  id: 'oauth-oneauth', methodType: 'OAUTH_REDIRECT', provider: 'oneauth',
  displayName: 'OneAuth', actionUrl: '/oauth2/authorization/oneauth/start?returnTo=%2Fdashboard',
}

describe('findOneAuthEntry', () => {
  it('keeps the exact backend-provided action and return target', () => {
    expect(findOneAuthEntry([{ ...oneAuth, provider: 'jai', actionUrl: '/oauth2/authorization/jai' }, oneAuth])).toBe(oneAuth)
  })
  it.each(['https://other.example/oauth2/authorization/oneauth/start', '//other.example', '/oauth2/authorization/oneauth', '/oauth2/authorization/oneauth/start/other'])('rejects unrelated or external action %s', (actionUrl) => {
    expect(findOneAuthEntry([{ ...oneAuth, actionUrl }])).toBeUndefined()
  })
  it('preserves upstream deployments without OneAuth', () => {
    expect(findOneAuthEntry(undefined)).toBeUndefined()
    expect(findOneAuthEntry([{ ...oneAuth, provider: 'jai' }])).toBeUndefined()
  })
})
