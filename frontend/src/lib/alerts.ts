import { useCallback, useEffect, useRef, useState } from 'react';

interface WakeLockSentinelLike {
  released: boolean;
  release: () => Promise<void>;
}

/**
 * Manages looping Web Audio chimes + vibration for incoming hotel orders,
 * plus Screen Wake Lock while the hotel live order board is visible.
 */
export function useHotelOrderAlerts(hasPendingOrders: boolean) {
  const audioCtxRef = useRef<AudioContext | null>(null);
  const [alertsEnabled, setAlertsEnabled] = useState(false);
  const [soundBlocked, setSoundBlocked] = useState(true);
  const [wakeLockActive, setWakeLockActive] = useState(false);

  const playChime = useCallback(() => {
    const ctx = audioCtxRef.current;
    if (ctx && ctx.state === 'running') {
      const now = ctx.currentTime;
      [660, 880].forEach((freq, idx) => {
        const osc = ctx.createOscillator();
        const gain = ctx.createGain();
        osc.type = 'triangle';
        osc.frequency.setValueAtTime(freq, now + idx * 0.16);
        gain.gain.setValueAtTime(0.001, now + idx * 0.16);
        gain.gain.exponentialRampToValueAtTime(0.18, now + idx * 0.16 + 0.03);
        gain.gain.exponentialRampToValueAtTime(0.001, now + idx * 0.16 + 0.18);
        osc.connect(gain);
        gain.connect(ctx.destination);
        osc.start(now + idx * 0.16);
        osc.stop(now + idx * 0.16 + 0.2);
      });
    }
    if (typeof navigator !== 'undefined' && typeof navigator.vibrate === 'function') {
      try {
        navigator.vibrate([220, 100, 220]);
      } catch {
        // Ignore if unsupported
      }
    }
  }, []);

  const enableAlerts = useCallback(async () => {
    try {
      const Ctor =
        window.AudioContext ||
        (window as unknown as { webkitAudioContext?: typeof AudioContext }).webkitAudioContext;
      if (Ctor) {
        if (!audioCtxRef.current) {
          audioCtxRef.current = new Ctor();
        }
        if (audioCtxRef.current.state === 'suspended') {
          await audioCtxRef.current.resume();
        }
        const ok = audioCtxRef.current.state === 'running';
        setSoundBlocked(!ok);
        setAlertsEnabled(ok);
        if (ok) {
          playChime();
        }
      } else {
        setAlertsEnabled(true);
        setSoundBlocked(false);
      }
    } catch {
      setSoundBlocked(true);
      setAlertsEnabled(false);
    }
  }, [playChime]);

  useEffect(() => {
    if (!alertsEnabled || soundBlocked || !hasPendingOrders) {
      return;
    }
    playChime();
    const timer = window.setInterval(playChime, 2600);
    return () => window.clearInterval(timer);
  }, [alertsEnabled, soundBlocked, hasPendingOrders, playChime]);

  useEffect(() => {
    let sentinel: WakeLockSentinelLike | null = null;
    let active = true;

    const acquire = async () => {
      try {
        const nav = navigator as Navigator & {
          wakeLock?: { request: (type: 'screen') => Promise<WakeLockSentinelLike> };
        };
        if (nav.wakeLock && document.visibilityState === 'visible') {
          sentinel = await nav.wakeLock.request('screen');
          if (active) setWakeLockActive(true);
        }
      } catch {
        if (active) setWakeLockActive(false);
      }
    };

    void acquire();
    const onVisibility = () => {
      if (document.visibilityState === 'visible') {
        void acquire();
      }
    };
    document.addEventListener('visibilitychange', onVisibility);

    return () => {
      active = false;
      document.removeEventListener('visibilitychange', onVisibility);
      if (sentinel && !sentinel.released) {
        void sentinel.release().catch(() => {});
      }
    };
  }, []);

  return {
    alertsEnabled,
    soundBlocked,
    wakeLockActive,
    enableAlerts,
  };
}
