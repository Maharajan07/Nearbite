import { ClipboardList } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { EmptyState } from '@/components/ui';

export default function AdminOrdersPage() {
  const { t } = useTranslation();

  return (
    <EmptyState
      icon={<ClipboardList className="h-7 w-7" />}
      title={t('admin.ordersPlaceholderTitle')}
      description={t('admin.ordersPlaceholderDesc')}
    />
  );
}
