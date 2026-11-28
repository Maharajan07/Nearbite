import { Minus, Plus } from 'lucide-react';
import { cn } from '@/lib/cn';
import { triggerLightHaptic } from '@/lib/haptics';

interface StepperProps {
  value: number;
  onChange: (next: number) => void;
  addLabel?: string;
  min?: number;
  max?: number;
  className?: string;
}

export function Stepper({
  value,
  onChange,
  addLabel = 'Add',
  min = 0,
  max = 99,
  className,
}: StepperProps) {
  const handleStep = (delta: number) => {
    const next = Math.max(min, Math.min(max, value + delta));
    if (next !== value) {
      triggerLightHaptic();
      onChange(next);
    }
  };

  if (value <= 0) {
    return (
      <button
        type="button"
        onClick={() => handleStep(1)}
        className={cn(
          'inline-flex min-h-[44px] min-w-[88px] items-center justify-center gap-1 rounded-control',
          'border border-primary/30 bg-surface px-4 text-sm font-bold text-primary shadow-card',
          'transition-transform duration-fast ease-spring hover:bg-primary-soft active:scale-95',
          className,
        )}
      >
        <Plus className="h-4 w-4" aria-hidden="true" />
        <span>{addLabel}</span>
      </button>
    );
  }

  return (
    <div
      className={cn(
        'inline-flex min-h-[44px] items-center rounded-control bg-primary text-primary-foreground shadow-card',
        className,
      )}
    >
      <button
        type="button"
        aria-label="Decrease quantity"
        onClick={() => handleStep(-1)}
        className="flex h-11 w-11 items-center justify-center rounded-l-control transition-transform duration-fast active:scale-90"
      >
        <Minus className="h-4 w-4" />
      </button>
      <span className="min-w-[26px] text-center text-sm font-bold tabular-nums">
        {value}
      </span>
      <button
        type="button"
        aria-label="Increase quantity"
        onClick={() => handleStep(1)}
        disabled={value >= max}
        className="flex h-11 w-11 items-center justify-center rounded-r-control transition-transform duration-fast active:scale-90 disabled:opacity-40"
      >
        <Plus className="h-4 w-4" />
      </button>
    </div>
  );
}
