import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  AlertTriangle,
  Banknote,
  CheckCircle2,
  MapPin,
  PlusCircle,
} from 'lucide-react';
import { useEffect, useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { useNavigate } from 'react-router-dom';
import { AddressPinPicker } from '@/components/map/AddressPinPicker';
import {
  Button,
  Card,
  EmptyState,
  Input,
  PriceTag,
  Skeleton,
  toast,
} from '@/components/ui';
import { useMotionPreference } from '@/hooks/useMotionPreference';
import {
  ApiClientError,
  createAddress,
  fetchAddresses,
  placeOrder,
  quoteOrder,
  type OrderQuoteResponse,
  type OrderResponse,
} from '@/lib/api';
import { cn } from '@/lib/cn';
import { formatPaise } from '@/lib/format';
import { useCartStore } from '@/stores/cartStore';

const DEFAULT_PIN = { lat: 13.0418, lng: 80.2341 };

export default function CheckoutPage() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const { shouldAnimate } = useMotionPreference();

  const vendorId = useCartStore((s) => s.vendorId);
  const vendorName = useCartStore((s) => s.vendorName);
  const hotelLat = useCartStore((s) => s.hotelLat);
  const hotelLng = useCartStore((s) => s.hotelLng);
  const items = useCartStore((s) => s.items);
  const idempotencyKey = useCartStore((s) => s.idempotencyKey);
  const applyQuoteUpdates = useCartStore((s) => s.applyQuoteUpdates);
  const clearCart = useCartStore((s) => s.clearCart);

  const [selectedAddressId, setSelectedAddressId] = useState<string | null>(null);
  const [useNewPin, setUseNewPin] = useState(false);
  const [label, setLabel] = useState('Home');
  const [landmarkText, setLandmarkText] = useState('');
  const [fullText, setFullText] = useState('');
  const [saveAddress, setSaveAddress] = useState(true);
  const [coords, setCoords] = useState<{ lat: number; lng: number }>(() => ({
    lat: hotelLat ?? DEFAULT_PIN.lat,
    lng: hotelLng ?? DEFAULT_PIN.lng,
  }));
  const [quoteConflict, setQuoteConflict] = useState<OrderQuoteResponse | null>(null);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);
  const [placedOrder, setPlacedOrder] = useState<OrderResponse | null>(null);

  const addressesQuery = useQuery({
    queryKey: ['addresses'],
    queryFn: fetchAddresses,
    staleTime: 60_000,
  });

  useEffect(() => {
    const list = addressesQuery.data;
    if (!list) return;
    if (list.length === 0) {
      setUseNewPin(true);
      return;
    }
    if (!selectedAddressId && !useNewPin) {
      const def = list.find((a) => a.isDefault) ?? list[0];
      setSelectedAddressId(def.id);
    }
  }, [addressesQuery.data, selectedAddressId, useNewPin]);

  const canQuoteNewPin = useNewPin && landmarkText.trim().length >= 3;
  const quoteEnabled = Boolean(
    vendorId &&
      items.length > 0 &&
      !placedOrder &&
      ((!useNewPin && selectedAddressId) || canQuoteNewPin),
  );

  const quoteQuery = useQuery({
    queryKey: [
      'checkout-quote',
      vendorId,
      useNewPin ? `${coords.lat},${coords.lng},${landmarkText}` : selectedAddressId,
      items.map((i) => `${i.menuItemId}:${i.quantity}:${i.pricePaise}`).join('|'),
    ],
    queryFn: () =>
      quoteOrder({
        vendorId: vendorId!,
        addressId: !useNewPin ? selectedAddressId : null,
        address: useNewPin
          ? {
              label: label.trim() || 'Home',
              lat: coords.lat,
              lng: coords.lng,
              landmarkText: landmarkText.trim(),
              fullText: fullText.trim() || null,
            }
          : null,
        items: items.map((i) => ({
          menuItemId: i.menuItemId,
          quantity: i.quantity,
          expectedUnitPricePaise: i.pricePaise,
        })),
      }),
    enabled: quoteEnabled,
    staleTime: 0,
  });

  const placeMutation = useMutation({
    mutationFn: async () => {
      if (!vendorId) throw new Error('Missing vendor');
      let resolvedAddressId = !useNewPin ? selectedAddressId : null;

      if (useNewPin && saveAddress) {
        const saved = await createAddress({
          label: label.trim() || 'Home',
          lat: coords.lat,
          lng: coords.lng,
          landmarkText: landmarkText.trim(),
          fullText: fullText.trim() || null,
          isDefault: true,
        });
        resolvedAddressId = saved.id;
        void queryClient.invalidateQueries({ queryKey: ['addresses'] });
      }

      return placeOrder(idempotencyKey, {
        vendorId,
        addressId: resolvedAddressId,
        address: resolvedAddressId
          ? null
          : {
              label: label.trim() || 'Home',
              lat: coords.lat,
              lng: coords.lng,
              landmarkText: landmarkText.trim(),
              fullText: fullText.trim() || null,
            },
        items: items.map((i) => ({
          menuItemId: i.menuItemId,
          quantity: i.quantity,
          expectedUnitPricePaise: i.pricePaise,
        })),
        paymentMethod: 'COD',
      });
    },
    onSuccess: (order) => {
      setErrorMessage(null);
      setQuoteConflict(null);
      clearCart();
      setPlacedOrder(order);
      void queryClient.invalidateQueries({ queryKey: ['orders'] });
    },
    onError: (err) => {
      if (err instanceof ApiClientError) {
        if (
          (err.code === 'PRICE_OR_AVAILABILITY_CHANGED' || err.code === 'HOTEL_CLOSED') &&
          err.details
        ) {
          const updatedQuote = err.details as unknown as OrderQuoteResponse;
          setQuoteConflict(updatedQuote);
          setErrorMessage(t('checkout.reviewPricesNotice'));
          return;
        }
        setErrorMessage(err.message);
      } else {
        setErrorMessage('Could not place order. Please try again.');
      }
    },
  });

  if (placedOrder) {
    return (
      <div className="mx-auto max-w-lg py-6">
        <Card className="space-y-5 text-center">
          <div className="mx-auto flex h-16 w-16 items-center justify-center rounded-full bg-success-soft text-success">
            {shouldAnimate ? (
              <svg
                viewBox="0 0 36 36"
                className="h-9 w-9"
                fill="none"
                stroke="currentColor"
                strokeWidth="3.2"
                strokeLinecap="round"
                strokeLinejoin="round"
                aria-hidden="true"
              >
                <path d="M8 18.5L14.5 25L28 11.5" className="animate-nb-check-draw" />
              </svg>
            ) : (
              <CheckCircle2 className="h-9 w-9" aria-hidden="true" />
            )}
          </div>

          <div className="space-y-1">
            <h1 className="text-2xl font-bold text-text">{t('checkout.confirmedTitle')}</h1>
            <p className="text-sm text-text-muted">
              {t('checkout.confirmedSubtitle', {
                orderNumber: placedOrder.orderNumber,
                hotel: placedOrder.vendorName,
              })}
            </p>
          </div>

          <div className="rounded-card border border-primary/25 bg-primary-soft p-4">
            <p className="text-xs font-bold uppercase tracking-wider text-primary">
              {t('checkout.deliveryCodeLabel')}
            </p>
            <p
              data-testid="delivery-code"
              className="mt-1 text-3xl font-extrabold tracking-[0.25em] text-text tabular-nums"
            >
              {placedOrder.deliveryCode}
            </p>
            <p className="mt-1 text-xs text-text-muted">{t('checkout.deliveryCodeHint')}</p>
          </div>

          <div className="rounded-control border border-border bg-bg p-3 text-left text-xs text-text-muted">
            <p className="font-bold text-text">{placedOrder.deliveryAddress.label}</p>
            <p>{placedOrder.deliveryAddress.landmarkText}</p>
            {placedOrder.deliveryAddress.fullText && (
              <p>{placedOrder.deliveryAddress.fullText}</p>
            )}
          </div>

          <div className="flex flex-col gap-2 sm:flex-row">
            <Button
              fullWidth
              onClick={() => navigate(`/orders/${placedOrder.id}`, { replace: true })}
            >
              {t('checkout.trackOrder')}
            </Button>
            <Button
              fullWidth
              variant="outline"
              onClick={() => navigate('/', { replace: true })}
            >
              {t('checkout.backHome')}
            </Button>
          </div>
        </Card>
      </div>
    );
  }

  if (items.length === 0 || !vendorId) {
    return (
      <EmptyState
        title={t('cart.emptyTitle')}
        description={t('cart.emptyDesc')}
        actionLabel={t('cart.browseHotels')}
        onAction={() => navigate('/')}
      />
    );
  }

  const activeQuote = quoteConflict ?? quoteQuery.data ?? null;
  const savedAddresses = addressesQuery.data ?? [];
  const addressReady = useNewPin ? landmarkText.trim().length >= 3 : Boolean(selectedAddressId);

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault();
    setErrorMessage(null);
    if (!addressReady) {
      toast({ title: t('checkout.landmarkField'), tone: 'warning' });
      return;
    }
    placeMutation.mutate();
  };

  return (
    <form onSubmit={handleSubmit} className="mx-auto max-w-2xl space-y-5">
      <div>
        <h1 className="text-2xl font-bold text-text">{t('checkout.title')}</h1>
        <p className="text-sm text-text-muted">{vendorName}</p>
      </div>

      {/* Delivery Address Section */}
      <Card className="space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <h2 className="inline-flex items-center gap-2 text-base font-bold text-text">
            <MapPin className="h-4 w-4 text-primary" aria-hidden="true" />
            <span>{t('checkout.deliveryAddress')}</span>
          </h2>
          {savedAddresses.length > 0 && (
            <Button
              type="button"
              variant="ghost"
              size="sm"
              leftIcon={<PlusCircle className="h-4 w-4" />}
              onClick={() => setUseNewPin((v) => !v)}
            >
              {useNewPin ? t('checkout.useSavedAddress') : t('checkout.addNewAddress')}
            </Button>
          )}
        </div>

        {addressesQuery.isLoading ? (
          <Skeleton className="h-24 w-full rounded-card" />
        ) : !useNewPin && savedAddresses.length > 0 ? (
          <div className="grid gap-2.5 sm:grid-cols-2">
            {savedAddresses.map((addr) => {
              const selected = selectedAddressId === addr.id;
              return (
                <button
                  key={addr.id}
                  type="button"
                  onClick={() => {
                    setSelectedAddressId(addr.id);
                    setErrorMessage(null);
                    setQuoteConflict(null);
                  }}
                  className={cn(
                    'min-h-[44px] rounded-card border p-3.5 text-left transition-colors',
                    selected
                      ? 'border-primary bg-primary-soft'
                      : 'border-border bg-bg hover:bg-surface-muted',
                  )}
                >
                  <p className="text-sm font-bold text-text">{addr.label}</p>
                  <p className="text-xs text-text-muted">{addr.landmarkText}</p>
                  {addr.fullText && (
                    <p className="mt-0.5 truncate text-[11px] text-text-subtle">{addr.fullText}</p>
                  )}
                </button>
              );
            })}
          </div>
        ) : (
          <div className="space-y-3">
            <AddressPinPicker
              lat={coords.lat}
              lng={coords.lng}
              onChange={(next) => {
                setCoords(next);
                setErrorMessage(null);
              }}
              hotelLat={hotelLat}
              hotelLng={hotelLng}
              hotelName={vendorName}
            />
            <div className="flex flex-wrap gap-2">
              {(['Home', 'Office', 'Other'] as const).map((preset) => (
                <button
                  key={preset}
                  type="button"
                  onClick={() => setLabel(preset)}
                  className={cn(
                    'min-h-[38px] rounded-full border px-3.5 text-xs font-semibold',
                    label === preset
                      ? 'border-primary bg-primary-soft text-primary'
                      : 'border-border bg-surface text-text-muted',
                  )}
                >
                  {t(`checkout.label${preset}`)}
                </button>
              ))}
            </div>
            <Input
              label={t('checkout.landmarkField')}
              placeholder={t('checkout.landmarkPlaceholder')}
              value={landmarkText}
              onChange={(e) => setLandmarkText(e.target.value)}
              required
              minLength={3}
              maxLength={255}
            />
            <Input
              label={t('checkout.fullAddressField')}
              placeholder={t('checkout.fullAddressPlaceholder')}
              value={fullText}
              onChange={(e) => setFullText(e.target.value)}
              maxLength={500}
            />
            <label className="inline-flex min-h-[44px] cursor-pointer items-center gap-2 text-xs font-medium text-text-muted">
              <input
                type="checkbox"
                checked={saveAddress}
                onChange={(e) => setSaveAddress(e.target.checked)}
                className="h-4 w-4 accent-primary"
              />
              <span>{t('checkout.saveAddressCheckbox')}</span>
            </label>
          </div>
        )}
      </Card>

      {/* Review / Validation Banners */}
      {activeQuote?.hasChanges && (
        <Card className="border-warning/40 bg-warning-soft space-y-3">
          <div className="flex items-start gap-2.5">
            <AlertTriangle className="h-5 w-5 shrink-0 text-warning" aria-hidden="true" />
            <div className="space-y-1 text-sm">
              <p className="font-bold text-text">{t('cart.priceReviewTitle')}</p>
              <p className="text-xs text-text-muted">{t('checkout.reviewPricesNotice')}</p>
            </div>
          </div>
          <Button
            type="button"
            size="sm"
            onClick={() => {
              applyQuoteUpdates(activeQuote);
              setQuoteConflict(null);
              setErrorMessage(null);
            }}
          >
            {t('cart.acceptUpdates')}
          </Button>
        </Card>
      )}

      {activeQuote && !activeQuote.withinRadius && (
        <Card className="border-error/40 bg-error-soft text-sm font-semibold text-error">
          {t('checkout.outsideRadius', {
            km: activeQuote.distanceKm.toFixed(1),
            maxKm: activeQuote.maxRadiusKm.toFixed(1),
          })}
        </Card>
      )}

      {activeQuote && !activeQuote.minOrderMet && (
        <Card className="border-warning/40 bg-warning-soft text-sm font-semibold text-text">
          {t('cart.minOrderShortfall', {
            amount: formatPaise(activeQuote.minOrderAmountPaise - activeQuote.subtotalPaise),
            minOrder: formatPaise(activeQuote.minOrderAmountPaise),
          })}
        </Card>
      )}

      {errorMessage && !activeQuote?.hasChanges && (
        <Card className="border-error/40 bg-error-soft text-sm font-semibold text-error">
          {errorMessage}
        </Card>
      )}

      {/* Payment Method (COD only in Phase 3) */}
      <Card className="flex items-start gap-3">
        <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-control bg-primary-soft text-primary">
          <Banknote className="h-5 w-5" aria-hidden="true" />
        </div>
        <div className="space-y-0.5">
          <p className="text-sm font-bold text-text">{t('checkout.paymentTitle')}</p>
          <p className="text-sm font-semibold text-primary">{t('checkout.codTitle')}</p>
          <p className="text-xs text-text-muted">{t('checkout.codDesc')}</p>
        </div>
      </Card>

      {/* Server-Computed Totals */}
      <Card className="space-y-2.5">
        {activeQuote ? (
          <>
            <div className="flex items-center justify-between text-xs text-text-muted">
              <span>{t('checkout.distanceFromHotel', { km: activeQuote.distanceKm.toFixed(1) })}</span>
            </div>
            <div className="flex items-center justify-between text-sm">
              <span className="text-text-muted">{t('cart.subtotal')}</span>
              <PriceTag paise={activeQuote.subtotalPaise} size="sm" />
            </div>
            <div className="flex items-center justify-between text-sm">
              <span className="text-text-muted">{t('cart.deliveryFee')}</span>
              <PriceTag paise={activeQuote.deliveryFeePaise} size="sm" />
            </div>
            <div className="border-t border-border pt-2 flex items-center justify-between">
              <span className="text-base font-bold text-text">{t('cart.total')}</span>
              <PriceTag paise={activeQuote.totalPaise} size="lg" />
            </div>
          </>
        ) : (
          <Skeleton className="h-20 w-full rounded-control" />
        )}

        <Button
          type="submit"
          fullWidth
          size="lg"
          loading={placeMutation.isPending}
          disabled={
            !addressReady ||
            Boolean(
              activeQuote &&
                (!activeQuote.hotelOpen ||
                  !activeQuote.withinRadius ||
                  !activeQuote.minOrderMet ||
                  activeQuote.hasChanges),
            )
          }
        >
          {placeMutation.isPending ? t('checkout.placingOrder') : t('checkout.placeOrder')}
        </Button>
      </Card>
    </form>
  );
}
