# Architecture & Engineering Decisions

This document records non-obvious architectural, data, and UX decisions for Nearbite.

## 1. Generic `vendors` Table with `vendor_type`
- **Decision**: Model restaurants ("Hotels") in the `vendors` table with a `vendor_type` column (`FOOD`, `GROCERY`, `PHARMACY`, `PARCEL`), keeping only `FOOD` active and visible in the UI for the MVP.
- **Why**: Expanding later to hyperlocal grocery, pharmacy, or parcel delivery requires zero breaking schema migrations on core tables (`orders`, `menu_categories`, `menu_items`, `reviews`), while keeping all Phase 0–8 product copy and UX 100% focused on food delivery.

## 2. All Money Stored as Integer Paise
- **Decision**: Every monetary column (`price_paise`, `subtotal_paise`, `delivery_fee_paise`, `total_paise`, `amount_paise`, `earnings_paise`, `min_order_amount_paise`, `base_fee_paise`, `per_km_fee_paise`) is stored as `BIGINT` / `INTEGER` in paise (1 INR = 100 paise).
- **Why**: Eliminates floating-point rounding errors across price snapshots, percentage commissions, GST/fee math, and payment gateway reconciliation (Razorpay also uses paise natively).

## 3. `DistanceService` Interface (Haversine Default, PostGIS Optional)
- **Decision**: Place all distance calculations and radius filtering behind `com.nearbite.common.distance.DistanceService`, with `HaversineDistanceService` active by default.
- **Why**: Works identically on stock PostgreSQL 16 (and in-memory unit tests) without requiring PostGIS extensions on every local developer machine or managed Postgres tier, while allowing a PostGIS spatial-index implementation (`ST_DWithin`) to be swapped in via configuration if vendor count scales into the tens of thousands.

## 4. Abstracted External Providers with Free Dev Defaults
- **Decision**: Abstract `SmsProvider`, `PaymentGateway`, `PushNotifier`, and `FileStorage` behind Spring interfaces selected via configuration properties/profiles.
- **Why**: Enables full end-to-end development, automated tests, and demos at zero external API cost while keeping production integrations (`Msg91SmsProvider`, `RazorpayGateway`, `FcmPushNotifier`, `CloudinaryFileStorage`) isolated and swappable without touching business logic.

## 5. Self-Hosted Fonts & Budget-Android Performance Budget
- **Decision**: Bundle `@fontsource/inter` and `@fontsource/noto-sans-tamil` directly with `font-display: swap`, use CSS variables + Tailwind tokens, and lazy-load `framer-motion` (`LazyMotion` + `domAnimation`) only when `useMotionPreference` enables full motion.
- **Why**: Eliminates third-party font DNS/TLS round-trips on Slow 4G networks, guarantees crisp Tamil rendering offline, and keeps the customer entry route well below the 200 KB gzipped JS budget.

## 6. Central Brand Configuration
- **Decision**: Store brand name, Tamil name, tagline, palette tokens, and logo/favicon paths in `frontend/src/config/brand.ts` and `backend/src/main/resources/application.yml` (`nearbite.brand.*`).
- **Why**: White-labeling or rebranding requires editing a single configuration source instead of hunting through components and templates.

## 7. No Lombok in Java Entities/DTOs
- **Decision**: Use standard Java 21 `record` types for DTOs/configs and explicit getters/setters on JPA entities instead of Lombok annotation processing.
- **Why**: Ensures clean compilation across both Java 21 LTS and newer local JDKs (e.g., JDK 24) without annotation-processor toolchain friction.

## 8. OTP Security, Refresh-Token Reuse Detection & Prod Log Hygiene (Phase 1)
- **Decision**: Hash OTPs in Redis (`SHA-256(phone:otp)`) with 5-minute TTL, max 3 verification attempts, and per-phone + per-IP rate limits; store refresh tokens as SHA-256 hashes with a `family_id`, and configure `@Transactional(noRollbackFor = ApiException.class)` on rotation.
- **Why**: If a previously rotated refresh token is replayed, `RefreshTokenService.rotate()` revokes the entire `family_id` and throws `401 TOKEN_REUSE_DETECTED`. Without `noRollbackFor = ApiException.class`, Spring would roll back the revocation update on exception throw.
- **Sliding 30-day Session & Client Token Storage**: Refresh rotation extends `expires_at = now + 30 days` on every refresh. On the frontend, the 15-minute `accessToken` is kept in memory (Zustand) while `refreshToken` + non-sensitive `user` profile metadata are persisted in `localStorage` (`nearbite.auth`), with silent startup refresh before treating the user as signed out. Trade-off vs `httpOnly` cookie: `localStorage` enables Capacitor Android WebViews and cross-origin dev ports to share one JSON auth contract, while strict CSP/XSS sanitization protects against script injection; moving the refresh token to an `httpOnly; Secure; SameSite=Lax` cookie for web is a localized Phase 8 hardening option.
- **Prod Log Safety**: `ConsoleSmsProvider` checks `Environment.acceptsProfiles(Profiles.of("prod"))` to suppress OTP logging, `JwtAuthenticationFilter` never logs raw bearer tokens, and `application-prod.yml` disables Swagger UI and verbose security/auth logging.
- **Seed Isolation**: `AdminInitializer` idempotently ensures the single `ADMIN` from env vars across environments, while `DevSeedDataRunner` is strictly annotated with `@Profile("dev")` so sample hotels, menus, riders, and customers are never inserted in test or production environments.

