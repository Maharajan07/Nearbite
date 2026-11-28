import * as Dialog from '@radix-ui/react-dialog';
import { Globe } from 'lucide-react';
import { useState } from 'react';
import { useLocation } from 'react-router-dom';
import { BrandLogo, Button } from '@/components/ui';
import { getSavedLanguage, setAppLanguage, type AppLanguage } from '@/i18n';

export function FirstLaunchLanguageModal() {
  const location = useLocation();
  const [open, setOpen] = useState<boolean>(() => getSavedLanguage() === null);

  if (!open || location.pathname === '/design') {
    return null;
  }

  const pick = (lang: AppLanguage) => {
    setAppLanguage(lang);
    setOpen(false);
  };

  return (
    <Dialog.Root open={open}>
      <Dialog.Portal>
        <Dialog.Overlay className="fixed inset-0 z-backdrop bg-black/60 backdrop-blur-[3px]" />
        <Dialog.Content
          onEscapeKeyDown={(e) => e.preventDefault()}
          onPointerDownOutside={(e) => e.preventDefault()}
          className="fixed left-1/2 top-1/2 z-sheet w-[calc(100%-2rem)] max-w-md -translate-x-1/2 -translate-y-1/2 rounded-sheet border border-border bg-surface p-6 shadow-float focus:outline-none"
        >
          <div className="flex flex-col items-center text-center">
            <BrandLogo size="md" showName={false} />
            <div className="mt-3 inline-flex items-center gap-1.5 rounded-full bg-primary-soft px-3 py-1 text-xs font-semibold text-primary">
              <Globe className="h-3.5 w-3.5" aria-hidden="true" />
              <span>தமிழ் / English</span>
            </div>
            <Dialog.Title className="mt-3 text-xl font-bold text-text">
              உங்கள் மொழியைத் தேர்ந்தெடுக்கவும்
            </Dialog.Title>
            <p className="mt-0.5 text-base font-semibold text-text">
              Choose your language
            </p>
            <Dialog.Description className="mt-2 text-sm text-text-muted">
              எப்போது வேண்டுமானாலும் மாற்றலாம் · You can switch anytime
            </Dialog.Description>
          </div>

          <div className="mt-6 grid gap-3">
            <Button
              size="lg"
              fullWidth
              onClick={() => pick('ta')}
            >
              தமிழ் (Tamil) — தொடரவும்
            </Button>
            <Button
              size="lg"
              variant="outline"
              fullWidth
              onClick={() => pick('en')}
            >
              English — Continue
            </Button>
          </div>
        </Dialog.Content>
      </Dialog.Portal>
    </Dialog.Root>
  );
}
