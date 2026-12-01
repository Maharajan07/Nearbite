import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { MapPin, PlusCircle, Trash2 } from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { AddressPinPicker } from '@/components/map/AddressPinPicker';
import { Button, Card, Input, Skeleton, toast } from '@/components/ui';
import { ApiClientError, createAddress, deleteAddress, fetchAddresses } from '@/lib/api';
import { useAuthStore } from '@/stores/authStore';

export default function ProfilePage() {
  const { t } = useTranslation();
  const queryClient = useQueryClient();
  const user = useAuthStore((s) => s.user);

  const [adding, setAdding] = useState(false);
  const [label, setLabel] = useState('Home');
  const [landmarkText, setLandmarkText] = useState('');
  const [fullText, setFullText] = useState('');
  const [coords, setCoords] = useState({ lat: 13.0418, lng: 80.2341 });

  const addressesQuery = useQuery({
    queryKey: ['addresses'],
    queryFn: fetchAddresses,
    staleTime: 60_000,
  });

  const addMutation = useMutation({
    mutationFn: () =>
      createAddress({
        label: label.trim() || 'Home',
        lat: coords.lat,
        lng: coords.lng,
        landmarkText: landmarkText.trim(),
        fullText: fullText.trim() || null,
        isDefault: (addressesQuery.data?.length ?? 0) === 0,
      }),
    onSuccess: () => {
      setAdding(false);
      setLandmarkText('');
      setFullText('');
      void queryClient.invalidateQueries({ queryKey: ['addresses'] });
      toast({ title: t('profile.addressSaved'), tone: 'success' });
    },
    onError: (err) => {
      toast({
        title: err instanceof ApiClientError ? err.message : 'Could not save address',
        tone: 'error',
      });
    },
  });

  const deleteMutation = useMutation({
    mutationFn: (id: string) => deleteAddress(id),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['addresses'] });
      toast({ title: t('profile.addressDeleted') });
    },
  });

  const handleSave = (e: FormEvent) => {
    e.preventDefault();
    if (landmarkText.trim().length < 3) return;
    addMutation.mutate();
  };

  return (
    <div className="mx-auto max-w-2xl space-y-5">
      {user && (
        <Card className="space-y-1">
          <h1 className="text-xl font-bold text-text">{user.name}</h1>
          <p className="text-sm text-text-muted">{user.phone}</p>
        </Card>
      )}

      <Card className="space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <h2 className="inline-flex items-center gap-2 text-base font-bold text-text">
            <MapPin className="h-4 w-4 text-primary" aria-hidden="true" />
            <span>{t('profile.savedAddressesTitle')}</span>
          </h2>
          <Button
            size="sm"
            variant="secondary"
            leftIcon={<PlusCircle className="h-4 w-4" />}
            onClick={() => setAdding((v) => !v)}
          >
            {adding ? t('common.cancel') : t('profile.addAddress')}
          </Button>
        </div>

        {adding && (
          <form onSubmit={handleSave} className="space-y-3 rounded-card border border-border bg-bg p-4">
            <AddressPinPicker lat={coords.lat} lng={coords.lng} onChange={setCoords} />
            <Input
              label={t('checkout.labelField')}
              value={label}
              onChange={(e) => setLabel(e.target.value)}
              maxLength={50}
              required
            />
            <Input
              label={t('checkout.landmarkField')}
              placeholder={t('checkout.landmarkPlaceholder')}
              value={landmarkText}
              onChange={(e) => setLandmarkText(e.target.value)}
              minLength={3}
              maxLength={255}
              required
            />
            <Input
              label={t('checkout.fullAddressField')}
              placeholder={t('checkout.fullAddressPlaceholder')}
              value={fullText}
              onChange={(e) => setFullText(e.target.value)}
              maxLength={500}
            />
            <Button type="submit" loading={addMutation.isPending}>
              {t('common.save')}
            </Button>
          </form>
        )}

        {addressesQuery.isLoading ? (
          <Skeleton className="h-20 w-full rounded-card" />
        ) : (addressesQuery.data?.length ?? 0) === 0 ? (
          <p className="text-sm text-text-muted">{t('profile.noSavedAddresses')}</p>
        ) : (
          <div className="space-y-2.5">
            {addressesQuery.data?.map((addr) => (
              <div
                key={addr.id}
                className="flex items-start justify-between gap-3 rounded-card border border-border bg-bg p-3.5"
              >
                <div className="min-w-0 space-y-0.5">
                  <p className="text-sm font-bold text-text">{addr.label}</p>
                  <p className="text-xs text-text-muted">{addr.landmarkText}</p>
                  {addr.fullText && (
                    <p className="text-[11px] text-text-subtle">{addr.fullText}</p>
                  )}
                </div>
                <Button
                  size="sm"
                  variant="ghost"
                  aria-label={t('profile.deleteAddress')}
                  onClick={() => deleteMutation.mutate(addr.id)}
                  leftIcon={<Trash2 className="h-4 w-4 text-error" />}
                >
                  {t('profile.deleteAddress')}
                </Button>
              </div>
            ))}
          </div>
        )}
      </Card>
    </div>
  );
}
