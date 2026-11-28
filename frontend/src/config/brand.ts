export const brand = {
  name: 'Nearbite',
  tamilName: 'நியர்பைட்',
  tagline: {
    en: 'Fresh local food, delivered fast',
    ta: 'உங்கள் அருகிலுள்ள சூடான உணவு, உடனடி டெலிவரி',
  },
  logo: {
    svgPath: '/logo.svg',
    faviconPath: '/favicon.svg',
  },
  colors: {
    light: {
      primary: '#E84C22',
      primaryHover: '#CF3E16',
      primarySoft: '#FFF0EB',
      primaryForeground: '#FFFFFF',
    },
    dark: {
      primary: '#FF6B42',
      primaryHover: '#FF815E',
      primarySoft: '#2E1913',
      primaryForeground: '#121110',
    },
  },
  support: {
    phone: '+91 99999 99999',
    email: 'support@nearbite.local',
  },
} as const;

export type BrandConfig = typeof brand;
