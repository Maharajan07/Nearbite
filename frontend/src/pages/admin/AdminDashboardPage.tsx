import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Bike, CheckCircle2, MapPin, ShieldCheck, Store, XCircle } from 'lucide-react';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  Button,
  Card,
  Chip,
  EmptyState,
  Skeleton,
  Tabs,
  toast,
} from '@/components/ui';
import {
  approveRider,
  approveVendor,
  fetchApprovals,
  suspendRider,
  suspendVendor,
  type ApprovalsOverview,
} from '@/lib/api';
import type { ApprovalStatus } from '@/stores/authStore';

const STATUS_BADGE: Record<ApprovalStatus, string> = {
  PENDING: 'bg-warning-soft text-warning',
  APPROVED: 'bg-success-soft text-success',
  SUSPENDED: 'bg-error-soft text-error',
};

export default function AdminDashboardPage() {
  const { t } = useTranslation();
  const queryClient = useQueryClient();
  const [filter, setFilter] = useState<ApprovalStatus | 'ALL'>('ALL');
  const queryKey = ['admin', 'approvals', filter];

  const approvalsQuery = useQuery({
    queryKey,
    queryFn: () => fetchApprovals(filter === 'ALL' ? undefined : filter),
  });

  const vendorMutation = useMutation({
    mutationFn: ({ id, action }: { id: string; action: 'approve' | 'suspend' }) =>
      action === 'approve' ? approveVendor(id) : suspendVendor(id),
    onMutate: async ({ id, action }) => {
      await queryClient.cancelQueries({ queryKey });
      const prev = queryClient.getQueryData<ApprovalsOverview>(queryKey);
      if (prev) {
        const nextStatus: ApprovalStatus = action === 'approve' ? 'APPROVED' : 'SUSPENDED';
        queryClient.setQueryData<ApprovalsOverview>(queryKey, {
          ...prev,
          vendors: prev.vendors.map((v) => (v.id === id ? { ...v, status: nextStatus } : v)),
        });
      }
      return { prev };
    },
    onError: (_err, _vars, ctx) => {
      if (ctx?.prev) queryClient.setQueryData(queryKey, ctx.prev);
      toast({ title: t('common.retry'), tone: 'error' });
    },
    onSuccess: (_data, vars) => {
      toast({
        title: vars.action === 'approve' ? t('admin.approvedToast') : t('admin.suspendedToast'),
        tone: 'success',
      });
      void queryClient.invalidateQueries({ queryKey: ['admin', 'approvals'] });
    },
  });

  const riderMutation = useMutation({
    mutationFn: ({ id, action }: { id: string; action: 'approve' | 'suspend' }) =>
      action === 'approve' ? approveRider(id) : suspendRider(id),
    onMutate: async ({ id, action }) => {
      await queryClient.cancelQueries({ queryKey });
      const prev = queryClient.getQueryData<ApprovalsOverview>(queryKey);
      if (prev) {
        const nextStatus: ApprovalStatus = action === 'approve' ? 'APPROVED' : 'SUSPENDED';
        queryClient.setQueryData<ApprovalsOverview>(queryKey, {
          ...prev,
          riders: prev.riders.map((r) => (r.id === id ? { ...r, status: nextStatus } : r)),
        });
      }
      return { prev };
    },
    onError: (_err, _vars, ctx) => {
      if (ctx?.prev) queryClient.setQueryData(queryKey, ctx.prev);
      toast({ title: t('common.retry'), tone: 'error' });
    },
    onSuccess: (_data, vars) => {
      toast({
        title: vars.action === 'approve' ? t('admin.approvedToast') : t('admin.suspendedToast'),
        tone: 'success',
      });
      void queryClient.invalidateQueries({ queryKey: ['admin', 'approvals'] });
    },
  });

  const data = approvalsQuery.data;

  const vendorsContent = approvalsQuery.isLoading ? (
    <div className="grid gap-3 md:grid-cols-2">
      <Skeleton className="h-36 w-full rounded-card" />
      <Skeleton className="h-36 w-full rounded-card" />
    </div>
  ) : !data || data.vendors.length === 0 ? (
    <EmptyState
      icon={<Store className="h-7 w-7" />}
      title={t('admin.tabHotels')}
      description={t('admin.noPendingVendors')}
    />
  ) : (
    <div className="grid gap-3 md:grid-cols-2">
      {data.vendors.map((vendor) => (
        <Card key={vendor.id} className="flex flex-col justify-between gap-4">
          <div className="space-y-1.5">
            <div className="flex items-start justify-between gap-2">
              <h3 className="text-base font-bold text-text">{vendor.name}</h3>
              <span
                className={`rounded-full px-2.5 py-0.5 text-xs font-bold ${STATUS_BADGE[vendor.status]}`}
              >
                {vendor.status}
              </span>
            </div>
            <p className="text-xs text-text-muted">
              {vendor.ownerName} · {vendor.phone}
            </p>
            <p className="inline-flex items-center gap-1 text-xs text-text-muted">
              <MapPin className="h-3.5 w-3.5 shrink-0 text-primary" />
              <span>{vendor.addressText}</span>
            </p>
          </div>
          <div className="flex flex-wrap gap-2 border-t border-border pt-3">
            {vendor.status !== 'APPROVED' && (
              <Button
                size="sm"
                leftIcon={<CheckCircle2 className="h-4 w-4" />}
                onClick={() => vendorMutation.mutate({ id: vendor.id, action: 'approve' })}
              >
                {t('admin.approve')}
              </Button>
            )}
            {vendor.status !== 'SUSPENDED' && (
              <Button
                size="sm"
                variant="outline"
                leftIcon={<XCircle className="h-4 w-4 text-error" />}
                onClick={() => vendorMutation.mutate({ id: vendor.id, action: 'suspend' })}
              >
                {t('admin.suspend')}
              </Button>
            )}
          </div>
        </Card>
      ))}
    </div>
  );

  const ridersContent = approvalsQuery.isLoading ? (
    <div className="grid gap-3 md:grid-cols-2">
      <Skeleton className="h-36 w-full rounded-card" />
      <Skeleton className="h-36 w-full rounded-card" />
    </div>
  ) : !data || data.riders.length === 0 ? (
    <EmptyState
      icon={<Bike className="h-7 w-7" />}
      title={t('admin.tabRiders')}
      description={t('admin.noPendingRiders')}
    />
  ) : (
    <div className="grid gap-3 md:grid-cols-2">
      {data.riders.map((rider) => (
        <Card key={rider.id} className="flex flex-col justify-between gap-4">
          <div className="space-y-1.5">
            <div className="flex items-start justify-between gap-2">
              <h3 className="text-base font-bold text-text">{rider.name}</h3>
              <span
                className={`rounded-full px-2.5 py-0.5 text-xs font-bold ${STATUS_BADGE[rider.status]}`}
              >
                {rider.status}
              </span>
            </div>
            <p className="text-xs text-text-muted">{rider.phone}</p>
            <p className="text-xs font-medium text-text">
              {rider.vehicleType} · {rider.vehicleNumber}
            </p>
          </div>
          <div className="flex flex-wrap gap-2 border-t border-border pt-3">
            {rider.status !== 'APPROVED' && (
              <Button
                size="sm"
                leftIcon={<CheckCircle2 className="h-4 w-4" />}
                onClick={() => riderMutation.mutate({ id: rider.id, action: 'approve' })}
              >
                {t('admin.approve')}
              </Button>
            )}
            {rider.status !== 'SUSPENDED' && (
              <Button
                size="sm"
                variant="outline"
                leftIcon={<XCircle className="h-4 w-4 text-error" />}
                onClick={() => riderMutation.mutate({ id: rider.id, action: 'suspend' })}
              >
                {t('admin.suspend')}
              </Button>
            )}
          </div>
        </Card>
      ))}
    </div>
  );

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <div className="inline-flex items-center gap-1.5 text-xs font-bold uppercase tracking-wider text-primary">
            <ShieldCheck className="h-4 w-4" />
            <span>{t('nav.admin')}</span>
          </div>
          <h1 className="mt-1 text-2xl font-bold text-text">{t('admin.title')}</h1>
          <p className="text-sm text-text-muted">{t('admin.subtitle')}</p>
        </div>
      </div>

      <div className="no-scrollbar flex gap-2 overflow-x-auto pb-1">
        <Chip active={filter === 'ALL'} onClick={() => setFilter('ALL')}>
          {t('admin.filterAll')}
        </Chip>
        <Chip active={filter === 'PENDING'} onClick={() => setFilter('PENDING')}>
          {t('admin.filterPending')}
        </Chip>
        <Chip active={filter === 'APPROVED'} onClick={() => setFilter('APPROVED')}>
          {t('admin.filterApproved')}
        </Chip>
        <Chip active={filter === 'SUSPENDED'} onClick={() => setFilter('SUSPENDED')}>
          {t('admin.filterSuspended')}
        </Chip>
      </div>

      <Tabs
        items={[
          {
            value: 'hotels',
            label: `${t('admin.tabHotels')} (${data?.vendors.length ?? 0})`,
            content: vendorsContent,
          },
          {
            value: 'riders',
            label: `${t('admin.tabRiders')} (${data?.riders.length ?? 0})`,
            content: ridersContent,
          },
        ]}
      />
    </div>
  );
}
