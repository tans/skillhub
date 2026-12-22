import { describe, expect, it, vi } from 'vitest'
import { copyNewToken } from './copy-new-token'

function setup() {
  const field = { value: 'fixture-token', focus: vi.fn(), select: vi.fn() }
  return { field, textarea: field as unknown as HTMLTextAreaElement }
}

describe('copy new token', () => {
  it('copies the complete token through the browser clipboard', async () => {
    const { field, textarea } = setup()
    const write = vi.fn().mockResolvedValue(undefined)
    const fallback = vi.fn()
    await copyNewToken(textarea, write, fallback)
    expect(write).toHaveBeenCalledWith(field.value)
    expect(fallback).not.toHaveBeenCalled()
  })

  it('copies the selection in the dialog if browser clipboard access is rejected', async () => {
    const { field, textarea } = setup()
    const write = vi.fn().mockRejectedValue(new Error('blocked'))
    const fallback = vi.fn(() => true)
    await copyNewToken(textarea, write, fallback)
    expect(field.focus).toHaveBeenCalledOnce()
    expect(field.select).toHaveBeenCalledOnce()
    expect(fallback).toHaveBeenCalledOnce()
  })

  it('leaves a manual selection and does not claim success if copying is fully blocked', async () => {
    const { field, textarea } = setup()
    await expect(copyNewToken(textarea, vi.fn().mockRejectedValue(new Error('blocked')), () => false))
      .rejects.toThrow('Copy blocked')
    expect(field.select).toHaveBeenCalledOnce()
  })
})
