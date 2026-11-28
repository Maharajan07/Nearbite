/** @type {import('tailwindcss').Config} */
export default {
  darkMode: 'class',
  content: ['./index.html', './src/**/*.{js,ts,jsx,tsx}'],
  theme: {
    extend: {
      colors: {
        primary: {
          DEFAULT: 'var(--nb-primary)',
          hover: 'var(--nb-primary-hover)',
          soft: 'var(--nb-primary-soft)',
          foreground: 'var(--nb-primary-foreground)',
        },
        bg: 'var(--nb-bg)',
        surface: {
          DEFAULT: 'var(--nb-surface)',
          muted: 'var(--nb-surface-muted)',
        },
        text: {
          DEFAULT: 'var(--nb-text)',
          muted: 'var(--nb-text-muted)',
        },
        border: 'var(--nb-border)',
        success: {
          DEFAULT: 'var(--nb-success)',
          soft: 'var(--nb-success-soft)',
        },
        warning: {
          DEFAULT: 'var(--nb-warning)',
          soft: 'var(--nb-warning-soft)',
        },
        error: {
          DEFAULT: 'var(--nb-error)',
          soft: 'var(--nb-error-soft)',
        },
      },
      fontFamily: {
        sans: ['"Inter"', '"Noto Sans Tamil"', 'system-ui', '-apple-system', 'sans-serif'],
      },
      borderRadius: {
        card: 'var(--nb-radius-card)',
        sheet: 'var(--nb-radius-sheet)',
        control: 'var(--nb-radius-control)',
      },
      boxShadow: {
        card: 'var(--nb-shadow-card)',
        float: 'var(--nb-shadow-float)',
        sheet: 'var(--nb-shadow-sheet)',
      },
      zIndex: {
        sticky: '20',
        nav: '30',
        cart: '35',
        backdrop: '40',
        sheet: '50',
        toast: '60',
        offline: '70',
      },
      transitionDuration: {
        fast: 'var(--nb-duration-fast)',
        normal: 'var(--nb-duration-normal)',
        slow: 'var(--nb-duration-slow)',
      },
      transitionTimingFunction: {
        spring: 'var(--nb-ease-spring)',
        standard: 'var(--nb-ease-standard)',
      },
    },
  },
  plugins: [],
};
