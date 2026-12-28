import { Link } from '@tanstack/react-router'
import { Trans, useTranslation } from 'react-i18next'
import type { AuthMethod } from '@/api/types'
import { AuthShell } from './auth-shell'
import { findOneAuthEntry } from './oneauth-entry'
import { useAuthMethods } from './use-auth-methods'
import { withBasePath } from '@/shared/lib/base-path'

/** Ordinary public navigation skips the provider-selection page when OneAuth is available. */
export function PrimaryLoginLink() {
  const { t } = useTranslation()
  const { data } = useAuthMethods()
  const oneAuth = findOneAuthEntry(data)
  const className = 'hover:opacity-80 transition-opacity'
  if (oneAuth) {
    return <a data-analytics-id="auth.login.open" href={withBasePath(oneAuth.actionUrl)} className={className}>{t('nav.login')}</a>
  }
  return <Link data-analytics-id="auth.login.open" to="/login" className={className}>{t('nav.login')}</Link>
}

/** Protected routes, direct /login visits and callback retries still have one explicit entry. */
export function OneAuthLoginEntry({ method, disabledMessage }: { method: AuthMethod; disabledMessage?: string | null }) {
  const { t } = useTranslation()
  return (
    <AuthShell>
      <div className="flex flex-col gap-5">
        <h1 className="text-3xl font-bold tracking-tight text-foreground">{t('login.title')}</h1>
        {disabledMessage ? <p role="alert" className="text-sm text-destructive">{disabledMessage}</p> : null}
        <a data-analytics-id="auth.oauth.request"
          href={withBasePath(method.actionUrl)}
          className="inline-flex h-11 w-full items-center justify-center rounded-[var(--control-radius)] bg-primary px-3 text-sm font-medium text-primary-foreground hover:bg-primary/90 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring"
        >
          {t('loginButton.loginWith', { name: method.displayName })}
        </a>
        <p className="text-center text-xs text-muted-foreground">
          <Trans t={t} i18nKey="login.agreement" components={{
            terms: <Link data-analytics-id="navigation.terms.open" to="/terms" className="text-primary hover:underline" />,
            privacy: <Link data-analytics-id="navigation.privacy.open" to="/privacy" className="text-primary hover:underline" />,
          }} />
        </p>
      </div>
    </AuthShell>
  )
}
