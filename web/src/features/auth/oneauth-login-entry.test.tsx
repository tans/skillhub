/** @vitest-environment jsdom */
import { cleanup, render, screen } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import type { AuthMethod } from '@/api/types'

const fixture = vi.hoisted(() => ({ methods: [] as AuthMethod[] }))
vi.mock('@tanstack/react-router', () => ({
  Link: ({ to, children }: { to: string; children: React.ReactNode }) => <a href={to}>{children}</a>,
}))
vi.mock('react-i18next', () => ({ useTranslation: () => ({ t: (key: string) => key }), Trans: () => null }))
vi.mock('./auth-shell', () => ({ AuthShell: ({ children }: { children: React.ReactNode }) => children }))
vi.mock('./use-auth-methods', () => ({ useAuthMethods: () => ({ data: fixture.methods }) }))
vi.mock('@/shared/lib/base-path', () => ({ withBasePath: (path: string) => '/base' + path }))

import { PrimaryLoginLink } from './oneauth-login-entry'

afterEach(() => { cleanup(); fixture.methods = [] })

describe('public login link', () => {
  it('directly navigates to the OneAuth authorization URL when advertised', () => {
    fixture.methods = [
      { id: 'oauth-jai', methodType: 'OAUTH_REDIRECT', provider: 'jai', displayName: 'JAI', actionUrl: '/oauth2/authorization/jai' },
      { id: 'oauth-oneauth', methodType: 'OAUTH_REDIRECT', provider: 'oneauth', displayName: 'OneAuth', actionUrl: '/oauth2/authorization/oneauth/start' },
    ]
    render(<PrimaryLoginLink />)
    expect(screen.getByRole('link', { name: 'nav.login' }).getAttribute('href')).toBe('/base/oauth2/authorization/oneauth/start')
  })
  it('retains the normal route when OneAuth is absent', () => {
    render(<PrimaryLoginLink />)
    expect(screen.getByRole('link', { name: 'nav.login' }).getAttribute('href')).toBe('/login')
  })
})
