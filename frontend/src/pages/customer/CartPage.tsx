import { useQuery } from '@tanstack/react-query';
import { AlertTriangle, ShoppingCart, Trash2 } from 'lucide-react';
import { useEffect } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useNavigate } from 'react-router-dom';
import {
  Button,
  Card,
  EmptyState,
  PriceTag,
  SmartImage,
  Stepper,
  toast,
} from '@/components/ui';
import { quoteOrder, resolveMediaUrl } from '@/lib/api';
import { formatPaise } from '@/lib/format';
import { useAuthStore } from '@/stores/authStore';
import {
  selectCartCount,
  selectCartSubtotalPaise,
  useCartStore,
} from '@/stores/cartStore';

export default function CartPage() {
  const { t } = useTranslation();
  const navigate = useNavigate();

  const user = useAuthStore((s) => s.user);
  const accessToken = useAuthStore((s) => s.accessToken);
  const isAuthenticated = Boolean(user && accessToken);

  const vendorId = useCartStore((s) => s.vendorId);
  const vendorName = useCartStore((s) => s.vendorName);
  const hotelLat = useCartStore((s) => s.hotelLat);
  const hotelLng = useCartStore((s) => s.hotelLng);
  const minOrderAmountPaise = useCartStore((s) => s.minOrderAmountPaise);
  const items = useCartStore((s) => s.items);
  const updateExistingQuantity = useCartStore((s) => s.updateExistingQuantity);
  const removeItem = useCartStore((s) => s.removeItem);
  const restoreItem = useCartStore((s) => s.restoreItem);
  const applyQuoteUpdates = useCartStore((s) => s.applyQuoteUpdates);
  const clearCart = useCartStore((s) => s.clearCart);

  const itemCount = selectCartCount(items);
  const subtotalPaise = selectCartSubtotalPaise(items);

  const quoteQuery = useQuery({
    queryKey: [
      'cart-quote',
      vendorId,
      items.map((i) => `${i.menuItemId}:${i.quantity}:${i.pricePaise}`).join('|'),
    ],
    queryFn: () =>
      quoteOrder({
        vendorId: vendorId!,
        address: {
          label: 'Check',
          lat: hotelLat ?? 13.0418,
          lng: hotelLng ?? 80.2341,
          landmarkText: 'Cart price review',
        },
        items: items.map((i) => ({
          menuItemId: i.menuItemId,
          quantity: i.quantity,
          expectedUnitPricePaise: i.pricePaise,
        })),
      }),
    enabled: Boolean(isAuthenticated && vendorId && items.length > 0),
    staleTime: 0,
  });

  useEffect(() => {
    // Keep title accessible
  }, []);

  if (items.length === 0 || !vendorId) {
    return (
      <EmptyState
        icon={<ShoppingCart className="h-7 w-7" />}
        title={t('cart.emptyTitle')}
        description={t('cart.emptyDesc')}
        actionLabel={t('cart.browseHotels')}
        onAction={() => navigate('/')}
      />
    );
  }

  const quote = quoteQuery.data;
  const effectiveMinOrder = quote?.minOrderAmountPaise ?? minOrderAmountPaise;
  const effectiveSubtotal = quote?.subtotalPaise ?? subtotalPaise;
  const shortfallPaise = Math.max(0, effectiveMinOrder - effectiveSubtotal);
  const changedById = new Map(quote?.items.map((q) => [q.menuItemId, q]) ?? []);

  const handleRemoveWithUndo = (menuItemId: string) => {
    const removed = removeItem(menuItemId);
    if (!removed) return;
    toast({
      title: t('cart.itemRemoved', { name: removed.item.name }),
      actionLabel: t('cart.undo'),
      onAction: () => restoreItem(removed),
    });
  };

  return (
    <div className="mx-auto max-w-2xl space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div>
          <h1 className="text-2xl font-bold text-text">{t('cart.title')}</h1>
          <Link
            to={`/hotels/${vendorId}`}
            className="text-sm font-semibold text-primary hover:underline"
          >
            {vendorName} · {t('cart.itemsCount', { count: itemCount })}
          </Link>
        </div>
        <Button variant="ghost" size="sm" onClick={clearCart}>
          {t('cart.clearCart')}
        </Button>
      </div>

      {quote && !quote.hotelOpen && (
        <Card className="border-error/40 bg-error-soft">
          <div className="flex items-start gap-3">
            <AlertTriangle className="h-5 w-5 shrink-0 text-error" aria-hidden="true" />
            <p className="text-sm font-semibold text-error">{t('cart.hotelClosedError')}</p>
          </div>
        </Card>
      )}

      {quote?.hasChanges && (
        <Card className="border-warning/40 bg-warning-soft space-y-3">
          <div className="flex items-start gap-3">
            <AlertTriangle className="h-5 w-5 shrink-0 text-warning" aria-hidden="true" />
            <div className="space-y-1">
              <p className="text-sm font-bold text-text">{t('cart.priceReviewTitle')}</p>
              <p className="text-xs text-text-muted">{t('cart.priceReviewDesc')}</p>
            </div>
          </div>
          <Button size="sm" onClick={() => applyQuoteUpdates(quote)}>
            {t('cart.acceptUpdates')}
          </Button>
        </Card>
      )}

      <div className="space-y-3">
        {items.map((item) => {
          const verified = changedById.get(item.menuItemId);
          return (
            <Card key={item.menuItemId} className="flex items-center justify-between gap-3">
              <div className="flex min-w-0 items-center gap-3">
                <SmartImage
                  src={resolveMediaUrl(item.imageThumbUrl)}
                  alt={item.name}
                  width={64}
                  height={64}
                  className="h-16 w-16 shrink-0 rounded-control"
                />
                <div className="min-w-0 space-y-1">
                  <p className="truncate text-sm font-bold text-text">{item.name}</p>
                  <PriceTag paise={verified?.currentPricePaise ?? item.pricePaise} size="sm" />
                  {verified?.priceChanged && verified.available && (
                    <p className="text-xs font-semibold text-warning">
                      {t('cart.priceChangedFrom', {
                        oldPrice: formatPaise(item.pricePaise),
                        newPrice: formatPaise(verified.currentPricePaise),
                      })}
                    </p>
                  )}
                  {verified && !verified.available && (
                    <p className="text-xs font-semibold text-error">
                      {t('cart.unavailableNow')}
                    </p>
                  )}
                </div>
              </div>

              <div className="flex shrink-0 items-center gap-2">
                <Stepper
                  value={item.quantity}
                  onChange={(next) => {
                    if (next === 0) {
                      handleRemoveWithUndo(item.menuItemId);
                    } else {
                      updateExistingQuantity(item.menuItemId, next);
                    }
                  }}
                />
                <button
                  type="button"
                  aria-label={`Remove ${item.name}`}
                  onClick={() => handleRemoveWithUndo(item.menuItemId)}
                  className="flex h-11 w-11 items-center justify-center rounded-control text-text-muted hover:bg-surface-muted hover:text-error"
                >
                  <Trash2 className="h-4 w-4" aria-hidden="true" />
                </button>
              </div>
            </Card>
          );
        })}
      </div>

      {shortfallPaise > 0 && (
        <Card className="border-warning/30 bg-warning-soft text-xs font-semibold text-text">
          {t('cart.minOrderShortfall', {
            amount: formatPaise(shortfallPaise),
            minOrder: formatPaise(effectiveMinOrder),
          })}
        </Card>
      )}

      <Card className="space-y-3">
        <div className="flex items-center justify-between text-sm">
          <span className="text-text-muted">{t('cart.subtotal')}</span>
          <PriceTag paise={effectiveSubtotal} size="md" />
        </div>
        <Button
          fullWidth
          size="lg"
          disabled={Boolean((quote && !quote.hotelOpen) || quote?.hasChanges || shortfallPaise > 0)}
          onClick={() => navigate('/checkout')}
        >
          {t('cart.proceedCheckout')}
        </Button>
      </Card>
    </div>
  );
}
