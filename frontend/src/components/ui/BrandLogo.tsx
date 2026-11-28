import { useTranslation } from 'react-i18next';
import { brand } from '@/config/brand';
import { cn } from '@/lib/cn';

interface BrandLogoProps {
  showName?: boolean;
  size?: 'sm' | 'md' | 'lg';
  className?: string;
}

export function BrandLogo({ showName = true, size = 'md', className }: BrandLogoProps) {
  const { i18n } = useTranslation();
  const displayName = i18n.language === 'ta' ? brand.tamilName : brand.name;
  const iconSizes = {
    sm: 'h-7 w-7',
    md: 'h-9 w-9',
    lg: 'h-12 w-12',
  };

  return (
    <span className={cn('inline-flex items-center gap-2.5 select-none', className)}>
      <img
        src={brand.logo.svgPath}
        alt={displayName}
        width={48}
        height={48}
        className={cn(iconSizes[size], 'rounded-xl shrink-0')}
      />
      {showName && (
        <span
          className={cn(
            'font-bold tracking-tight text-text',
            size === 'sm' && 'text-base',
            size === 'md' && 'text-lg',
            size === 'lg' && 'text-2xl',
          )}
        >
          {displayName}
        </span>
      )}
    </span>
  );
}

interface BrandLoaderProps {
  label?: string;
  className?: string;
}

export function BrandLoader({ label, className }: BrandLoaderProps) {
  const { t, i18n } = useTranslation();
  const displayName = i18n.language === 'ta' ? brand.tamilName : brand.name;

  return (
    <div
      role="status"
      aria-live="polite"
      className={cn('flex flex-col items-center justify-center gap-3 py-10', className)}
    >
      <div
        className="relative flex h-14 w-14 items-center justify-center rounded-2xl bg-primary-soft"
        style={{ animation: 'nb-pulse-soft 1.4s ease-in-out infinite' }}
      >
        <img
          src={brand.logo.svgPath}
          alt={displayName}
          width={40}
          height={40}
          className="h-10 w-10 rounded-xl"
        />
      </div>
      <p className="text-sm font-medium text-text-muted">{label ?? t('common.loading')}</p>
    </div>
  );
}
