import { cn } from '@/lib/cn';

interface SkeletonProps {
  className?: string;
}

export function Skeleton({ className }: SkeletonProps) {
  return <div aria-hidden="true" className={cn('nb-skeleton rounded-control', className)} />;
}

export function HotelCardSkeleton() {
  return (
    <div className="rounded-card border border-border bg-surface p-3 shadow-card">
      <Skeleton className="h-36 w-full rounded-control" />
      <div className="mt-3 space-y-2">
        <div className="flex items-center justify-between gap-2">
          <Skeleton className="h-5 w-2/3" />
          <Skeleton className="h-5 w-12 rounded-full" />
        </div>
        <Skeleton className="h-4 w-1/2" />
      </div>
    </div>
  );
}
