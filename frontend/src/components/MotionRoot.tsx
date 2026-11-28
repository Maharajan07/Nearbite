import { lazy, Suspense, type ReactNode } from 'react';
import { useMotionPreference } from '@/hooks/useMotionPreference';

const LazyMotionWrapper = lazy(() =>
  import('framer-motion').then((mod) => ({
    default: function MotionProvider({ children }: { children: ReactNode }) {
      return (
        <mod.LazyMotion features={mod.domAnimation} strict>
          {children}
        </mod.LazyMotion>
      );
    },
  })),
);

export function MotionRoot({ children }: { children: ReactNode }) {
  const { shouldAnimate } = useMotionPreference();

  if (!shouldAnimate) {
    return <>{children}</>;
  }

  return (
    <Suspense fallback={<>{children}</>}>
      <LazyMotionWrapper>{children}</LazyMotionWrapper>
    </Suspense>
  );
}
