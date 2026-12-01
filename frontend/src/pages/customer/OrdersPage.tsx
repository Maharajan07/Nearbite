import { useMutation, useQuery } from '@tanstack/react-query';
import { RotateCcw, ShoppingBag } from 'lucide-react';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useNavigate } from 'react-router-dom';
import {
  Button,
  Card,
  EmptyState,
  PriceTag,
  Skeleton,
  toast,
} from '@/components/ui';
import {
  ApiClientError,
  fetchOrders,
  reorderPreview,
  type OrderResponse,
  type OrderStatus,
} from '@/lib/api';
import { cn } from '@/lib/cn';
import { useCartStore } from '@/stores/cartStore';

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

export default function OrdersPage() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const loadFromQuote = useCartStore((s) => s.loadFromQuote);
  const [reorderingId, setReorderingId] = useState<string | null>(null);

  const ordersQuery = useQuery({
    queryKey: ['orders'],
    queryFn: fetchOrders,
    staleTime: 15_000,
  });

  const reorderMutation = useMutation({
    mutationFn: async (order: OrderResponse) => {
      setReorderingId(order.id);
      return reorderPreview(order.id);
    },
    onSuccess: (quote) => {
      setReorderingId(null);
      loadFromQuote(quote);
      toast({
        title: quote.hasChanges ? t('orders.reorderUpdatedToast') : t('orders.reorderSuccess'),
        tone: quote.hasChanges ? 'warning' : 'success',
      });
      navigate('/cart');
    },
    onError: (err) => {
      setReorderingId(null);
      toast({
        title: err instanceof ApiClientError ? err.message : 'Reorder failed',
        tone: 'error',
      });
    },
  });

  if (ordersQuery.isLoading) {
    return (
      <div className="mx-auto max-w-2xl space-y-3">
        <Skeleton className="h-28 w-full rounded-card" />
        <Skeleton className="h-28 w-full rounded-card" />
      </div>
    );
  }

  const orders = ordersQuery.data ?? [];

  if (orders.length === 0) {
    return (
      <div className="mx-auto max-w-2xl space-y-4">
        <h1 className="text-2xl font-bold text-text">{t('orders.title')}</h1>
        <EmptyState
          icon={<ShoppingBag className="h-7 w-7" />}
          title={t('orders.emptyTitle')}
          description={t('orders.emptyDesc')}
          actionLabel={t('cart.browseHotels')}
          onAction={() => navigate('/')}
        />
      </div>
    );
  }

  return (
    <div className="mx-auto max-w-2xl space-y-4">
      <h1 className="text-2xl font-bold text-text">{t('orders.title')}</h1>

      <div className="space-y-3">
        {orders.map((order) => (
          <Card key={order.id} className="space-y-3">
            <div className="flex flex-wrap items-start justify-between gap-2">
              <div className="space-y-0.5">
                <p className="text-xs font-bold uppercase tracking-wider text-text-muted">
                  {t('orders.orderNumber', { number: order.orderNumber })}
                </p>
                <h2 className="text-base font-bold text-text">{order.vendorName}</h2>
              </div>
              <span
                className={cn(
                  'inline-flex items-center rounded-full px-3 py-1 text-xs font-bold',
                  statusBadgeClass(order.status),
                )}
              >
                {t(`orders.status.${order.status}`)}
              </span>
            </div>

            <p className="text-xs text-text-muted">
              {order.items.map((i) => `${i.quantity}x ${i.nameSnapshot}`).join(' · ')}
            </p>

            <div className="flex flex-wrap items-center justify-between gap-2 border-t border-border pt-3">
              <PriceTag paise={order.totalPaise} size="md" />
              <div className="flex items-center gap-2">
                <Button
                  size="sm"
                  variant="secondary"
                  loading={reorderingId === order.id && reorderMutation.isPending}
                  leftIcon={<RotateCcw className="h-3.5 w-3.5" />}
                  onClick={() => reorderMutation.mutate(order)}
                >
                  {reorderingId === order.id && reorderMutation.isPending
                    ? t('orders.reordering')
                    : t('orders.reorder')}
                </Button>
                <Link
                  to={`/orders/${order.id}`}
                  className="inline-flex min-h-[44px] items-center rounded-control border border-border px-3.5 text-sm font-semibold text-text hover:bg-surface-muted"
                >
                  {t('orders.viewDetails')}
                </Link>
              </div>
            </div>
          </Card>
        ))}
      </div>
    </div>
  );
}
