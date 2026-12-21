import { useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { fetchJson, getCsrfHeaders } from '@/api/client'
import { Button } from '@/shared/ui/button'
import { Card } from '@/shared/ui/card'
import { Textarea } from '@/shared/ui/textarea'
import { StaticReview } from './static-review'
import { copyToClipboard } from '@/shared/lib/clipboard'

interface EvalCase { id: string; prompt: string; acceptance: string[]; forbidden: string[] }
interface Suite { id: string; definition: { cases: EvalCase[] }; createdAt: string }
interface CaseResult { caseId: string; repeats: number; baselinePassed: number; skillPassed: number }
interface Report { id: string; suiteId: string; agent: string; model: string; engine: string; cases: CaseResult[]; createdAt: string }
interface EvalRun {
  eventId: string
  skillVersion: string
  versionStatus: string
  manifestSha256: string
  status: string
  evaluationSkill?: string | null
  evaluationSkillVersion?: string | null
  suiteRef?: string | null
  suiteVersion?: string | null
  agentId?: string | null
  runtimeId?: string | null
  model?: string | null
  score?: number | null
  summary?: string | null
  multicaIssueId?: string | null
  report: Record<string, unknown>
  hookStatus: string
  hookAttempts?: number | null
  hookLastErrorCode?: string | null
  createdAt: string
  finishedAt?: string | null
}
interface Overview { suite: Suite | null; reports: Report[]; runs: EvalRun[] }

function EvalRunReport({ report }: { report: Record<string, unknown> }) {
  const { t } = useTranslation()
  const sections = Array.isArray(report.sections) ? report.sections.filter(isRecord) : []
  const agents = Array.isArray(report.agents) ? report.agents.filter(isRecord) : []
  const cases = Array.isArray(report.cases) ? report.cases.filter(isRecord) : []
  const metrics = isRecord(report.metrics) ? report.metrics : null
  const artifacts = Array.isArray(report.artifacts) ? report.artifacts.filter(isRecord) : []
  const known = new Set(['summary', 'metrics', 'sections', 'agents', 'cases', 'artifacts', 'staticReview', 'agentStaticReview'])
  const extra = Object.fromEntries(Object.entries(report).filter(([key]) => !known.has(key)))
  return <div className="space-y-3">
    {typeof report.summary === 'string' ? <p className="text-sm leading-6">{report.summary}</p> : null}
    {metrics ? <div className="grid gap-2 sm:grid-cols-2 lg:grid-cols-4">{Object.entries(metrics).map(([key, value]) => <Card key={key} className="p-3"><p className="text-xs text-muted-foreground">{key}</p><p className="break-words font-semibold">{displayValue(value)}</p></Card>)}</div> : null}
    {sections.map((section, index) => <Card key={String(section.id ?? index)} className="space-y-2 p-3"><h5 className="font-medium">{String(section.title ?? section.name ?? t('skillEval.reportSection'))}</h5><ReportValue value={section.content ?? section.items ?? section} /></Card>)}
    {agents.length ? <div className="space-y-2">{agents.map((agent, index) => <Card key={String(agent.id ?? agent.agentId ?? index)} className="space-y-2 p-3"><div className="flex flex-wrap justify-between gap-2"><strong className="text-sm">{String(agent.name ?? agent.agentId ?? `Agent ${index + 1}`)}</strong><span className="text-xs text-muted-foreground">{[agent.runtimeId, agent.model, agent.status, agent.score !== undefined ? `${t('skillEval.score')}: ${String(agent.score)}` : null].filter(Boolean).join(' · ')}</span></div>{agent.summary !== undefined ? <ReportValue value={agent.summary} /> : null}{agent.evidence !== undefined ? <details><summary className="cursor-pointer text-xs">{t('skillEval.evidence')}</summary><ReportValue value={agent.evidence} /></details> : null}{agent.output !== undefined ? <details><summary className="cursor-pointer text-xs">{t('skillEval.output')}</summary><ReportValue value={agent.output} /></details> : null}</Card>)}</div> : null}
    {cases.length ? <div className="space-y-2">{cases.map((item, index) => <details key={String(item.id ?? item.caseId ?? index)} className="rounded-md border p-3"><summary className="cursor-pointer text-sm font-medium">{String(item.name ?? item.caseId ?? `Case ${index + 1}`)}{item.status ? ` · ${String(item.status)}` : ''}{item.score !== undefined ? ` · ${t('skillEval.score')}: ${String(item.score)}` : ''}</summary><ReportValue value={Object.fromEntries(Object.entries(item).filter(([key]) => !['id', 'name', 'caseId', 'status', 'score'].includes(key)))} /></details>)}</div> : null}
    {artifacts.length ? <div className="space-y-2">{artifacts.map((item, index) => <Card key={String(item.id ?? index)} className="flex flex-wrap items-center justify-between gap-2 p-3"><span className="text-sm">{String(item.name ?? item.type ?? t('skillEval.artifact'))}</span>{safeHttpUrl(item.url) ? <a className="text-sm underline" href={safeHttpUrl(item.url)!} target="_blank" rel="noreferrer">{t('skillEval.openArtifact')}</a> : null}{typeof item.sha256 === 'string' ? <code className="break-all text-xs text-muted-foreground">SHA-256 {item.sha256}</code> : null}</Card>)}</div> : null}
    {Object.keys(extra).length ? <details><summary className="cursor-pointer text-sm font-medium">{t('skillEval.additionalData')}</summary><ReportValue value={extra} /></details> : null}
    {Object.keys(report).every(key => key === 'staticReview' || key === 'agentStaticReview') ? <p className="text-xs text-muted-foreground">{t('skillEval.noRunReport')}</p> : null}
  </div>
}

function ReportValue({ value }: { value: unknown }) {
  return <pre className="mt-2 max-h-80 overflow-auto whitespace-pre-wrap break-words rounded bg-muted p-3 text-xs">{displayValue(value)}</pre>
}

function displayValue(value: unknown): string {
  return typeof value === 'string' ? value : JSON.stringify(value, null, 2)
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value)
}

