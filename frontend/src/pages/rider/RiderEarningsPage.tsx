import { useQuery } from '@tanstack/react-query';
import { Wallet } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { Card, PriceTag, Skeleton } from '@/components/ui';
import { fetchRiderProfile } from '@/lib/api';

export default function RiderEarningsPage() {
  const { t } = useTranslation();

  const profileQuery = useQuery({
    queryKey: ['rider', 'me'],
    queryFn: fetchRiderProfile,
  });

  if (profileQuery.isLoading || !profileQuery.data) {
    return <Skeleton className="h-32 w-full rounded-card" />;
  }

  const profile = profileQuery.data;

  return (
    <div className="space-y-4">
      <div className="flex items-center gap-2">
        <Wallet className="h-5 w-5 text-primary" aria-hidden="true" />
        <h1 className="text-2xl font-bold text-text">{t('roles.riderNavEarnings')}</h1>
      </div>
      <div className="grid gap-3 sm:grid-cols-2">
        <Card className="space-y-1">
          <p className="text-xs font-semibold text-text-muted">{t('riderFlow.todayEarnings')}</p>
          <PriceTag paise={profile.todayEarningsPaise} size="lg" />
        </Card>
        <Card className="space-y-1">
          <p className="text-xs font-semibold text-text-muted">{t('riderFlow.completedCount')}</p>
          <p className="text-2xl font-bold text-text tabular-nums">{profile.completedTodayCount}</p>
        </Card>
      </div>
    </div>
  );
}
