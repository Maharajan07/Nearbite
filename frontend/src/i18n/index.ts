import i18n from 'i18next';
import { initReactI18next } from 'react-i18next';
import { en } from './locales/en';
import { ta } from './locales/ta';

const LANGUAGE_KEY = 'nearbite.language';

export type AppLanguage = 'ta' | 'en';

export function getSavedLanguage(): AppLanguage | null {
  try {
    const saved = localStorage.getItem(LANGUAGE_KEY);
    if (saved === 'ta' || saved === 'en') {
      return saved;
    }
  } catch {
    // Ignore storage access errors
  }
  return null;
}

export function setAppLanguage(lang: AppLanguage): void {
  try {
    localStorage.setItem(LANGUAGE_KEY, lang);
  } catch {
    // Ignore storage access errors
  }
  document.documentElement.lang = lang;
  void i18n.changeLanguage(lang);
}

const initialLanguage: AppLanguage = getSavedLanguage() ?? 'ta';
document.documentElement.lang = initialLanguage;

void i18n.use(initReactI18next).init({
  resources: {
    en: { translation: en },
    ta: { translation: ta },
  },
  lng: initialLanguage,
  fallbackLng: 'en',
  interpolation: {
    escapeValue: false,
  },
});

export default i18n;
