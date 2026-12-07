import { useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { fetchJson, getCsrfHeaders } from '@/api/client'
import { Button } from '@/shared/ui/button'
import { Card } from '@/shared/ui/card'
import { Textarea } from '@/shared/ui/textarea'
import { copyToClipboard } from '@/shared/lib/clipboard'

interface EvalCase { id: string; prompt: string; acceptance: string[]; forbidden: string[] }
interface Suite { id: string; definition: { cases: EvalCase[] }; createdAt: string }
interface CaseResult { caseId: string; repeats: number; baselinePassed: number; skillPassed: number }
interface Report { id: string; suiteId: string; agent: string; model: string; engine: string; cases: CaseResult[]; createdAt: string }
interface Overview { suite: Suite | null; reports: Report[] }

const sample = JSON.stringify({ cases: [{ id: 'sample', prompt: 'Summarize the supplied fixture.', acceptance: ['Preserves the facts'], forbidden: ['Invents dates'] }] }, null, 2)

export function summarizeEval(cases: CaseResult[]) {
  const total = cases.reduce((sum, item) => sum + item.repeats, 0)
  const baseline = total ? 100 * cases.reduce((sum, item) => sum + item.baselinePassed, 0) / total : 0
  const skill = total ? 100 * cases.reduce((sum, item) => sum + item.skillPassed, 0) / total : 0
  return { total, baseline, skill, lift: skill - baseline }
}

export function SkillEvalPanel({ skillId, versionId, actorId }: { skillId: string; versionId: string; actorId: string }) {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const queryKey = ['skill-eval', actorId, skillId, versionId]
  const endpoint = '/api/v1/skill-evals/' + encodeURIComponent(skillId) + '/' + encodeURIComponent(versionId)
  const [definition, setDefinition] = useState(sample)
  const [report, setReport] = useState('')
  const [invalid, setInvalid] = useState(false)
  const [copyError, setCopyError] = useState(false)
  const query = useQuery({ queryKey, queryFn: () => fetchJson<Overview>(endpoint), retry: false, gcTime: 0, refetchOnWindowFocus: true })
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
  return <div className="space-y-4">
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
  </div>
}
