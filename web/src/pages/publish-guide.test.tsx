// @vitest-environment jsdom
import { cleanup, render, screen, waitFor } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import type { ApiToken } from '@/api/types'
import { PublishGuidePage, selectPublishingToken } from './publish-guide'

const api = vi.hoisted(() => ({
  user: null as { userId: string } | null,
  fetchJson: vi.fn(),
  getTokens: vi.fn(),
}))
vi.mock('@/features/auth/use-auth', () => ({ useAuth: () => ({ user: api.user }) }))
vi.mock('@/api/client', () => ({
  ensureCsrfHeaders: async () => new Headers(),
  fetchJson: api.fetchJson,
  tokenApi: { getTokens: api.getTokens },
}))
vi.mock('react-i18next', () => ({
  useTranslation: () => ({ t: (key: string, options?: { token?: string }) =>
    key === 'publishGuide.prompt' ? 'Fixture prompt: ' + options?.token : key }),
}))
vi.mock('@/shared/components/copy-button', () => ({
  CopyButton: ({ text }: { text: string }) => <button data-copy={text}>Copy</button>,
}))

const token = (id: number, name: string, options: object = {}) => ({
  id, name, tokenPrefix: 'fixture', createdAt: '2026-01-01',
  recoverable: true, capabilities: ['skill:submit'], ...options,
} as ApiToken)

afterEach(() => {
  cleanup()
  api.user = null
  vi.clearAllMocks()
})

describe('personal publishing guide', () => {
  it('prefers the existing default over another eligible credential', () => {
    expect(selectPublishingToken([token(1, 'other'), token(2, '默认 (2)')])?.id).toBe(2)
  })
  it('excludes expired, unrecoverable and read-only credentials', () => {
    expect(selectPublishingToken([
      token(1, '默认', { recoverable: false }),
      token(2, 'expired', { expiresAt: '2000-01-01' }),
      token(3, 'readonly', { capabilities: ['skill:read'] }),
    ])).toBeUndefined()
  })
  it('reuses an eligible personal credential if there is no managed default', () => {
    expect(selectPublishingToken([token(5, 'personal')])?.id).toBe(5)
  })
  it('never fetches a credential for a visitor and removes it on logout', async () => {
    const view = render(<PublishGuidePage />)
    expect(api.fetchJson).not.toHaveBeenCalled()
    api.user = { userId: 'test-owner' }
    api.getTokens.mockResolvedValue({ items: [token(5, '默认')], total: 1, page: 0, size: 100 })
    api.fetchJson.mockImplementation(async (url: string) =>
      url.endsWith('/reveal') ? { token: 'fixture-secret-value' } : { created: false })
    view.rerender(<PublishGuidePage />)
    const copy = await screen.findByRole('button', { name: 'Copy' })
    expect(copy.getAttribute('data-copy')).toBe('Fixture prompt: fixture-secret-value')
    expect(api.fetchJson).toHaveBeenCalledWith('/api/v1/tokens/5/reveal',
      expect.objectContaining({ method: 'POST', cache: 'no-store' }))
    api.user = null
    view.rerender(<PublishGuidePage />)
    await waitFor(() => expect(screen.queryByText('Fixture prompt: fixture-secret-value')).toBeNull())
    expect(screen.queryByRole('button', { name: 'Copy' })).toBeNull()
  })
})
