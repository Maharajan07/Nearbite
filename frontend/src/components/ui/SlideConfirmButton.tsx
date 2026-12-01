import { ChevronRight } from 'lucide-react';
import { useState } from 'react';
import { cn } from '@/lib/cn';

interface SlideConfirmButtonProps {
  label: string;
  onConfirm: () => void;
  disabled?: boolean;
  loading?: boolean;
  tone?: 'primary' | 'success';
}

/**
 * Mobile-friendly slide-to-confirm bar backed by an accessible range input (>= 85% confirms).
 */
export function SlideConfirmButton({
  label,
  onConfirm,
  disabled = false,
  loading = false,
  tone = 'primary',
}: SlideConfirmButtonProps) {
  const [value, setValue] = useState(0);

  const handleRelease = (finalVal: number) => {
    if (disabled || loading) {
      setValue(0);
      return;
    }
    if (finalVal >= 85) {
      setValue(100);
      onConfirm();
      window.setTimeout(() => setValue(0), 400);
    } else {
      setValue(0);
    }
  };

  return (
    <div
      className={cn(
        'relative flex min-h-[52px] items-center overflow-hidden rounded-card border px-2 select-none',
        tone === 'success'
          ? 'border-success/40 bg-success-soft'
          : 'border-primary/40 bg-primary-soft',
        (disabled || loading) && 'opacity-50 pointer-events-none',
      )}
    >
      <div
        aria-hidden="true"
        className={cn(
          'pointer-events-none flex h-10 w-10 items-center justify-center rounded-control text-white shadow-card transition-transform',
          tone === 'success' ? 'bg-success' : 'bg-primary',
        )}
        style={{
          transform: `translateX(${Math.round((value / 100) * 180)}px)`,
        }}
      >
        <ChevronRight className="h-5 w-5" />
      </div>
      <span className="pointer-events-none flex-1 text-center text-sm font-bold text-text">
        {loading ? '...' : label}
      </span>
      <input
        type="range"
        min={0}
        max={100}
        value={value}
        aria-label={label}
        disabled={disabled || loading}
        onChange={(e) => {
          const next = Number(e.target.value);
          setValue(next);
          if (next >= 92) {
            handleRelease(next);
          }
        }}
        onPointerUp={() => handleRelease(value)}
        onMouseUp={() => handleRelease(value)}
        onTouchEnd={() => handleRelease(value)}
        className="absolute inset-0 h-full w-full cursor-pointer opacity-0"
      />
    </div>
  );
}
