/** The new token is only available in this dialog. Never persist it just to support copying. */
export async function copyNewToken(
  field: HTMLTextAreaElement,
  writeClipboard = (value: string) => navigator.clipboard.writeText(value),
  copySelection = () => document.execCommand('copy'),
): Promise<void> {
  try {
    await writeClipboard(field.value)
    return
  } catch {
    // Keep the fallback inside the active dialog's focus trap. If copy is
    // blocked too, leave the full value selected for manual Ctrl/Cmd+C.
    field.focus()
    field.select()
    if (!copySelection()) throw new Error('Copy blocked; token text selected')
  }
}
