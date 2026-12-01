import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { AlertTriangle, Check, ClipboardList } from 'lucide-react';
import { useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Button, Card, EmptyState, PriceTag, Skeleton, toast } from '@/components/ui';
import {
  ackAdminAlert,
  adminAssignRider,
  adminForceCancelOrder,
  ApiClientError,
  fetchAdminAlerts,
  fetchAdminOrders,
  fetchApprovedRiders,
} from '@/lib/api';
import { useStompRealtime } from '@/lib/ws';

export default function AdminOrdersPage() {
  const { t } = useTranslation();
  const queryClient = useQueryClient();
  const [wsConnected, setWsConnected] = useState(false);
  const [selectedRiderByOrder, setSelectedRiderByOrder] = useState<Record<string, string>>({});

  const ordersQuery = useQuery({
    queryKey: ['admin', 'orders'],
    queryFn: fetchAdminOrders,
    refetchInterval: wsConnected ? false : 10_000,
  });

  const alertsQuery = useQuery({
    queryKey: ['admin', 'alerts'],
    queryFn: fetchAdminAlerts,
    refetchInterval: wsConnected ? false : 10_000,
  });

  const ridersQuery = useQuery({
    queryKey: ['admin', 'riders', 'approved'],
    queryFn: fetchApprovedRiders,
  });

  const { connected } = useStompRealtime({
    enabled: true,
    topics: [
      {
        destination: '/topic/admin/orders',
        onMessage: () => void queryClient.invalidateQueries({ queryKey: ['admin', 'orders'] }),
      },
      {
        destination: '/topic/admin/alerts',
        onMessage: () => void queryClient.invalidateQueries({ queryKey: ['admin', 'alerts'] }),
      },
    ],
    onReconnect: () => {
      void queryClient.invalidateQueries({ queryKey: ['admin', 'orders'] });
      void queryClient.invalidateQueries({ queryKey: ['admin', 'alerts'] });
    },
  });

  useEffect(() => {
    setWsConnected(connected);
  }, [connected]);

  const ackMutation = useMutation({
    mutationFn: ackAdminAlert,
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ['admin', 'alerts'] }),
  });

  const assignMutation = useMutation({
    mutationFn: ({ orderId, partnerId }: { orderId: string; partnerId: string }) =>
      adminAssignRider(orderId, partnerId),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['admin', 'orders'] });
      toast({ title: 'Rider assigned', tone: 'success' });
    },
    onError: (err) => {
      toast({
        title: err instanceof ApiClientError ? err.message : 'Assignment failed',
        tone: 'error',
      });
    },
  });

  const cancelMutation = useMutation({
    mutationFn: (orderId: string) => adminForceCancelOrder(orderId, 'Cancelled by admin'),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['admin', 'orders'] });
      toast({ title: t('orders.cancelledToast'), tone: 'success' });
    },
  });

  const unackedAlerts = (alertsQuery.data ?? []).filter((a) => !a.acknowledged);
  const orders = ordersQuery.data ?? [];
  const riders = ridersQuery.data ?? [];

  if (ordersQuery.isLoading) {
    return <Skeleton className="h-40 w-full rounded-card" />;
  }

  return (
    <div className="space-y-5">
      <div className="flex items-center gap-2">
        <ClipboardList className="h-5 w-5 text-primary" aria-hidden="true" />
        <h1 className="text-2xl font-bold text-text">{t('admin.ordersPlaceholderTitle')}</h1>
      </div>

      {unackedAlerts.length > 0 && (
        <Card className="border-error/40 bg-error-soft space-y-3">
          <p className="inline-flex items-center gap-2 text-sm font-bold text-error">
            <AlertTriangle className="h-4 w-4" aria-hidden="true" />
            Action Required Alerts ({unackedAlerts.length})
          </p>
          <div className="space-y-2">
            {unackedAlerts.map((alert) => (
              <div
                key={alert.id}
                className="flex flex-wrap items-center justify-between gap-2 rounded-control bg-surface p-3 text-xs"
              >
                <div>
                  <p className="font-bold text-text">{alert.alertType}</p>
                  <p className="text-text-muted">{alert.message}</p>
                </div>
                <Button
                  size="sm"
                  variant="secondary"
                  leftIcon={<Check className="h-3.5 w-3.5" />}
                  onClick={() => ackMutation.mutate(alert.id)}
                >
                  Acknowledge
                </Button>
              </div>
            ))}
          </div>
        </Card>
      )}

      {orders.length === 0 ? (
        <EmptyState
          icon={<ClipboardList className="h-7 w-7" />}
          title={t('admin.ordersPlaceholderTitle')}
          description={t('orders.emptyDesc')}
        />
      ) : (
        <div className="space-y-3">
          {orders.map((order) => {
            const isActive =
              order.status !== 'DELIVERED' &&
              order.status !== 'CANCELLED' &&
              order.status !== 'REJECTED';
            const selectedRiderId =
              selectedRiderByOrder[order.id] ?? order.assignedRider?.partnerId ?? '';

            return (
              <Card key={order.id} className="space-y-3">
                <div className="flex flex-wrap items-start justify-between gap-2">
                  <div>
                    <p className="text-xs font-bold uppercase tracking-wider text-text-muted">
                      {order.orderNumber} · {order.vendorName}
                    </p>
                    <p className="text-sm font-semibold text-text">
                      {order.deliveryAddress.label} · {order.deliveryAddress.landmarkText}
                    </p>
                    {order.assignedRider && (
                      <p className="text-xs text-primary font-semibold">
                        {t('tracking.assignedRider')}: {order.assignedRider.name} ({order.assignedRider.vehicleNumber})
                      </p>
                    )}
                    {order.deliveryCodeLocked && (
                      <p className="text-xs font-bold text-error">Delivery code locked</p>
                    )}
                  </div>
                  <div className="text-right space-y-1">
                    <span className="inline-block rounded-full bg-surface-muted px-3 py-1 text-xs font-bold text-text">
                      {t(`orders.status.${order.status}`)}
                    </span>
                    <div>
                      <PriceTag paise={order.totalPaise} size="sm" />
                    </div>
                  </div>
                </div>

                {isActive && (
                  <div className="flex flex-wrap items-center gap-2 border-t border-border pt-3">
                    <select
                      aria-label={`Assign rider for ${order.orderNumber}`}
                      value={selectedRiderId}
                      onChange={(e) =>
                        setSelectedRiderByOrder((prev) => ({
                          ...prev,
                          [order.id]: e.target.value,
                        }))
                      }
                      className="min-h-[40px] rounded-control border border-border bg-bg px-3 text-xs text-text"
                    >
                      <option value="">Select approved rider...</option>
                      {riders.map((r) => (
                        <option key={r.partnerId} value={r.partnerId}>
                          {r.name} ({r.vehicleNumber}){r.online ? ' · Online' : ' · Offline'}
                        </option>
                      ))}
                    </select>
                    <Button
                      size="sm"
                      disabled={!selectedRiderId}
                      onClick={() =>
                        assignMutation.mutate({ orderId: order.id, partnerId: selectedRiderId })
                      }
                    >
                      Assign / Reassign Rider
                    </Button>
                    <Button
                      size="sm"
                      variant="danger"
                      onClick={() => cancelMutation.mutate(order.id)}
                    >
                      Force Cancel
                    </Button>
                  </div>
                )}
              </Card>
            );
          })}
        </div>
      )}
    </div>
  );
}
