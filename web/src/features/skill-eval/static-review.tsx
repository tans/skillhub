import { useTranslation } from 'react-i18next'
import { Card } from '@/shared/ui/card'

interface StaticDimension {
  id: string
  checks: { id: string; present: boolean }[]
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value)
}

function isDimension(value: unknown): value is StaticDimension {
  return isRecord(value) && typeof value.id === 'string' &&
    Array.isArray(value.checks) && value.checks.length > 0 &&
    value.checks.every(check => isRecord(check) &&
      typeof check.id === 'string' && typeof check.present === 'boolean')
}

function points(scores: number[]) {
  return scores.map((score, index) => {
    const angle = 2 * Math.PI * index / scores.length
    const radius = 46 * score / 5
    return `${50 + radius * Math.sin(angle)}% ${50 - radius * Math.cos(angle)}%`
  }).join(', ')
}

export function StaticReview({ value, evaluatedAt }: { value: unknown; evaluatedAt?: string }) {
  const { t, i18n } = useTranslation()
  if (!isRecord(value) || value.rubric !== 'trace-static-v1' ||
    !Array.isArray(value.dimensions) || !value.dimensions.every(isDimension) ||
    value.dimensions.length !== 5) return null

  const dimensions = value.dimensions.map(dimension => ({
    ...dimension,
    score: 5 * dimension.checks.filter(check => check.present).length / dimension.checks.length,
  }))
  const scores = dimensions.map(dimension => dimension.score)
  const overall = scores.reduce((sum, score) => sum + score, 0) / scores.length
  const formatScore = new Intl.NumberFormat(i18n.resolvedLanguage, { minimumFractionDigits: 1, maximumFractionDigits: 1 })
  const date = evaluatedAt ? new Date(evaluatedAt) : null

  return <section className="space-y-4" aria-labelledby="static-review-title">
    <Card className="space-y-2 border-primary/20 bg-primary/5 p-5">
      <div className="flex flex-wrap items-baseline justify-between gap-2">
        <h3 id="static-review-title" className="text-lg font-semibold">{t('staticReview.title')}</h3>
        {date && Number.isFinite(date.getTime()) && <time dateTime={evaluatedAt} className="text-xs text-muted-foreground">
          {new Intl.DateTimeFormat(i18n.resolvedLanguage, { dateStyle: 'medium', timeStyle: 'short' }).format(date)}
        </time>}
      </div>
      <p className="text-sm leading-6 text-muted-foreground">{t('staticReview.method')}</p>
    </Card>
    <Card className="grid items-center gap-6 p-5 sm:grid-cols-[10rem_1fr]">
      <div className="relative mx-auto aspect-square w-36" aria-hidden="true">
        {[5, 4, 3, 2, 1].map(level => <div key={level}
          className="absolute inset-0 odd:bg-muted even:bg-background"
          style={{ clipPath: `polygon(${points(scores.map(() => level))})` }} />)}
        {dimensions.map(({ id }, index) => <div key={id}
          className="absolute left-1/2 top-1/2 h-[46%] w-px origin-top bg-border"
          style={{ transform: `rotate(${180 + index * 360 / dimensions.length}deg)` }} />)}
        <div className="absolute inset-0 bg-primary/50" style={{ clipPath: `polygon(${points(scores)})` }} />
      </div>
      <div className="space-y-2">
        <p className="text-sm text-muted-foreground">{t('staticReview.overall')}</p>
        <p className="text-4xl font-semibold tabular-nums">{formatScore.format(overall)} <span className="text-base text-muted-foreground">/ 5</span></p>
        <ul className="flex flex-wrap gap-x-4 gap-y-1 text-sm text-muted-foreground">
          {dimensions.map(({ id, score }) => <li key={id}>
            {t(`staticReview.dimensions.${id}`, { defaultValue: id })} · {formatScore.format(score)}
          </li>)}
        </ul>
      </div>
    </Card>
    <div className="grid gap-3 md:grid-cols-2">
      {dimensions.map(dimension => {
        const label = t(`staticReview.dimensions.${dimension.id}`, { defaultValue: dimension.id })
        return <Card className="space-y-3 p-4" key={dimension.id}>
          <div className="flex justify-between gap-3">
            <h4 className="font-medium">{label}</h4>
            <span className="shrink-0 text-sm tabular-nums">{formatScore.format(dimension.score)} / 5</span>
          </div>
          <div className="h-1.5 overflow-hidden rounded-full bg-muted" aria-hidden="true">
            <div className="h-full rounded-full bg-primary" style={{ width: `${dimension.score * 20}%` }} />
          </div>
          <ul className="space-y-2 text-sm">
            {dimension.checks.map(check => <li key={check.id} className="flex justify-between gap-3">
              <span>{t(`staticReview.checks.${check.id}`, { defaultValue: check.id })}</span>
              <span className={check.present ? 'shrink-0 text-foreground' : 'shrink-0 text-muted-foreground'}>
                {t(check.present ? 'staticReview.present' : 'staticReview.missing')}
              </span>
            </li>)}
          </ul>
        </Card>
      })}
    </div>
  </section>
}
