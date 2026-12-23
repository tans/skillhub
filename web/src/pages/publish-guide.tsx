import { useEffect, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { ensureCsrfHeaders, fetchJson, tokenApi } from '@/api/client'
import type { ApiToken } from '@/api/types'
import { useAuth } from '@/features/auth/use-auth'
import { CopyButton } from '@/shared/components/copy-button'
import { APP_FRAME_CLASS_NAME } from '@/shared/lib/layout-frame'

export function selectPublishingToken(tokens: ApiToken[]) {
  const eligible = tokens.filter((token) =>
    'recoverable' in token && token.recoverable === true &&
    token.capabilities?.includes('skill:submit') &&
    (!token.expiresAt || Date.parse(token.expiresAt) > Date.now()),
  )
  return eligible.find((token) => /^默认(?: \(\d+\))?$/.test(token.name)) ?? eligible[0]
}

async function loadPublishingToken(isActive: () => boolean): Promise<string | null> {
  // The existing idempotent provisioning policy also covers existing accounts.
  // It never recreates a revoked managed default or rotates an existing token.
  const headers = await ensureCsrfHeaders()
  if (!isActive()) return null
  await fetchJson<{ created: boolean }>('/api/v1/tokens/default', {
    method: 'POST', headers, cache: 'no-store',
  })
  const tokens: ApiToken[] = []
  for (let page = 0; isActive(); page += 1) {
    const result = await tokenApi.getTokens({ page, size: 100, status: 'ACTIVE' })
    tokens.push(...result.items)
    if ((page + 1) * result.size >= result.total || !result.items.length || !result.size) break
  }
  if (!isActive()) return null
  const selected = selectPublishingToken(tokens)
  if (!selected) return null
  const revealHeaders = await ensureCsrfHeaders()
  if (!isActive()) return null
  const result = await fetchJson<{ token: string }>(`/api/v1/tokens/${selected.id}/reveal`, {
    method: 'POST', headers: revealHeaders, cache: 'no-store',
  })
  return isActive() && result.token ? result.token : null
}

function PersonalPublishPrompt() {
  const { t } = useTranslation()
  const [token, setToken] = useState<string | null>(null)
  const [loading, setLoading] = useState(true)
  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    let active = true
    setToken(null)
    setLoading(true)
    loadPublishingToken(() => active)
      .then((value) => { if (active) setToken(value) })
      .catch(() => { if (active) setToken(null) })
      .finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [attempt])

  const prompt = token ? t('publishGuide.prompt', { token, interpolation: { escapeValue: false } }) : null
  return (
    <main className="w-full py-12 md:py-16">
      <div className={`${APP_FRAME_CLASS_NAME} mx-auto max-w-4xl space-y-5`}>
        <h1 className="text-3xl font-semibold tracking-tight text-foreground md:text-4xl">{t('publishGuide.title')}</h1>
        <p className="text-sm leading-6 text-muted-foreground">{t('publishGuide.promptDescription')}</p>
        {loading ? (
          <p role="status" className="text-sm text-muted-foreground">{t('publishGuide.loadingToken')}</p>
        ) : prompt ? (
          <div className="overflow-hidden rounded-xl border border-border bg-card shadow-sm">
            <div className="flex items-center justify-between gap-4 border-b border-border px-4 py-3">
              <span className="text-sm font-medium text-foreground">{t('publishGuide.promptLabel')}</span>
              <CopyButton text={prompt} ariaLabel={t('publishGuide.copyPrompt')} />
            </div>
            <pre className="max-h-[34rem] overflow-auto whitespace-pre-wrap break-all p-5 text-sm leading-6 text-foreground"><code>{prompt}</code></pre>
          </div>
        ) : (
          <div role="alert" className="space-y-2 text-sm text-muted-foreground">
            <p>{t('publishGuide.tokenUnavailable')}</p>
            <button type="button" className="text-primary underline" onClick={() => setAttempt((value) => value + 1)}>{t('publishGuide.retry')}</button>
          </div>
        )}
        {prompt && <p className="text-xs text-muted-foreground">{t('publishGuide.credentialNotice')}</p>}
      </div>
    </main>
  )
}

export function PublishGuidePage() {
  const { user } = useAuth()
  // Unmount the credential-bearing view on logout or account change.
  return user ? <PersonalPublishPrompt key={user.userId} /> : null
}
