import { describe, expect, it } from 'vitest';
import { formatPaise } from './format';

describe('formatPaise', () => {
  it('formats whole rupee amounts cleanly', () => {
    expect(formatPaise(0)).toBe('₹0');
    expect(formatPaise(14900)).toBe('₹149');
    expect(formatPaise(125000)).toBe('₹1,250');
  });

  it('formats fractional paise amounts with two decimals', () => {
    expect(formatPaise(14950)).toBe('₹149.50');
    expect(formatPaise(205)).toBe('₹2.05');
  });

  it('handles negative values', () => {
    expect(formatPaise(-5000)).toBe('-₹50');
  });
});
