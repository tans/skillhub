import { useState } from 'react'
import { useQuery, useMutation } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { ensureCsrfHeaders, fetchJson, WEB_API_PREFIX } from '@/api/client'
import { Button } from '@/shared/ui/button'
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '@/shared/ui/dialog'

type Workspace = { id: string; name: string }
type ImportResult = { workspaceName: string; version: string }

export function MulticaImportButton({ namespace, slug, version, skillId }: {
  namespace: string
  slug: string
  version: string
  skillId: string | number
}) {
  const { i18n } = useTranslation()
  const zh = (i18n.resolvedLanguage || i18n.language || '').startsWith('zh')
  const copy = (chinese: string, english: string) => zh ? chinese : english
  const [open, setOpen] = useState(false)
  const [workspaceId, setWorkspaceId] = useState('')
  const { data: workspaces } = useQuery({
    queryKey: ['multica-import-workspaces'],
    queryFn: () => fetchJson<Workspace[]>(WEB_API_PREFIX + '/multica-import/workspaces'),
    staleTime: 60_000,
    retry: false,
  })
  const transfer = useMutation({
    retry: false,
    mutationFn: async (id: string) => {
      const path = [namespace.replace(/^@/, ''), slug].map(encodeURIComponent).join('/')
      const route = WEB_API_PREFIX + '/skills/' + path + '/versions/' + encodeURIComponent(version) + '/multica-import'
      return fetchJson<ImportResult>(route + '?' + new URLSearchParams({ skillId: String(skillId) }), {
        method: 'POST',
        timeoutMs: 60_000,
        headers: await ensureCsrfHeaders({ 'Content-Type': 'application/json' }),
        body: JSON.stringify({ workspaceId: id }),
      })
    },
  })
  if (!workspaces?.length && !open) return null
  const title = copy('导入到 Multica', 'Import to Multica')
  const actionLabel = copy('开始导入', 'Import')
  const selectLabel = copy('目标工作区', 'Destination workspace')
  return (
    <>
      <Button className="w-full" size="lg" variant="outline" onClick={() => {
        setWorkspaceId('')
        transfer.reset()
        setOpen(true)
      }}>{title}</Button>
      <Dialog open={open} onOpenChange={(next) => { if (!transfer.isPending) setOpen(next) }}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle>{title}</DialogTitle>
            <DialogDescription>{copy(
              '复制版本 ' + version + ' 到选定工作区。同名技能不会覆盖。',
              'Copy version ' + version + ' to the selected workspace. Existing skills will not be overwritten.',
            )}</DialogDescription>
          </DialogHeader>
          <label className="grid gap-2 text-sm">
            {selectLabel}
            <select className="rounded-md border bg-background px-3 py-2" value={workspaceId}
              disabled={transfer.isPending || transfer.isSuccess}
              onChange={(event) => { setWorkspaceId(event.target.value); transfer.reset() }}>
              <option value="">{copy('请选择', 'Choose a workspace')}</option>
              {workspaces?.map((workspace) => <option key={workspace.id} value={workspace.id}>{workspace.name}</option>)}
            </select>
          </label>
          {transfer.data && <p role="status" className="break-words text-sm">{copy(
            '已导入 ' + transfer.data.workspaceName + '，版本 ' + transfer.data.version + '。',
            'Imported version ' + transfer.data.version + ' into ' + transfer.data.workspaceName + '.',
          )}</p>}
          {transfer.isError && <p role="alert" className="text-sm text-destructive">{copy(
            '未确认导入成功。请先检查 Multica 是否已有同名技能，再核对 CLI 配置和工作区权限。',
            'Import was not confirmed. Check for an existing skill in Multica, then check CLI configuration and workspace access.',
          )}</p>}
          <DialogFooter>
            <Button variant="outline" disabled={transfer.isPending} onClick={() => setOpen(false)}>
              {copy('关闭', 'Close')}
            </Button>
            {!transfer.isSuccess && <Button disabled={!workspaceId || transfer.isPending}
              onClick={() => transfer.mutate(workspaceId)}>
              {transfer.isPending ? copy('导入中…', 'Importing…') : actionLabel}
            </Button>}
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </>
  )
}
