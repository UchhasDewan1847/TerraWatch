import { describe, expect, it } from 'vitest'
import { axisSteps, compareErrors } from './prediction'

const hour = (low: number, high: number, yesterday = low) => ({ time: '', temperature: low, low, high, yesterday })

describe('axisSteps', () => {
  it('covers all values with round numbers', () => {
    expect(axisSteps([hour(13.2, 21), hour(16, 24.5)])).toEqual([10, 15, 20, 25])
    expect(axisSteps([hour(12, 14, 8)])).toEqual([5, 10, 15])
  })
  it('works below zero and with equal values', () => {
    expect(axisSteps([hour(-3, 2)])).toEqual([-5, 0, 5])
    expect(axisSteps([hour(20, 20)])).toEqual([20, 25])
  })
  it('uses larger steps for a large range', () => expect(axisSteps([hour(2, 31)])).toEqual([0, 10, 20, 30, 40]))
})

describe('compareErrors', () => {
  it('says who is better', () => {
    expect(compareErrors(0.9, 1)).toBe('10% better')
    expect(compareErrors(1.1, 1)).toBe('10% worse')
    expect(compareErrors(1, 1.001)).toBe('about the same')
  })
})
