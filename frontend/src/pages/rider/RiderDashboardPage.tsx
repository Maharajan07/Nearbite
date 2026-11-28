import { Bike, CheckCircle2 } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { Card, EmptyState } from '@/components/ui';
import { useAuthStore } from '@/stores/authStore';

export default function RiderDashboardPage() {
  const { t } = useTranslation();
  const user = useAuthStore((s) => s.user);

  return (
    <div className="space-y-4">
      {user && (
        <Card className="flex items-center justify-between gap-3">
          <div>
            <p className="text-sm font-bold text-text">{user.name}</p>
            <p className="text-xs text-text-muted">{user.phone}</p>
          </div>
          <span className="inline-flex items-center gap-1 rounded-full bg-success-soft px-3 py-1 text-xs font-bold text-success">
            <CheckCircle2 className="h-3.5 w-3.5" />
            {user.deliveryPartnerStatus ?? 'APPROVED'}
          </span>
        </Card>
      )}
      <EmptyState
        icon={<Bike className="h-7 w-7" />}
        title={t('roles.riderTitle')}
        description={t('roles.riderDesc')}
      />
    </div>
  );
}