function safeHttpUrl(value: unknown): string | null {
  if (typeof value !== 'string') return null
  try {
    const url = new URL(value)
    return url.protocol === 'http:' || url.protocol === 'https:' ? url.toString() : null
  } catch { return null }
}

const sample = JSON.stringify({ cases: [{ id: 'sample', prompt: 'Summarize the supplied fixture.', acceptance: ['Preserves the facts'], forbidden: ['Invents dates'] }] }, null, 2)

export function summarizeEval(cases: CaseResult[]) {
  const total = cases.reduce((sum, item) => sum + item.repeats, 0)
  const baseline = total ? 100 * cases.reduce((sum, item) => sum + item.baselinePassed, 0) / total : 0
  const skill = total ? 100 * cases.reduce((sum, item) => sum + item.skillPassed, 0) / total : 0
  return { total, baseline, skill, lift: skill - baseline }
}

export function SkillEvalPanel({ skillId, versionId, actorId, canManage }: {
  skillId: string; versionId: string; actorId: string; canManage: boolean
}) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const queryKey = ['skill-eval', actorId, skillId, versionId]
  const endpoint = '/api/v1/skill-evals/' + encodeURIComponent(skillId) + '/' + encodeURIComponent(versionId)
  const [definition, setDefinition] = useState(sample)
  const [report, setReport] = useState('')
  const [invalid, setInvalid] = useState(false)
  const [copyError, setCopyError] = useState(false)
  const query = useQuery({
    queryKey,
    queryFn: () => fetchJson<Overview>(endpoint),
    retry: false,
    gcTime: 0,
    refetchInterval: query => query.state.data?.runs.some(run =>
      run.status === 'RUNNING' || (run.status === 'PENDING' && run.hookStatus !== 'DISABLED'),
    ) ? 15_000 : false,
  })
  const mutation = useMutation({
    mutationFn: ({ route, body }: { route: string; body: unknown }) => fetchJson<Overview>(endpoint + route, {
      method: 'POST', headers: getCsrfHeaders({ 'Content-Type': 'application/json' }), body: JSON.stringify(body),
    }),
    onSuccess: (data) => { queryClient.setQueryData(queryKey, data); setReport('') },
  })
  function submit(route: string, value: string) {
    setInvalid(false)
    mutation.reset()
    let body: unknown
    try { body = JSON.parse(value) } catch { setInvalid(true); return }
    mutation.mutate({ route, body })
  }

  if (query.isLoading) return <p role="status">{t('skillEval.loading')}</p>
  if (query.isError) return <p role="alert">{t('skillEval.error')}</p>
  const suite = query.data?.suite
  const staticRun = query.data?.runs?.find(run => run.report?.staticReview != null)
  return <div className="space-y-4">
    <p className="text-sm text-muted-foreground">{t('skillEval.staticAgentNotice')}</p>
    <h3 className="font-semibold">{t('skillEval.automaticRuns')}</h3>
    {query.data?.runs?.length ? query.data.runs.map(run => {
      const review = isRecord(run.report?.agentStaticReview) ? run.report.agentStaticReview : null
      return <Card key={run.eventId} className="space-y-3 p-4">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <h4 className="font-medium">{t('skillEval.agentReview')} · {run.skillVersion}</h4>
          <span className="rounded-full border px-2.5 py-1 text-xs">
            {review && run.status === 'PASSED'
              ? t('skillEval.reviewCompleted')
              : t(`skillEval.runStatus.${run.status}`, { defaultValue: run.status })}
          </span>
        </div>
        <p className="text-xs text-muted-foreground">
          {new Date(run.finishedAt ?? run.createdAt).toLocaleString()} · {t(`skillEval.hookStatus.${run.hookStatus}`, { defaultValue: run.hookStatus })}
        </p>
        {review ? <>
          {typeof review.summary === 'string' && <p className="whitespace-pre-wrap text-sm">{review.summary}</p>}
          {(['strengths', 'improvements'] as const).map(field => typeof review[field] === 'string' && review[field] && (
            <div key={field} className="space-y-1">
              <h5 className="text-sm font-medium">{t(`skillEval.${field}`)}</h5>
              <p className="whitespace-pre-wrap text-sm">{review[field]}</p>
            </div>
          ))}
        </> : canManage && run.summary ? <p className="text-sm">{run.summary}</p> : null}
        {canManage && run.multicaIssueId && <p className="text-xs">{t('skillEval.multicaIssue')} · {run.multicaIssueId}</p>}
        {canManage && !review && Object.keys(run.report ?? {}).some(key => key !== 'staticReview') && (
          <details><summary className="cursor-pointer text-sm">{t('skillEval.runReport')}</summary><EvalRunReport report={run.report} /></details>
        )}
      </Card>
    }) : <p className="text-sm text-muted-foreground">{t('skillEval.noAutomaticRuns')}</p>}
    {staticRun && <details>
      <summary className="cursor-pointer text-sm font-medium">{t('skillEval.ruleChecks')}</summary>
      <div className="mt-3"><StaticReview value={staticRun.report.staticReview} evaluatedAt={staticRun.createdAt} /></div>
    </details>}
    {canManage && <details className="space-y-4">
    <summary className="cursor-pointer text-sm font-medium">{t('skillEval.definition')} · {t('skillEval.history')}</summary>
    <p className="text-sm text-muted-foreground">{t('skillEval.notice')}</p>
    <Card className="p-4 space-y-3">
      <h3 className="font-semibold">{t('skillEval.definition')}</h3>
      <p className="text-sm text-muted-foreground">{t('skillEval.definitionHint')}</p>
      {suite ? <div className="space-y-2">
        <p className="break-all text-xs">{t('skillEval.current')}: {suite.id}</p>
        <p className="text-xs">Skill ID: {skillId} · Version ID: {versionId}</p>
        <code className="block break-all text-xs">skicli eval pull --skill-id {skillId} --version-id {versionId} --out suite.json</code>
        <code className="block break-all text-xs">skicli eval upload --skill-id {skillId} --version-id {versionId} --report report.json</code>
        <p className="text-sm">{suite.definition.cases.length} {t('skillEval.cases')}</p>
        <Button variant="outline" size="sm" onClick={() => { setCopyError(false); void copyToClipboard(JSON.stringify(suite, null, 2)).catch(() => setCopyError(true)) }}>{t('skillEval.export')}</Button>
      </div> : <p>{t('skillEval.empty')}</p>}
      <Textarea aria-label={t('skillEval.definition')} value={definition} onChange={e => setDefinition(e.target.value)} rows={8} maxLength={850000} className="font-mono text-xs" />
      <Button disabled={mutation.isPending} onClick={() => { if (!suite || window.confirm(t('skillEval.confirm'))) submit('/definition', definition) }}>{t('skillEval.save')}</Button>
    </Card>
    {suite && <Card className="p-4 space-y-3">
      <h3 className="font-semibold">{t('skillEval.import')}</h3>
      <p className="text-sm text-muted-foreground">{t('skillEval.importHint')}</p>
      <Textarea aria-label={t('skillEval.import')} value={report} onChange={e => setReport(e.target.value)} rows={7} maxLength={50000} className="font-mono text-xs" />
      <Button disabled={!report.trim() || mutation.isPending} onClick={() => submit('/reports', report)}>{t('skillEval.submit')}</Button>
    </Card>}
    {(invalid || mutation.isError || copyError) && <p role="alert" className="text-sm text-destructive">{t(invalid ? 'skillEval.invalid' : 'skillEval.error')}</p>}
    <h3 className="font-semibold">{t('skillEval.history')}</h3>
    {!!query.data?.reports.length && <Card className="overflow-x-auto p-4">
      <table className="w-full text-left text-sm">
        <thead><tr><th>Agent / Model / Engine</th><th>{t('skillEval.baseline')}</th><th>{t('skillEval.withSkill')}</th><th>{t('skillEval.lift')}</th><th>N × 2</th><th>Date</th></tr></thead>
        <tbody>{query.data.reports.map(item => {
          const score = summarizeEval(item.cases)
          return <tr key={item.id} className="border-t">
            <td className="py-2 break-all">{item.agent} / {item.model} / {item.engine}</td>
            <td>{score.baseline.toFixed(1)}%</td><td>{score.skill.toFixed(1)}%</td>
            <td>{score.lift.toFixed(1)} pp</td><td>{score.total}</td><td>{item.createdAt}</td>
          </tr>
        })}</tbody>
      </table>
    </Card>}
    {query.data?.reports.map(item => {
      const scores = summarizeEval(item.cases)
      return <Card key={item.id} className="p-4 space-y-2">
        <p className="break-all font-medium">{item.agent} / {item.model} · {item.engine}</p>
        <p className="text-xs text-muted-foreground">{item.createdAt} · {t('skillEval.reportLabel')} · {item.cases.length} {t('skillEval.cases')} / {scores.total} × 2</p>
        <div className="grid grid-cols-3 gap-2 text-sm">
          <div>{t('skillEval.baseline')}<p className="text-lg font-semibold">{scores.baseline.toFixed(1)}%</p></div>
          <div>{t('skillEval.withSkill')}<p className="text-lg font-semibold">{scores.skill.toFixed(1)}%</p></div>
          <div>{t('skillEval.lift')}<p className="text-lg font-semibold">{scores.lift >= 0 ? '+' : ''}{scores.lift.toFixed(1)} pp</p></div>
        </div>
        <ul className="text-xs text-muted-foreground">{item.cases.map(c => <li key={c.caseId}>{c.caseId}: {c.baselinePassed}/{c.repeats} → {c.skillPassed}/{c.repeats}</li>)}</ul>
      </Card>
    })}
    </details>}
  </div>
}
