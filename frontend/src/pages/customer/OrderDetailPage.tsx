import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ArrowLeft, Bike, Clock, MapPin, PhoneCall, RotateCcw, Wifi, WifiOff } from 'lucide-react';
import { useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { LiveTrackingMap } from '@/components/map/LiveTrackingMap';
import {
  Button,
  Card,
  EmptyState,
  Input,
  Modal,
  PriceTag,
  Skeleton,
  toast,
} from '@/components/ui';
import {
  ApiClientError,
  cancelOrder,
  fetchOrderDetail,
  reorderPreview,
  type OrderResponse,
  type OrderStatus,
  type RiderLocationView,
} from '@/lib/api';
import { cn } from '@/lib/cn';
import { useStompRealtime } from '@/lib/ws';
import { useCartStore } from '@/stores/cartStore';

const TIMELINE_STEPS: OrderStatus[] = [
  'PLACED',
  'ACCEPTED',
  'PREPARING',
  'READY',
  'PICKED_UP',
  'DELIVERED',
];

function statusBadgeClass(status: OrderStatus): string {
  switch (status) {
    case 'DELIVERED':
    case 'ACCEPTED':
    case 'READY':
      return 'bg-success-soft text-success';
    case 'PLACED':
    case 'PREPARING':
    case 'PICKED_UP':
      return 'bg-warning-soft text-warning';
    case 'CANCELLED':
    case 'REJECTED':
      return 'bg-error-soft text-error';
  }
}

export default function OrderDetailPage() {
  const { id } = useParams<{ id: string }>();
  const { t } = useTranslation();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const loadFromQuote = useCartStore((s) => s.loadFromQuote);

  const [cancelOpen, setCancelOpen] = useState(false);
  const [cancelReason, setCancelReason] = useState('');
  const [liveLocation, setLiveLocation] = useState<RiderLocationView | null>(null);
  const [wsConnected, setWsConnected] = useState(false);

  const orderQuery = useQuery({
    queryKey: ['order', id],
    queryFn: () => fetchOrderDetail(id!),
    enabled: Boolean(id),
    staleTime: 5_000,
    refetchInterval: (query) => {
      const st = query.state.data?.status;
      const isActive = st && st !== 'DELIVERED' && st !== 'CANCELLED' && st !== 'REJECTED';
      return isActive && !wsConnected ? 10_000 : false;
    },
  });

  const orderData = orderQuery.data;
  const isActiveOrder = Boolean(
    orderData &&
      orderData.status !== 'DELIVERED' &&
      orderData.status !== 'CANCELLED' &&
      orderData.status !== 'REJECTED',
  );

  useEffect(() => {
    if (orderData?.currentLocation) {
      setLiveLocation(orderData.currentLocation);
    } else if (!isActiveOrder) {
      setLiveLocation(null);
    }
  }, [orderData?.currentLocation, isActiveOrder]);

  const { connected } = useStompRealtime({
    enabled: Boolean(id && isActiveOrder),
    topics: id
      ? [
          {
            destination: `/topic/orders/${id}`,
            onMessage: () => {
              void queryClient.invalidateQueries({ queryKey: ['order', id] });
              void queryClient.invalidateQueries({ queryKey: ['orders'] });
            },
          },
          {
            destination: `/topic/orders/${id}/location`,
            onMessage: (payload) => {
              const loc = payload as RiderLocationView;
              if (loc && typeof loc.lat === 'number' && typeof loc.lng === 'number') {
                setLiveLocation(loc);
              }
            },
          },
        ]
      : [],
    onReconnect: () => {
      if (id) {
        void queryClient.invalidateQueries({ queryKey: ['order', id] });
      }
    },
  });

  useEffect(() => {
    setWsConnected(connected);
  }, [connected]);

  const cancelMutation = useMutation({
    mutationFn: () => cancelOrder(id!, cancelReason.trim() || undefined),
    onSuccess: (updated: OrderResponse) => {
      setCancelOpen(false);
      setCancelReason('');
      queryClient.setQueryData(['order', id], updated);
      void queryClient.invalidateQueries({ queryKey: ['orders'] });
      toast({ title: t('orders.cancelledToast'), tone: 'success' });
    },
    onError: (err) => {
      toast({
        title: err instanceof ApiClientError ? err.message : 'Could not cancel order',
        tone: 'error',
      });
    },
  });

  const reorderMutation = useMutation({
    mutationFn: () => reorderPreview(id!),
    onSuccess: (quote) => {
      loadFromQuote(quote);
      toast({
        title: quote.hasChanges ? t('orders.reorderUpdatedToast') : t('orders.reorderSuccess'),
        tone: quote.hasChanges ? 'warning' : 'success',
      });
      navigate('/cart');
    },
    onError: (err) => {
      toast({
        title: err instanceof ApiClientError ? err.message : 'Reorder failed',
        tone: 'error',
      });
    },
  });

  if (orderQuery.isLoading) {
    return (
      <div className="mx-auto max-w-2xl space-y-4">
        <Skeleton className="h-36 w-full rounded-card" />
        <Skeleton className="h-44 w-full rounded-card" />
      </div>
    );
  }

  if (orderQuery.isError || !orderQuery.data) {
    return (
      <EmptyState
        title={t('notFound.title')}
        description={t('notFound.description')}
        actionLabel={t('orders.title')}
        onAction={() => navigate('/orders')}
      />
    );
  }

  const order = orderQuery.data;
  const activeStepIndex = TIMELINE_STEPS.indexOf(order.status);

  return (
    <div className="mx-auto max-w-2xl space-y-4">
      <div className="flex items-center justify-between gap-2">
        <Link
          to="/orders"
          className="inline-flex min-h-[44px] items-center gap-1.5 text-sm font-semibold text-primary hover:underline"
        >
          <ArrowLeft className="h-4 w-4" aria-hidden="true" />
          <span>{t('orders.title')}</span>
        </Link>
        {isActiveOrder && (
          <span
            className={cn(
              'inline-flex items-center gap-1.5 rounded-full px-3 py-1 text-xs font-semibold',
              connected ? 'bg-success-soft text-success' : 'bg-warning-soft text-warning',
            )}
          >
            {connected ? <Wifi className="h-3.5 w-3.5" /> : <WifiOff className="h-3.5 w-3.5" />}
            {connected ? t('tracking.liveConnected') : t('tracking.livePolling')}
          </span>
        )}
      </div>

      <Card className="space-y-4">
        <div className="flex flex-wrap items-start justify-between gap-2">
          <div>
            <p className="text-xs font-bold uppercase tracking-wider text-text-muted">
              {t('orders.orderNumber', { number: order.orderNumber })}
            </p>
            <h1 className="text-xl font-bold text-text">{order.vendorName}</h1>
          </div>
          <div className="flex flex-wrap items-center gap-2">
            {isActiveOrder && order.etaMinutes > 0 && (
              <span className="inline-flex items-center gap-1 rounded-full bg-primary-soft px-3 py-1 text-xs font-bold text-primary">
                <Clock className="h-3.5 w-3.5" aria-hidden="true" />
                {t('tracking.etaBadge', { mins: order.etaMinutes })}
              </span>
            )}
            <span
              className={cn(
                'inline-flex items-center rounded-full px-3 py-1 text-xs font-bold',
                statusBadgeClass(order.status),
              )}
            >
              {t(`orders.status.${order.status}`)}
            </span>
          </div>
        </div>

        {/* Visual Animated Progress Stepper */}
        {order.status !== 'CANCELLED' && order.status !== 'REJECTED' && (
          <div className="grid grid-cols-6 gap-1 pt-1" aria-label="Order progress">
            {TIMELINE_STEPS.map((step, idx) => {
              const reached = activeStepIndex >= idx;
              const current = activeStepIndex === idx;
              return (
                <div key={step} className="space-y-1 text-center">
                  <div
                    className={cn(
                      'h-2 rounded-full transition-all duration-300',
                      reached ? 'bg-primary' : 'bg-surface-muted',
                      current && isActiveOrder && 'animate-pulse',
                    )}
                  />
                  <p className={cn('truncate text-[10px] font-semibold', reached ? 'text-text' : 'text-text-subtle')}>
                    {t(`orders.status.${step}`)}
                  </p>
                </div>
              );
            })}
          </div>
        )}

        {order.deliveryCode && (
          <div className="rounded-card border border-primary/25 bg-primary-soft p-3.5 text-center">
            <p className="text-[11px] font-bold uppercase tracking-wider text-primary">
              {t('checkout.deliveryCodeLabel')}
            </p>
            <p className="mt-1 text-2xl font-extrabold tracking-[0.25em] text-text tabular-nums">
              {order.deliveryCode}
            </p>
            <p className="mt-0.5 text-xs text-text-muted">{t('checkout.deliveryCodeHint')}</p>
          </div>
        )}

        {order.assignedRider && (
          <div className="flex flex-wrap items-center justify-between gap-2 rounded-control border border-border bg-bg p-3">
            <div className="flex items-center gap-2.5">
              <div className="flex h-9 w-9 items-center justify-center rounded-full bg-primary-soft text-primary">
                <Bike className="h-4 w-4" aria-hidden="true" />
              </div>
              <div className="text-xs">
                <p className="font-bold text-text">
                  {t('tracking.assignedRider')}: {order.assignedRider.name}
                </p>
                <p className="text-text-muted">
                  {order.assignedRider.vehicleType} · {order.assignedRider.vehicleNumber}
                </p>
              </div>
            </div>
            {order.assignedRider.phone && (
              <a
                href={`tel:${order.assignedRider.phone}`}
                className="inline-flex min-h-[40px] items-center gap-1.5 rounded-control bg-primary px-3 text-xs font-bold text-primary-foreground"
              >
                <PhoneCall className="h-3.5 w-3.5" aria-hidden="true" />
                <span>{t('tracking.callRider')}</span>
              </a>
            )}
          </div>
        )}

        <div className="flex items-start gap-2.5 text-xs text-text-muted">
          <MapPin className="mt-0.5 h-4 w-4 shrink-0 text-primary" aria-hidden="true" />
          <div>
            <p className="font-bold text-text">
              {t('orders.deliverTo')}: {order.deliveryAddress.label}
            </p>
            <p>{order.deliveryAddress.landmarkText}</p>
            {order.deliveryAddress.fullText && <p>{order.deliveryAddress.fullText}</p>}
          </div>
        </div>

        {order.cancelledReason && (
          <div className="rounded-control border border-error/30 bg-error-soft p-3 text-xs text-error">
            {order.cancelledReason}
          </div>
        )}
      </Card>

      {isActiveOrder && (order.status === 'READY' || order.status === 'PICKED_UP') && liveLocation && (
        <Card className="space-y-2">
          <p className="text-sm font-bold text-text">{t('tracking.liveMapTitle')}</p>
          <LiveTrackingMap
            dropLat={order.deliveryAddress.lat}
            dropLng={order.deliveryAddress.lng}
            dropLabel={order.deliveryAddress.label}
            riderLocation={{ lat: liveLocation.lat, lng: liveLocation.lng }}
          />
        </Card>
      )}

      <Card className="space-y-3">
        <h2 className="text-base font-bold text-text">{t('orders.itemsTitle')}</h2>
        <div className="space-y-2">
          {order.items.map((item) => (
            <div key={item.id} className="flex items-center justify-between text-sm">
              <span className="text-text">
                {item.quantity}x {item.nameSnapshot}
              </span>
              <PriceTag paise={item.lineTotalPaise} size="sm" />
            </div>
          ))}
        </div>
        <div className="border-t border-border pt-2.5 space-y-1 text-sm">
          <div className="flex items-center justify-between text-text-muted">
            <span>{t('cart.subtotal')}</span>
            <PriceTag paise={order.subtotalPaise} size="sm" />
          </div>
          <div className="flex items-center justify-between text-text-muted">
            <span>{t('cart.deliveryFee')}</span>
            <PriceTag paise={order.deliveryFeePaise} size="sm" />
          </div>
          <div className="flex items-center justify-between pt-1">
            <span className="font-bold text-text">{t('cart.total')}</span>
            <PriceTag paise={order.totalPaise} size="md" />
          </div>
        </div>
      </Card>

      {order.history.length > 0 && (
        <Card className="space-y-3">
          <h2 className="text-base font-bold text-text">{t('orders.timelineTitle')}</h2>
          <ol className="space-y-2.5 border-l-2 border-primary/30 pl-4">
            {order.history.map((entry, idx) => (
              <li key={`${entry.toStatus}-${idx}`} className="text-xs">
                <p className="font-bold text-text">
                  {t(`orders.status.${entry.toStatus}`)}
                </p>
                <p className="text-text-subtle">
                  {new Date(entry.changedAt).toLocaleString()}
                  {entry.note ? ` · ${entry.note}` : ''}
                </p>
              </li>
            ))}
          </ol>
        </Card>
      )}

      <div className="flex flex-wrap items-center gap-2">
        <Button
          variant="secondary"
          leftIcon={<RotateCcw className="h-4 w-4" />}
          loading={reorderMutation.isPending}
          onClick={() => reorderMutation.mutate()}
        >
          {t('orders.reorder')}
        </Button>

        {order.status === 'PLACED' && (
          <Button variant="danger" onClick={() => setCancelOpen(true)}>
            {t('orders.cancelOrder')}
          </Button>
        )}
      </div>

      <Modal
        open={cancelOpen}
        onOpenChange={setCancelOpen}
        title={t('orders.cancelConfirmTitle', { number: order.orderNumber })}
        description={t('orders.cancelConfirmDesc')}
      >
        <div className="space-y-4">
          <Input
            label={t('orders.cancelOrder')}
            placeholder={t('orders.cancelReasonPlaceholder')}
            value={cancelReason}
            onChange={(e) => setCancelReason(e.target.value)}
            maxLength={500}
          />
          <div className="flex justify-end gap-2">
            <Button variant="outline" onClick={() => setCancelOpen(false)}>
              {t('common.cancel')}
            </Button>
            <Button
              variant="danger"
              loading={cancelMutation.isPending}
              onClick={() => cancelMutation.mutate()}
            >
              {t('orders.cancelConfirmAction')}
            </Button>
          </div>
        </div>
      </Modal>
    </div>
  );
}
