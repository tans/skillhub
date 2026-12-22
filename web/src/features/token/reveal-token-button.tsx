import { useEffect, useRef, useState } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { ensureCsrfHeaders, fetchJson } from '@/api/client'
import { Button } from '@/shared/ui/button'
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '@/shared/ui/dialog'

export function RevealTokenButton({ id }: { id: number }) {
  const { i18n } = useTranslation()
  const zh = (i18n.resolvedLanguage || i18n.language || '').startsWith('zh')
  const tr = (cn: string, en: string) => zh ? cn : en
  const [open, setOpen] = useState(false)
  const [secret, setSecret] = useState('')
  const [state, setState] = useState<'loading' | 'ready' | 'error' | 'copied' | 'selected'>('loading')
  const request = useRef(0)
  const field = useRef<HTMLTextAreaElement>(null)
  const title = tr('显示 / 复制 Token', 'Show / copy Token')

  const show = async () => {
    const current = ++request.current
    setOpen(true)
    setSecret('')
    setState('loading')
    try {
      const result = await fetchJson<{ token: string }>('/api/v1/tokens/' + id + '/reveal', {
        method: 'POST',
        headers: await ensureCsrfHeaders(),
        cache: 'no-store',
      })
      if (current !== request.current) return
      setSecret(result.token)
      setState('ready')
    } catch {
      if (current === request.current) setState('error')
    }
  }

  const copy = async () => {
    const current = request.current
    const input = field.current
    if (!input) return
    try {
      await navigator.clipboard.writeText(input.value)
      if (current === request.current) setState('copied')
    } catch {
      if (current !== request.current) return
      input.focus()
      input.select()
      setState('selected')
    }
  }

  return <>
    <Button type="button" size="sm" variant="link" className="h-auto px-0 py-1" onClick={show}>{title}</Button>
    <Dialog open={open} onOpenChange={(next) => {
      if (next) return
      request.current += 1
      setOpen(false)
      setSecret('')
      setState('loading')
    }}>
      <DialogContent>
        <DialogHeader>
          <DialogTitle>{title}</DialogTitle>
          <DialogDescription>{tr('这是完整的 API 凭证，请勿分享。', 'This is the full API credential. Do not share it.')}</DialogDescription>
        </DialogHeader>
        {state === 'loading' && <p role="status">{tr('读取中…', 'Loading…')}</p>}
        {state === 'error' && <p role="alert">{tr('无法读取此 Token。请重新登录后重试，或检查它是否已过期。', 'Token unavailable. Sign in again, or check whether it expired.')}</p>}
        {secret && <textarea ref={field} value={secret} rows={2} readOnly spellCheck={false}
          aria-label="Token" onFocus={(event) => event.currentTarget.select()}
          className="w-full resize-none break-all rounded-md border bg-background p-3 font-mono text-sm" />}
        {state === 'copied' && <p role="status">{tr('已复制', 'Copied')}</p>}
        {state === 'selected' && <p role="status">{tr('已选中，请按 Ctrl+C 或 ⌘C 复制。', 'Selected. Press Ctrl+C or ⌘C to copy.')}</p>}
        <DialogFooter>
          <Button onClick={copy} disabled={!secret}>{tr('复制 Token', 'Copy Token')}</Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  </>
}

/** Existing users who have no copyable token get the same default as a newly activated user. */
export function useEnsureDefaultToken() {
  const queryClient = useQueryClient()
  useEffect(() => {
    let active = true
    ensureCsrfHeaders()
      .then((headers) => fetchJson<{ created: boolean }>('/api/v1/tokens/default', { method: 'POST', headers }))
      .then((result) => {
        if (active && result.created) void queryClient.invalidateQueries({ queryKey: ['tokens'] })
      })
      .catch(() => { /* Listing and manual token management remain available. */ })
    return () => { active = false }
  }, [queryClient])
}
