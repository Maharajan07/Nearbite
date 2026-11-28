import { UtensilsCrossed } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { EmptyState } from '@/components/ui';

export default function HotelMenuPage() {
  const { t } = useTranslation();

  return (
    <EmptyState
      icon={<UtensilsCrossed className="h-7 w-7" />}
      title={t('roles.hotelMenuPlaceholderTitle')}
      description={t('roles.hotelMenuPlaceholderDesc')}
    />
  );
}
