import type { ReactNode } from 'react';
import { cn } from '@/lib/cn';
import { Button } from './Button';

interface EmptyStateProps {
  icon?: ReactNode;
  title: string;
  description: string;
  actionLabel?: string;
  onAction?: () => void;
  className?: string;
}

export function EmptyState({
  icon,
  title,
  description,
  actionLabel,
  onAction,
  className,
}: EmptyStateProps) {
  return (
    <div
      className={cn(
        'flex flex-col items-center justify-center rounded-card border border-dashed border-border bg-surface p-8 text-center',
        className,
      )}
    >
      <div className="mb-3 flex h-14 w-14 items-center justify-center rounded-2xl bg-primary-soft text-primary">
        {icon ?? (
          <svg viewBox="0 0 32 32" className="h-7 w-7" fill="none" aria-hidden="true">
            <path
              d="M6 16C6 21.5 10.5 26 16 26C21.5 26 26 21.5 26 16H6Z"
              fill="currentColor"
            />
            <path
              d="M11 11.5C11 9.8 12.5 9.2 12.5 7.5M16 11.5C16 9.8 17.5 9.2 17.5 7.5M21 11.5C21 9.8 22.5 9.2 22.5 7.5"
              stroke="currentColor"
              strokeWidth="2"
              strokeLinecap="round"
            />
          </svg>
        )}
      </div>
      <h3 className="text-base font-bold text-text">{title}</h3>
      <p className="mt-1 max-w-xs text-sm text-text-muted">{description}</p>
      {actionLabel && onAction && (
        <Button className="mt-4" size="sm" onClick={onAction}>
          {actionLabel}
        </Button>
      )}
    </div>
  );
}
