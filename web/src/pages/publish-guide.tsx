import { useTranslation } from 'react-i18next'
import { ArrowRight, KeyRound, Terminal } from 'lucide-react'
import { Link } from '@tanstack/react-router'
import { CopyButton } from '@/shared/components/copy-button'
import { APP_FRAME_CLASS_NAME } from '@/shared/lib/layout-frame'

export function PublishGuidePage() {
  const { t } = useTranslation()
  const prompt = t('publishGuide.prompt')

  return (
    <main className="w-full py-12 md:py-16">
      <div className={`${APP_FRAME_CLASS_NAME} mx-auto max-w-4xl space-y-10`}>
        <header className="space-y-4">
          <p className="text-xs font-semibold uppercase tracking-[0.16em] text-muted-foreground">SkillHub</p>
          <h1 className="text-3xl font-semibold tracking-tight text-foreground md:text-4xl">{t('publishGuide.title')}</h1>
          <p className="max-w-3xl text-base leading-7 text-muted-foreground">{t('publishGuide.intro')}</p>
        </header>

        <section className="grid gap-4 md:grid-cols-2" aria-label={t('publishGuide.pathsTitle')}>
          <article className="rounded-xl border border-border bg-card p-5 shadow-sm">
            <div className="mb-3 flex items-center gap-2 text-foreground">
              <Terminal className="h-4 w-4" aria-hidden="true" />
              <h2 className="font-semibold">{t('publishGuide.cliTitle')}</h2>
            </div>
            <p className="mb-4 text-sm leading-6 text-muted-foreground">{t('publishGuide.cliDescription')}</p>
            <pre className="overflow-x-auto rounded-lg bg-secondary p-4 text-sm text-foreground"><code>{'npm install -g skicli'}</code></pre>
            <pre className="mt-3 overflow-x-auto rounded-lg bg-secondary p-4 text-sm text-foreground"><code>{'skicli login --registry https://skillhub.minapp.xin\nskicli publish ./my-skill --namespace <your-space> --visibility public --registry https://skillhub.minapp.xin'}</code></pre>
            <p className="mt-3 text-xs leading-5 text-muted-foreground">{t('publishGuide.cliNote')}</p>
            <Link to="/dashboard/tokens" className="mt-4 inline-flex items-center gap-2 text-sm font-medium text-primary hover:underline">
              <KeyRound className="h-4 w-4" aria-hidden="true" />
              {t('publishGuide.manageToken')}
            </Link>
          </article>

          <article className="rounded-xl border border-border bg-card p-5 shadow-sm">
            <h2 className="mb-3 font-semibold text-foreground">{t('publishGuide.guestTitle')}</h2>
            <p className="mb-4 text-sm leading-6 text-muted-foreground">{t('publishGuide.guestDescription')}</p>
            <pre className="overflow-x-auto rounded-lg bg-secondary p-4 text-sm text-foreground"><code>{'npm install -g skicli\nskicli install @global/skillhub-publish --version 0.2.0 --scope user --agent codex --registry https://skillhub.minapp.xin'}</code></pre>
            <p className="mt-3 text-xs leading-5 text-muted-foreground">{t('publishGuide.guestNote')}</p>
            <p className="mt-3 border-l-2 border-amber-500/60 pl-3 text-xs leading-5 text-muted-foreground">{t('publishGuide.credentialNotice')}</p>
          </article>
        </section>

        <section className="space-y-4">
          <div>
            <h2 className="text-xl font-semibold text-foreground">{t('publishGuide.promptTitle')}</h2>
            <p className="mt-2 text-sm leading-6 text-muted-foreground">{t('publishGuide.promptDescription')}</p>
          </div>
          <div className="overflow-hidden rounded-xl border border-border bg-card shadow-sm">
            <div className="flex items-center justify-between gap-4 border-b border-border px-4 py-3">
              <span className="text-sm font-medium text-foreground">{t('publishGuide.promptLabel')}</span>
              <CopyButton text={prompt} ariaLabel={t('publishGuide.copyPrompt')} />
            </div>
            <pre className="max-h-[34rem] overflow-auto whitespace-pre-wrap p-5 text-sm leading-6 text-foreground"><code>{prompt}</code></pre>
          </div>
        </section>

        <aside className="rounded-xl border border-amber-500/30 bg-amber-500/5 p-5">
          <h2 className="font-semibold text-foreground">{t('publishGuide.reviewTitle')}</h2>
          <p className="mt-2 text-sm leading-6 text-muted-foreground">{t('publishGuide.reviewDescription')}</p>
        </aside>

        <div className="flex flex-wrap gap-3">
          <Link to="/search" search={{ q: '', sort: 'relevance', page: 0, starredOnly: false }} className="inline-flex items-center gap-2 rounded-md bg-primary px-4 py-2 text-sm font-medium text-primary-foreground hover:bg-primary/90">
            {t('publishGuide.browseSkills')} <ArrowRight className="h-4 w-4" aria-hidden="true" />
          </Link>
          <a href="https://github.com/tans/skillhub/blob/main/docs/skillhub/guide/skill-publish.md" target="_blank" rel="noreferrer" className="inline-flex items-center rounded-md border border-border bg-background px-4 py-2 text-sm font-medium text-foreground hover:bg-accent">{t('publishGuide.fullGuide')}</a>
        </div>
      </div>
    </main>
  )
}
