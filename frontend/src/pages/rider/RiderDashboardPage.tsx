import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  Bike,
  CheckCircle2,
  ExternalLink,
  MapPin,
  Navigation,
  PhoneCall,
} from 'lucide-react';
import { useEffect, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  Button,
  Card,
  EmptyState,
  Input,
  PriceTag,
  Skeleton,
  SlideConfirmButton,
  Switch,
  toast,
} from '@/components/ui';
import {
  acceptRiderOffer,
  ApiClientError,
  fetchRiderOffers,
  fetchRiderProfile,
  markRiderDelivered,
  markRiderPickedUp,
  toggleRiderOnline,
  uploadRiderLocationBatch,
} from '@/lib/api';
import { useStompRealtime } from '@/lib/ws';

const DEV_DEFAULT_COORDS = { lat: 13.0418, lng: 80.2341 };

export default function RiderDashboardPage() {
  const { t } = useTranslation();
  const queryClient = useQueryClient();
  const [wsConnected, setWsConnected] = useState(false);
  const [deliveryCode, setDeliveryCode] = useState('');
  const bufferedPointsRef = useRef<{ lat: number; lng: number; recordedAt: string }[]>([]);
  const latestGeoRef = useRef<{ lat: number; lng: number }>(DEV_DEFAULT_COORDS);

  const profileQuery = useQuery({
    queryKey: ['rider', 'me'],
    queryFn: fetchRiderProfile,
  });

  const profile = profileQuery.data;
  const activeDelivery = profile?.activeDelivery ?? null;

  const offersQuery = useQuery({
    queryKey: ['rider', 'offers'],
    queryFn: fetchRiderOffers,
    enabled: Boolean(profile?.online && !activeDelivery),
    refetchInterval: wsConnected ? false : 10_000,
  });

  const { connected } = useStompRealtime({
    enabled: Boolean(profile?.partnerId),
    topics: profile?.partnerId
      ? [
          {
            destination: `/topic/rider/${profile.partnerId}/offers`,
            onMessage: () => {
              void queryClient.invalidateQueries({ queryKey: ['rider', 'offers'] });
            },
          },
          {
            destination: `/topic/rider/${profile.partnerId}/deliveries`,
            onMessage: () => {
              void queryClient.invalidateQueries({ queryKey: ['rider', 'me'] });
              void queryClient.invalidateQueries({ queryKey: ['rider', 'offers'] });
            },
          },
        ]
      : [],
    onReconnect: () => {
      void queryClient.invalidateQueries({ queryKey: ['rider', 'me'] });
      void queryClient.invalidateQueries({ queryKey: ['rider', 'offers'] });
    },
  });

  useEffect(() => {
    setWsConnected(connected);
  }, [connected]);

  // 7-second batched GPS tracking strictly while a delivery is active
  useEffect(() => {
    if (
      !activeDelivery ||
      (activeDelivery.deliveryStatus !== 'ASSIGNED' && activeDelivery.deliveryStatus !== 'PICKED_UP')
    ) {
      bufferedPointsRef.current = [];
      return;
    }

    let watchId: number | null = null;
    if (typeof navigator !== 'undefined' && navigator.geolocation) {
      watchId = navigator.geolocation.watchPosition(
        (pos) => {
          const point = {
            lat: Number(pos.coords.latitude.toFixed(6)),
            lng: Number(pos.coords.longitude.toFixed(6)),
            recordedAt: new Date().toISOString(),
          };
          latestGeoRef.current = { lat: point.lat, lng: point.lng };
          bufferedPointsRef.current.push(point);
        },
        () => {
          // Fallback to hotel/center coords when GPS is unavailable in dev
        },
        { enableHighAccuracy: true, maximumAge: 5000 },
      );
    }

    const flushTimer = window.setInterval(() => {
      const batch =
        bufferedPointsRef.current.length > 0
          ? bufferedPointsRef.current.splice(0, 20)
          : [
              {
                lat: latestGeoRef.current.lat,
                lng: latestGeoRef.current.lng,
                recordedAt: new Date().toISOString(),
              },
            ];
      void uploadRiderLocationBatch(activeDelivery.orderId, batch).catch(() => {});
    }, 7000);

    return () => {
      if (watchId !== null && navigator.geolocation) {
        navigator.geolocation.clearWatch(watchId);
      }
      window.clearInterval(flushTimer);
    };
  }, [activeDelivery?.orderId, activeDelivery?.deliveryStatus]);

  const onlineMutation = useMutation({
    mutationFn: async (nextOnline: boolean) => {
      let coords = DEV_DEFAULT_COORDS;
      if (nextOnline && typeof navigator !== 'undefined' && navigator.geolocation) {
        coords = await new Promise((resolve) => {
          navigator.geolocation.getCurrentPosition(
            (pos) => resolve({ lat: pos.coords.latitude, lng: pos.coords.longitude }),
            () => resolve(DEV_DEFAULT_COORDS),
            { timeout: 3000 },
          );
        });
        latestGeoRef.current = coords;
      }
      return toggleRiderOnline(nextOnline, nextOnline ? coords : undefined);
    },
    onSuccess: (updated) => {
      queryClient.setQueryData(['rider', 'me'], updated);
      void queryClient.invalidateQueries({ queryKey: ['rider', 'offers'] });
    },
    onError: (err) => {
      toast({
        title: err instanceof ApiClientError ? err.message : t('common.retry'),
        tone: 'error',
      });
    },
  });

  const acceptMutation = useMutation({
    mutationFn: (orderId: string) => acceptRiderOffer(orderId),
    onSuccess: (delivery) => {
      void queryClient.invalidateQueries({ queryKey: ['rider', 'me'] });
      void queryClient.invalidateQueries({ queryKey: ['rider', 'offers'] });
      toast({ title: `${delivery.orderNumber} assigned`, tone: 'success' });
    },
    onError: (err) => {
      void queryClient.invalidateQueries({ queryKey: ['rider', 'offers'] });
      toast({
        title: err instanceof ApiClientError ? err.message : 'Offer unavailable',
        tone: 'error',
      });
    },
  });

  const pickupMutation = useMutation({
    mutationFn: (orderId: string) => markRiderPickedUp(orderId),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['rider', 'me'] });
      toast({ title: t('orders.status.PICKED_UP'), tone: 'success' });
    },
    onError: (err) => {
      toast({
        title: err instanceof ApiClientError ? err.message : t('common.retry'),
        tone: 'error',
      });
    },
  });

  const deliverMutation = useMutation({
    mutationFn: ({ orderId, code }: { orderId: string; code: string }) =>
      markRiderDelivered(orderId, code),
    onSuccess: () => {
      setDeliveryCode('');
      void queryClient.invalidateQueries({ queryKey: ['rider', 'me'] });
      toast({ title: t('orders.status.DELIVERED'), tone: 'success' });
    },
    onError: (err) => {
      void queryClient.invalidateQueries({ queryKey: ['rider', 'me'] });
      toast({
        title: err instanceof ApiClientError ? err.message : t('common.retry'),
        tone: 'error',
      });
    },
  });

  if (profileQuery.isLoading || !profile) {
    return (
      <div className="space-y-4">
        <Skeleton className="h-24 w-full rounded-card" />
        <Skeleton className="h-44 w-full rounded-card" />
      </div>
    );
  }

  const offers = offersQuery.data ?? [];

  return (
    <div className="space-y-4">
      <div className="flex items-center gap-2">
        <Bike className="h-5 w-5 text-primary" aria-hidden="true" />
        <h1 className="text-2xl font-bold text-text">{t('roles.riderTitle')}</h1>
      </div>

      <Card className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <p className="text-base font-bold text-text">{profile.name}</p>
          <p className="text-xs text-text-muted">
            {profile.phone} · {profile.vehicleType} ({profile.vehicleNumber})
          </p>
        </div>
        <span className="inline-flex items-center gap-1 rounded-full bg-success-soft px-3 py-1 text-xs font-bold text-success">
          <CheckCircle2 className="h-3.5 w-3.5" aria-hidden="true" />
          {profile.status}
        </span>
      </Card>

      <Card>
        <Switch
          checked={profile.online}
          disabled={onlineMutation.isPending}
          onCheckedChange={(checked) => onlineMutation.mutate(checked)}
          label={t('riderFlow.onlineSwitch')}
          description={t('riderFlow.onlineHint')}
        />
      </Card>

      {activeDelivery ? (
        <div className="space-y-4">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <h2 className="text-lg font-bold text-text">
              {t('riderFlow.activeDeliveryTitle')} · {activeDelivery.orderNumber}
            </h2>
            <span className="inline-flex items-center gap-1 rounded-full bg-primary-soft px-3 py-1 text-xs font-semibold text-primary">
              <Navigation className="h-3.5 w-3.5" aria-hidden="true" />
              {t('riderFlow.gpsSharingActive')}
            </span>
          </div>

          {/* Pickup Details */}
          <Card className="space-y-3">
            <div className="flex items-start justify-between gap-2">
              <div>
                <p className="text-xs font-bold uppercase tracking-wider text-primary">
                  {t('riderFlow.pickupSection')}
                </p>
                <p className="text-base font-bold text-text">{activeDelivery.vendorName}</p>
                <p className="text-xs text-text-muted">{activeDelivery.hotelAddressText}</p>
              </div>
              <PriceTag paise={activeDelivery.earningsPaise} size="sm" />
            </div>
            <p className="text-xs text-text-muted">
              {activeDelivery.itemSummaries.join(' · ')}
            </p>
            <div className="flex flex-wrap gap-2">
              {activeDelivery.hotelPhone && (
                <a
                  href={`tel:${activeDelivery.hotelPhone}`}
                  className="inline-flex min-h-[44px] items-center gap-1.5 rounded-control border border-border px-3 text-xs font-semibold text-text hover:bg-surface-muted"
                >
                  <PhoneCall className="h-3.5 w-3.5 text-primary" aria-hidden="true" />
                  <span>{t('riderFlow.call')}</span>
                </a>
              )}
              <a
                href={`https://www.google.com/maps/search/?api=1&query=${activeDelivery.hotelLat},${activeDelivery.hotelLng}`}
                target="_blank"
                rel="noopener noreferrer"
                className="inline-flex min-h-[44px] items-center gap-1.5 rounded-control border border-border px-3 text-xs font-semibold text-primary hover:bg-surface-muted"
              >
                <ExternalLink className="h-3.5 w-3.5" aria-hidden="true" />
                <span>{t('riderFlow.openMaps')}</span>
              </a>
            </div>
          </Card>

          {/* Drop Details */}
          <Card className="space-y-3">
            <div>
              <p className="text-xs font-bold uppercase tracking-wider text-success">
                {t('riderFlow.dropSection')}
              </p>
              <p className="text-base font-bold text-text">{activeDelivery.customerName}</p>
              <p className="text-xs font-semibold text-text">
                {activeDelivery.deliveryAddress.label} · {activeDelivery.deliveryAddress.landmarkText}
              </p>
              {activeDelivery.deliveryAddress.fullText && (
                <p className="text-xs text-text-muted">{activeDelivery.deliveryAddress.fullText}</p>
              )}
            </div>
            <div className="flex flex-wrap items-center justify-between gap-2 rounded-control bg-bg p-2.5 text-xs">
              <span className="font-semibold text-text-muted">{t('riderFlow.collectCod')}</span>
              <PriceTag paise={activeDelivery.totalPaise} size="sm" />
            </div>
            <div className="flex flex-wrap gap-2">
              {activeDelivery.customerPhone && (
                <a
                  href={`tel:${activeDelivery.customerPhone}`}
                  className="inline-flex min-h-[44px] items-center gap-1.5 rounded-control border border-border px-3 text-xs font-semibold text-text hover:bg-surface-muted"
                >
                  <PhoneCall className="h-3.5 w-3.5 text-primary" aria-hidden="true" />
                  <span>{t('riderFlow.call')}</span>
                </a>
              )}
              <a
                href={`https://www.google.com/maps/search/?api=1&query=${activeDelivery.deliveryAddress.lat},${activeDelivery.deliveryAddress.lng}`}
                target="_blank"
                rel="noopener noreferrer"
                className="inline-flex min-h-[44px] items-center gap-1.5 rounded-control border border-border px-3 text-xs font-semibold text-primary hover:bg-surface-muted"
              >
                <ExternalLink className="h-3.5 w-3.5" aria-hidden="true" />
                <span>{t('riderFlow.openMaps')}</span>
              </a>
            </div>
          </Card>

          {activeDelivery.deliveryStatus === 'ASSIGNED' ? (
            <SlideConfirmButton
              label={t('riderFlow.slidePickup')}
              loading={pickupMutation.isPending}
              onConfirm={() => pickupMutation.mutate(activeDelivery.orderId)}
            />
          ) : (
            <Card className="space-y-3">
              {activeDelivery.deliveryCodeLocked && (
                <p className="rounded-control bg-error-soft p-3 text-xs font-semibold text-error">
                  {t('riderFlow.codeLocked')}
                </p>
              )}
              <Input
                label={t('riderFlow.enterDeliveryCode')}
                inputMode="numeric"
                maxLength={4}
                placeholder="1234"
                value={deliveryCode}
                onChange={(e) => setDeliveryCode(e.target.value.replace(/\D/g, '').slice(0, 4))}
                disabled={activeDelivery.deliveryCodeLocked}
              />
              <SlideConfirmButton
                tone="success"
                label={t('riderFlow.slideDeliver')}
                loading={deliverMutation.isPending}
                disabled={activeDelivery.deliveryCodeLocked || deliveryCode.length !== 4}
                onConfirm={() =>
                  deliverMutation.mutate({ orderId: activeDelivery.orderId, code: deliveryCode })
                }
              />
            </Card>
          )}
        </div>
      ) : (
        <div className="space-y-3">
          <h2 className="text-lg font-bold text-text">{t('riderFlow.offersTitle')}</h2>
          {offers.length === 0 ? (
            <EmptyState
              icon={<Bike className="h-7 w-7" />}
              title={t('riderFlow.offersTitle')}
              description={t('riderFlow.noOffers')}
            />
          ) : (
            offers.map((offer) => (
              <Card key={offer.orderId} className="space-y-3">
                <div className="flex items-start justify-between gap-2">
                  <div>
                    <p className="text-xs font-bold uppercase tracking-wider text-text-muted">
                      {offer.orderNumber} · {offer.itemCount} items
                    </p>
                    <p className="text-base font-bold text-text">{offer.vendorName}</p>
                    <p className="inline-flex items-center gap-1 text-xs text-text-muted">
                      <MapPin className="h-3.5 w-3.5 text-primary" aria-hidden="true" />
                      {offer.hotelAddressText} ({offer.hotelDistanceKm.toFixed(1)} km) → {offer.dropAreaLabel}
                    </p>
                  </div>
                  <PriceTag paise={offer.earningsPaise} size="md" />
                </div>
                <Button
                  fullWidth
                  loading={acceptMutation.isPending}
                  onClick={() => acceptMutation.mutate(offer.orderId)}
                >
                  {t('riderFlow.acceptOffer')}
                </Button>
              </Card>
            ))
          )}
        </div>
      )}
    </div>
  );
}
