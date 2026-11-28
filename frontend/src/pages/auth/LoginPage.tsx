import { ArrowLeft, KeyRound, Phone, ShieldCheck } from 'lucide-react';
import { useEffect, useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { BrandLogo, Button, Card, Chip, Input, toast } from '@/components/ui';
import { ApiClientError, requestOtp, verifyOtp } from '@/lib/api';
import { useAuthStore, type UserRole } from '@/stores/authStore';

export default function LoginPage() {
  const { t, i18n } = useTranslation();
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const setSession = useAuthStore((s) => s.setSession);

  const [step, setStep] = useState<'phone' | 'otp'>('phone');
  const [role, setRole] = useState<Exclude<UserRole, 'ADMIN'>>('CUSTOMER');
  const [phone, setPhone] = useState('');
  const [otp, setOtp] = useState('');
  const [name, setName] = useState('');
  const [showOnboarding, setShowOnboarding] = useState(false);
  const [hotelName, setHotelName] = useState('');
  const [hotelAddress, setHotelAddress] = useState('');
  const [vehicleType, setVehicleType] = useState('BIKE');
  const [vehicleNumber, setVehicleNumber] = useState('');
  const [cooldown, setCooldown] = useState(0);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (cooldown <= 0) return;
    const timer = window.setInterval(() => {
      setCooldown((prev) => (prev <= 1 ? 0 : prev - 1));
    }, 1000);
    return () => window.clearInterval(timer);
  }, [cooldown]);

  const handleRequestOtp = async (e?: FormEvent) => {
    e?.preventDefault();
    setError(null);
    setLoading(true);
    try {
      await requestOtp(phone);
      setStep('otp');
      setCooldown(30);
      toast({
        title: t('auth.otpSentTo', { phone }),
        tone: 'success',
      });
    } catch (err) {
      setError(err instanceof ApiClientError ? err.message : t('common.retry'));
    } finally {
      setLoading(false);
    }
  };

  const handleVerifyOtp = async (e: FormEvent) => {
    e.preventDefault();
    setError(null);
    setLoading(true);
    try {
      const res = await verifyOtp({
        phone,
        otp,
        role,
        language: i18n.language === 'en' ? 'en' : 'ta',
        ...(name.trim() ? { name: name.trim() } : {}),
        ...(role === 'HOTEL_OWNER' && showOnboarding
          ? { hotelName: hotelName.trim(), hotelAddress: hotelAddress.trim() }
          : {}),
        ...(role === 'DELIVERY_PARTNER' && showOnboarding
          ? { vehicleType: vehicleType.trim(), vehicleNumber: vehicleNumber.trim() }
          : {}),
      });

      setSession({
        accessToken: res.accessToken,
        refreshToken: res.refreshToken,
        user: res.user,
      });

      const nextPath = searchParams.get('next');
      if (nextPath && nextPath.startsWith('/')) {
        navigate(nextPath, { replace: true });
      } else if (res.user.role === 'ADMIN') {
        navigate('/admin', { replace: true });
      } else if (res.user.role === 'HOTEL_OWNER') {
        navigate('/hotel', { replace: true });
      } else if (res.user.role === 'DELIVERY_PARTNER') {
        navigate('/rider', { replace: true });
      } else {
        navigate('/', { replace: true });
      }
    } catch (err) {
      setError(err instanceof ApiClientError ? err.message : t('common.retry'));
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="mx-auto max-w-md py-4">
      <Card className="space-y-5 p-6">
        <div className="space-y-2 text-center">
          <div className="flex justify-center">
            <BrandLogo size="md" />
          </div>
          <h1 className="text-xl font-bold text-text">{t('auth.title')}</h1>
          <p className="text-sm text-text-muted">{t('auth.subtitle')}</p>
        </div>

        {step === 'phone' ? (
          <form onSubmit={handleRequestOtp} className="space-y-4">
            <div className="space-y-2">
              <span className="block text-xs font-semibold uppercase tracking-wide text-text-muted">
                {t('auth.accountTypeLabel')}
              </span>
              <div className="no-scrollbar flex gap-2 overflow-x-auto pb-1">
                <Chip active={role === 'CUSTOMER'} onClick={() => setRole('CUSTOMER')}>
                  {t('auth.roleCustomer')}
                </Chip>
                <Chip active={role === 'HOTEL_OWNER'} onClick={() => setRole('HOTEL_OWNER')}>
                  {t('auth.roleHotel')}
                </Chip>
                <Chip active={role === 'DELIVERY_PARTNER'} onClick={() => setRole('DELIVERY_PARTNER')}>
                  {t('auth.roleRider')}
                </Chip>
              </div>
            </div>

            <Input
              label={t('auth.phoneLabel')}
              placeholder={t('auth.phonePlaceholder')}
              hint={t('auth.phoneHint')}
              type="tel"
              inputMode="tel"
              autoComplete="tel"
              value={phone}
              onChange={(e) => setPhone(e.target.value)}
              leftIcon={<Phone className="h-4 w-4" />}
              required
            />

            {role !== 'CUSTOMER' && (
              <div className="rounded-control border border-border bg-surface-muted/60 p-3">
                <button
                  type="button"
                  onClick={() => setShowOnboarding((prev) => !prev)}
                  className="flex min-h-[36px] w-full items-center justify-between text-left text-xs font-semibold text-primary"
                >
                  <span>{t('auth.newUserToggle')}</span>
                  <span>{showOnboarding ? '−' : '+'}</span>
                </button>
                {showOnboarding && (
                  <div className="mt-3 space-y-3">
                    <Input
                      label={t('auth.nameLabel')}
                      placeholder={t('auth.namePlaceholder')}
                      value={name}
                      onChange={(e) => setName(e.target.value)}
                    />
                    {role === 'HOTEL_OWNER' && (
                      <>
                        <Input
                          label={t('auth.hotelNameLabel')}
                          placeholder={t('auth.hotelNamePlaceholder')}
                          value={hotelName}
                          onChange={(e) => setHotelName(e.target.value)}
                        />
                        <Input
                          label={t('auth.hotelAddressLabel')}
                          placeholder={t('auth.hotelAddressPlaceholder')}
                          value={hotelAddress}
                          onChange={(e) => setHotelAddress(e.target.value)}
                        />
                      </>
                    )}
                    {role === 'DELIVERY_PARTNER' && (
                      <>
                        <Input
                          label={t('auth.vehicleTypeLabel')}
                          value={vehicleType}
                          onChange={(e) => setVehicleType(e.target.value)}
                        />
                        <Input
                          label={t('auth.vehicleNumberLabel')}
                          placeholder={t('auth.vehicleNumberPlaceholder')}
                          value={vehicleNumber}
                          onChange={(e) => setVehicleNumber(e.target.value)}
                        />
                      </>
                    )}
                  </div>
                )}
              </div>
            )}

            {error && (
              <p role="alert" className="rounded-control bg-error-soft px-3 py-2 text-xs font-semibold text-error">
                {error}
              </p>
            )}

            <Button type="submit" fullWidth size="lg" loading={loading}>
              {t('auth.sendOtp')}
            </Button>
          </form>
        ) : (
          <form onSubmit={handleVerifyOtp} className="space-y-4">
            <div className="flex items-center justify-between rounded-control bg-surface-muted px-3 py-2 text-xs">
              <span className="font-medium text-text">{t('auth.otpSentTo', { phone })}</span>
              <button
                type="button"
                onClick={() => {
                  setStep('phone');
                  setOtp('');
                  setError(null);
                }}
                className="inline-flex min-h-[36px] items-center gap-1 font-semibold text-primary"
              >
                <ArrowLeft className="h-3.5 w-3.5" />
                {t('auth.changePhone')}
              </button>
            </div>

            <Input
              label={t('auth.otpLabel')}
              placeholder="123456"
              inputMode="numeric"
              autoComplete="one-time-code"
              maxLength={6}
              value={otp}
              onChange={(e) => setOtp(e.target.value.replace(/\D/g, '').slice(0, 6))}
              leftIcon={<KeyRound className="h-4 w-4" />}
              required
            />

            {error && (
              <p role="alert" className="rounded-control bg-error-soft px-3 py-2 text-xs font-semibold text-error">
                {error}
              </p>
            )}

            <Button type="submit" fullWidth size="lg" loading={loading} disabled={otp.length !== 6}>
              {t('auth.verifyAndContinue')}
            </Button>

            <div className="text-center">
              <Button
                type="button"
                variant="ghost"
                size="sm"
                disabled={cooldown > 0 || loading}
                onClick={() => void handleRequestOtp()}
              >
                {cooldown > 0
                  ? t('auth.resendIn', { seconds: cooldown })
                  : t('auth.resendOtp')}
              </Button>
            </div>
          </form>
        )}

        <div className="flex items-center justify-center gap-1.5 border-t border-border pt-3 text-xs text-text-muted">
          <ShieldCheck className="h-4 w-4 text-success" aria-hidden="true" />
          <span>{t('auth.securityFootnote')}</span>
        </div>
      </Card>
    </div>
  );
}
