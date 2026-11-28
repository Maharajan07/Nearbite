import { useEffect, useState } from 'react';

export type MotionLevel = 'full' | 'reduced' | 'none';

export interface MotionPreference {
  level: MotionLevel;
  shouldAnimate: boolean;
  isLowEndDevice: boolean;
  prefersReducedMotion: boolean;
  saveData: boolean;
}

interface NetworkInfoLike {
  saveData?: boolean;
}

interface NavigatorWithHints extends Navigator {
  deviceMemory?: number;
  connection?: NetworkInfoLike;
}

export function evaluateMotionPreference(): MotionPreference {
  if (typeof window === 'undefined' || typeof navigator === 'undefined') {
    return {
      level: 'full',
      shouldAnimate: true,
      isLowEndDevice: false,
      prefersReducedMotion: false,
      saveData: false,
    };
  }

  const prefersReducedMotion =
    typeof window.matchMedia === 'function' &&
    window.matchMedia('(prefers-reduced-motion: reduce)').matches;

  const nav = navigator as NavigatorWithHints;
  const saveData = Boolean(nav.connection?.saveData);
  const lowMemory = typeof nav.deviceMemory === 'number' && nav.deviceMemory <= 2;
  const lowCores =
    typeof nav.hardwareConcurrency === 'number' && nav.hardwareConcurrency <= 4;
  const isLowEndDevice = lowMemory || lowCores;

  let level: MotionLevel = 'full';
  if (prefersReducedMotion) {
    level = 'none';
  } else if (saveData || isLowEndDevice) {
    level = 'reduced';
  }

  return {
    level,
    shouldAnimate: level !== 'none',
    isLowEndDevice,
    prefersReducedMotion,
    saveData,
  };
}

export function useMotionPreference(): MotionPreference {
  const [pref, setPref] = useState<MotionPreference>(() => evaluateMotionPreference());

  useEffect(() => {
    const update = () => {
      const next = evaluateMotionPreference();
      setPref(next);
      document.documentElement.dataset.motion = next.level;
    };

    update();

    if (typeof window.matchMedia !== 'function') {
      return;
    }

    const media = window.matchMedia('(prefers-reduced-motion: reduce)');
    media.addEventListener('change', update);
    return () => media.removeEventListener('change', update);
  }, []);

  return pref;
}
