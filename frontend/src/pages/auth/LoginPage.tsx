import { ArrowLeft, KeyRound, Phone, ShieldCheck } from 'lucide-react';
import { useEffect, useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { BrandLogo, Button, Card, Input, toast } from '@/components/ui';
import { ApiClientError, requestOtp, verifyOtp } from '@/lib/api';
import { getPostLoginDestination } from '@/lib/authRedirect';
import { useAuthStore } from '@/stores/authStore';

export default function LoginPage() {
  const { t, i18n } = useTranslation();
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const setSession = useAuthStore((s) => s.setSession);

  const [step, setStep] = useState<'phone' | 'otp'>('phone');
  const [phone, setPhone] = useState('');
  const [otp, setOtp] = useState('');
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
        role: 'CUSTOMER',
        language: i18n.language === 'en' ? 'en' : 'ta',
      });

      setSession({
        accessToken: res.accessToken,
        refreshToken: res.refreshToken,
        user: res.user,
      });

      const dest = getPostLoginDestination(res.user.role, searchParams.get('next'));
      navigate(dest, { replace: true });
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
