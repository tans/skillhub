import { describe, expect, it } from 'vitest'
import { summarizeEval } from './skill-eval-panel'

describe('evaluation paired summaries', () => {
  it('weights each execution rather than averaging percentages', () => {
    const result = summarizeEval([
      { caseId: 'a', repeats: 1, baselinePassed: 1, skillPassed: 1 },
      { caseId: 'b', repeats: 3, baselinePassed: 0, skillPassed: 2 },
    ])
    expect(result).toEqual({ total: 4, baseline: 25, skill: 75, lift: 50 })
  })
})
