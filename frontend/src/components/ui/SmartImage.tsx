import { Utensils } from 'lucide-react';
import { useState } from 'react';
import { cn } from '@/lib/cn';

interface SmartImageProps {
  src?: string | null;
  blurDataUrl?: string | null;
  alt: string;
  width: number;
  height: number;
  className?: string;
  imgClassName?: string;
}

export function SmartImage({
  src,
  blurDataUrl,
  alt,
  width,
  height,
  className,
  imgClassName,
}: SmartImageProps) {
  const [loaded, setLoaded] = useState(false);
  const [errored, setErrored] = useState(false);

  const showFallback = !src || errored;

  return (
    <div
      className={cn(
        'relative overflow-hidden bg-gradient-to-br from-primary/15 via-primary-soft to-surface-muted',
        className,
      )}
    >
      {blurDataUrl && !loaded && !showFallback && (
        <img
          src={blurDataUrl}
          alt=""
          aria-hidden="true"
          width={width}
          height={height}
          className="absolute inset-0 h-full w-full scale-110 object-cover blur-md"
        />
      )}

      {showFallback ? (
        <div className="flex h-full w-full items-center justify-center text-primary/60">
          <Utensils className="h-8 w-8" aria-hidden="true" />
        </div>
      ) : (
        <img
          src={src}
          alt={alt}
          width={width}
          height={height}
          loading="lazy"
          decoding="async"
          onLoad={() => setLoaded(true)}
          onError={() => setErrored(true)}
          className={cn(
            'h-full w-full object-cover transition-opacity duration-normal',
            loaded ? 'opacity-100' : 'opacity-0',
            imgClassName,
          )}
        />
      )}
    </div>
  );
}
