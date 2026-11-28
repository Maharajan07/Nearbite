import { ShoppingBag } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { EmptyState } from '@/components/ui';

export default function OrdersPage() {
  const { t } = useTranslation();

  return (
    <EmptyState
      icon={<ShoppingBag className="h-7 w-7" />}
      title={t('customer.ordersTitle')}
      description={t('customer.ordersDesc')}
    />
  );
}