## 9. Future: Google Sign-In
- **Planned Approach**: Keep user identity keyed by internal UUID `users.id` rather than treating phone number as the sole credential (`SmsProvider` remains abstracted behind its interface). When Google sign-in is added after the core ordering flow:
  1. Verify Google OAuth2/OIDC ID tokens server-side against Google's JWKS/audience (never trust client-decoded profiles).
  2. Add an `auth_identities(id, user_id, provider, provider_subject, email, verified, created_at, updated_at)` table in a new Flyway migration linking external providers to `users.id`.
  3. Require a verified mobile phone number (via OTP) before a user can place their first order so delivery riders and hotels always have a reachable contact number.

## 10. Order Pricing Snapshots, Delivery Fee Rounding & Idempotency (Phase 3)
- **Server-Side Pricing & Snapshots**: Client cart totals and item prices are treated purely as display/stale-detection hints (`expectedUnitPricePaise`). At quote and placement time, `OrderService` queries authoritative `menu_items`, `vendors`, and `app_settings` rows in PostgreSQL, returning `409 PRICE_OR_AVAILABILITY_CHANGED` with updated `OrderQuoteResponse` details if any price/stock drifted, and persisting `name_snapshot` + `unit_price_paise_snapshot` + `delivery_address_snapshot` (JSONB) on order creation.
- **Delivery Fee Formula**: Straight-line Haversine distance from the hotel to the delivery pin is rounded to `0.1 km` (`Math.round(distKm * 10.0) / 10.0`) and compared against `delivery_radius_km` (from the hotel, not the city center). Fee is `delivery_base_fee_paise` up to `delivery_free_distance_km`, plus `Math.round((distanceKm - delivery_free_distance_km) * delivery_per_km_fee_paise)` beyond it, stored in integer paise.
- **Idempotency**: `orders.idempotency_key` carries a `UNIQUE` constraint; concurrent placement requests with the same `Idempotency-Key` race inside `TransactionTemplate`, with the losing thread catching `DataIntegrityViolationException` outside the rolled-back transaction and returning the winning committed order.

## 11. Realtime WebSocket Security, Rider Dispatch & Idempotent Timeouts (Phase 4)
- **STOMP Security & Token Expiry**: WebSocket `/ws` authenticates the Bearer JWT on STOMP `CONNECT` and records `jwtExp` in session attributes. Every `SUBSCRIBE` and `SEND` validates both non-expired JWT and strict resource ownership (customers only their own orders/queues, hotels only their vendor orders, riders only their own partner offers/deliveries, admins all). Frontend STOMP client calls `refreshSessionSilently()` on connect/reconnect and falls back to 10-second polling when disconnected.
- **`AFTER_COMMIT` Event Fan-Out**: `OrderRealtimeNotifier` uses `@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)` so WebSocket subscribers never receive notifications before database rows commit.
- **First-Accept-Wins & Code Attempts**: Rider offer accept acquires `PESSIMISTIC_WRITE` (`SELECT ... FOR UPDATE`) on `deliveries`. Delivery code verification uses `@Transactional(noRollbackFor = ApiException.class)` so wrong attempts persist and trigger `DELIVERY_CODE_LOCKED` + an `AdminAlert` at 5 failures.
- **Batched Rider GPS & Timeouts**: Rider GPS batches validate coordinate bounds and speed jumps (`> 150 km/h` over `> 0.3 km`), persist to Redis (`rider:loc:order:{id}`, `TTL = 120s`) only while active, and are deleted upon completion. `OrderTimeoutScheduler` injects `Clock` and uses `admin_alerts(order_id, alert_type)` uniqueness + `OrderStateMachine` locks so repeated runs are idempotent.




