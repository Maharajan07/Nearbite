import type { HTMLAttributes, ReactNode } from 'react';
import { cn } from '@/lib/cn';

interface CardProps extends HTMLAttributes<HTMLDivElement> {
  interactive?: boolean;
  padded?: boolean;
  children: ReactNode;
}

export function Card({
  interactive = false,
  padded = true,
  className,
  children,
  ...props
}: CardProps) {
  return (
    <div
      className={cn(
        'rounded-card border border-border bg-surface shadow-card',
        padded && 'p-4',
        interactive &&
          'transition-transform duration-fast ease-spring hover:-translate-y-0.5 active:scale-[0.99] cursor-pointer',
        className,
      )}
      {...props}
    >
      {children}
    </div>
  );
}
