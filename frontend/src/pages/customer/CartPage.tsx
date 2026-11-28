import { ShoppingCart } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { EmptyState } from '@/components/ui';

export default function CartPage() {
  const { t } = useTranslation();

  return (
    <EmptyState
      icon={<ShoppingCart className="h-7 w-7" />}
      title={t('customer.cartTitle')}
      description={t('customer.cartDesc')}
    />
  );
}
