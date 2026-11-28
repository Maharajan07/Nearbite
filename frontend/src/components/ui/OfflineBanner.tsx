import { WifiOff } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { useOnlineStatus } from '@/hooks/useOnlineStatus';

export function OfflineBanner({ forceVisible = false }: { forceVisible?: boolean }) {
  const online = useOnlineStatus();
  const { t } = useTranslation();

  if (online && !forceVisible) {
    return null;
  }

  return (
    <div
      role="status"
      aria-live="polite"
      className="sticky top-0 z-offline flex items-center justify-center gap-2 bg-warning px-4 py-2 text-xs font-semibold text-white shadow-card"
    >
      <WifiOff className="h-4 w-4 shrink-0" aria-hidden="true" />
      <span>{t('common.offlineBanner')}</span>
    </div>
  );
}
