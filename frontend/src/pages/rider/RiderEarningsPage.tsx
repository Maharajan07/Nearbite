import { Wallet } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { EmptyState } from '@/components/ui';

export default function RiderEarningsPage() {
  const { t } = useTranslation();

  return (
    <EmptyState
      icon={<Wallet className="h-7 w-7" />}
      title={t('roles.riderEarningsPlaceholderTitle')}
      description={t('roles.riderEarningsPlaceholderDesc')}
    />
  );
}
