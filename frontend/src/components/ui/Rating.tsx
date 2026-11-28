import { Star } from 'lucide-react';
import { cn } from '@/lib/cn';

interface RatingProps {
  value: number;
  count?: number;
  interactive?: boolean;
  onChange?: (rating: number) => void;
  className?: string;
}

export function Rating({
  value,
  count,
  interactive = false,
  onChange,
  className,
}: RatingProps) {
  if (!interactive) {
    return (
      <span
        className={cn(
          'inline-flex items-center gap-1 rounded-full bg-success-soft px-2.5 py-0.5 text-xs font-semibold text-success tabular-nums',
          className,
        )}
      >
        <Star className="h-3.5 w-3.5 fill-current" aria-hidden="true" />
        <span>{value.toFixed(1)}</span>
        {typeof count === 'number' && (
          <span className="text-text-muted font-normal">({count})</span>
        )}
      </span>
    );
  }

  return (
    <div className={cn('inline-flex items-center gap-1', className)} role="radiogroup">
      {[1, 2, 3, 4, 5].map((star) => {
        const filled = star <= value;
        return (
          <button
            key={star}
            type="button"
            role="radio"
            aria-checked={star === value}
            aria-label={`${star} star`}
            onClick={() => onChange?.(star)}
            className="flex h-11 w-11 items-center justify-center rounded-full transition-transform duration-fast active:scale-90 hover:bg-surface-muted"
          >
            <Star
              className={cn(
                'h-6 w-6',
                filled ? 'fill-warning text-warning' : 'text-border',
              )}
            />
          </button>
        );
      })}
    </div>
  );
}
