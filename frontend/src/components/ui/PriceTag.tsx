import { cn } from '@/lib/cn';
import { formatPaise } from '@/lib/format';

interface PriceTagProps {
  paise: number;
  compareAtPaise?: number;
  size?: 'sm' | 'md' | 'lg';
  className?: string;
}

export function PriceTag({
  paise,
  compareAtPaise,
  size = 'md',
  className,
}: PriceTagProps) {
  return (
    <span className={cn('inline-flex items-baseline gap-1.5 tabular-nums', className)}>
      <span
        className={cn(
          'font-bold text-text',
          size === 'sm' && 'text-sm',
          size === 'md' && 'text-base',
          size === 'lg' && 'text-xl',
        )}
      >
        {formatPaise(paise)}
      </span>
      {typeof compareAtPaise === 'number' && compareAtPaise > paise && (
        <span className="text-xs text-text-muted line-through">
          {formatPaise(compareAtPaise)}
        </span>
      )}
    </span>
  );
}
