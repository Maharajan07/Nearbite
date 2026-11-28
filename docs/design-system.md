# Nearbite Design System

## 1. Visual Language & Principles
- **Tone**: Warm, trustworthy, hyperlocal, fast. Built for thumb-first use on 360px budget Android devices while scaling cleanly to tablet and desktop.
- **Brand Isolation**: Brand name, Tamil name, tagline, palette values, and logo paths live exclusively in `frontend/src/config/brand.ts`.

## 2. Color Tokens (CSS Variables + Tailwind)
| Token | Light Mode | Dark Mode | Usage |
|---|---|---|---|
| `--nb-primary` | `#E84C22` | `#FF6B42` | Primary CTAs, active tabs, badges (WCAG AA with white/dark text) |
| `--nb-primary-hover` | `#CF3E16` | `#FF815E` | Hover/pressed primary states |
| `--nb-primary-soft` | `#FFF0EB` | `#2E1913` | Soft promo surfaces, selected chips |
| `--nb-bg` | `#FAF8F5` | `#121110` | App canvas (warm off-white / deep warm charcoal) |
| `--nb-surface` | `#FFFFFF` | `#1C1A18` | Cards, sheets, modals |
| `--nb-surface-muted` | `#F3EFEA` | `#262320` | Skeletons, inputs, secondary containers |
| `--nb-text` | `#181615` | `#F7F5F2` | Primary copy |
| `--nb-text-muted` | `#5E5852` | `#ABA39B` | Captions, metadata, distances |
| `--nb-border` | `#E7E1DA` | `#2F2B27` | Subtle 1px dividers |
| `--nb-success` | `#15803D` | `#22C55E` | Open status, Veg dot, Delivered |
| `--nb-warning` | `#B45309` | `#F59E0B` | Preparing, Pending approval |
| `--nb-error` | `#B91C1C` | `#EF4444` | Closed, Rejected, Validation errors |

## 3. Typography
- **Latin**: `Inter` (self-hosted, `font-display: swap`).
- **Tamil**: `Noto Sans Tamil` (self-hosted, `font-display: swap`), with comfortable line-height (`1.45`–`1.6`) to prevent Tamil vowel-sign clipping.
- **Scale**:
  - `display`: `1.75rem` (28px) / `line-height: 1.25` / weight `700`
  - `title`: `1.25rem` (20px) / `line-height: 1.35` / weight `700`
  - `subtitle`: `1rem` (16px) / `line-height: 1.45` / weight `600`
  - `body`: `0.9375rem` (15px) / `line-height: 1.55` / weight `400`
  - `caption`: `0.75rem` (12px) / `line-height: 1.45` / weight `500`

## 4. Shape, Elevation, Spacing & Z-Index
- **Radii**: Cards `16px` (`--nb-radius-card`) to `20px` (`--nb-radius-sheet`), Inputs/Buttons `12px` (`--nb-radius-control`), Chips/Pills `9999px`.
- **Shadows**: Soft warm-tinted layered shadows (`--nb-shadow-card`, `--nb-shadow-float`, `--nb-shadow-sheet`).
- **Touch Targets**: All interactive controls enforce minimum `44px × 44px` hit areas.
- **Z-Index Scale**: `sticky: 20`, `nav: 30`, `floatingCart: 35`, `backdrop: 40`, `sheet/modal: 50`, `toast: 60`, `offlineBanner: 70`.

## 5. Motion & Low-End Device Adaptation
- Only `transform` and `opacity` are animated (60fps target, no layout thrashing).
- `useMotionPreference()` evaluates:
  1. `prefers-reduced-motion: reduce` -> `'none'`
  2. `navigator.connection?.saveData === true` -> `'reduced'`
  3. `navigator.deviceMemory <= 2` or `navigator.hardwareConcurrency <= 4` -> `'reduced'`
  4. Otherwise -> `'full'`
- Page transitions use the View Transitions API when available, falling back to quick CSS opacity/transform transitions.

## 6. Core Component Library (`src/components/ui/`)
Previewed interactively at `/design`:
- `Button`, `Card`, `Chip`, `Tabs`, `Sheet` (mobile bottom sheet / desktop modal), `Modal`, `Toast` (stacked + Undo), `Skeleton`, `Stepper`, `Switch`, `Input`, `EmptyState`, `Rating`, `PriceTag`, `BrandLogo`, `BrandLoader`, `OfflineBanner`, `LanguageSwitcher`, `ThemeToggle`.
