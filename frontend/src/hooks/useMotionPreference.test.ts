import { afterEach, describe, expect, it, vi } from 'vitest';
import { evaluateMotionPreference } from './useMotionPreference';

describe('evaluateMotionPreference', () => {
  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('returns none when prefers-reduced-motion matches', () => {
    vi.spyOn(window, 'matchMedia').mockReturnValue({
      matches: true,
      media: '(prefers-reduced-motion: reduce)',
      onchange: null,
      addEventListener: vi.fn(),
      removeEventListener: vi.fn(),
      addListener: vi.fn(),
      removeListener: vi.fn(),
      dispatchEvent: vi.fn(),
    });

    const result = evaluateMotionPreference();
    expect(result.level).toBe('none');
    expect(result.shouldAnimate).toBe(false);
  });

  it('returns reduced when Save-Data is enabled', () => {
    vi.spyOn(window, 'matchMedia').mockReturnValue({
      matches: false,
      media: '(prefers-reduced-motion: reduce)',
      onchange: null,
      addEventListener: vi.fn(),
      removeEventListener: vi.fn(),
      addListener: vi.fn(),
      removeListener: vi.fn(),
      dispatchEvent: vi.fn(),
    });
    Object.defineProperty(navigator, 'connection', {
      configurable: true,
      value: { saveData: true },
    });

    const result = evaluateMotionPreference();
    expect(result.level).toBe('reduced');
    expect(result.saveData).toBe(true);
  });
});
