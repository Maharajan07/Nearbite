# External & Paid Services Abstraction

Every paid or external integration in Nearbite sits behind a Spring interface with a zero-cost development default. Switching to a production provider requires only changing environment variables / Spring properties.

| Capability | Interface | Active Default (Dev / Free) | Production / Paid Option | Switch Property / Notes |
|---|---|---|---|---|
| **SMS / OTP** | `com.nearbite.auth.SmsProvider` | `ConsoleSmsProvider` (logs OTP in dev profile only) | `Msg91SmsProvider` (India DLT Flow API) | `nearbite.sms.provider=msg91` + `MSG91_AUTH_KEY`, `MSG91_TEMPLATE_ID`, `MSG91_SENDER_ID` (Implemented in Phase 1) |
| **Payments** | `com.nearbite.payment.PaymentGateway` | `CodGateway` (Cash on Delivery) | `RazorpayGateway` (server-side orders + webhook source of truth) | `payments.razorpay.enabled=true` + `RAZORPAY_KEY_ID`, `RAZORPAY_KEY_SECRET`, `RAZORPAY_WEBHOOK_SECRET` (Implemented in Phase 5) |
| **Push Notifications** | `com.nearbite.notification.PushNotifier` | `WebSocketPushNotifier` (STOMP + in-app audio/vibration) | `FcmPushNotifier` (Firebase Cloud Messaging) | `nearbite.push.fcm.enabled=true` + `FIREBASE_CREDENTIALS_JSON` (Implemented in Phase 4 / Phase 9) |
| **File Storage** | `com.nearbite.common.storage.FileStorage` | `LocalDiskFileStorage` (WebP 1280px, 320px thumb, tiny blur placeholder) | `CloudinaryFileStorage` | `nearbite.storage.provider=cloudinary` + `CLOUDINARY_URL` (Implemented in Phase 2) |
| **Maps & Tiles** | Frontend `env.mapTileUrl` | OpenStreetMap standard tiles (`tile.openstreetmap.org`) | MapTiler / Mapbox / self-hosted tile server | `VITE_MAP_TILE_URL` & `VITE_MAP_ATTRIBUTION` in frontend config |
| **Distance Queries** | `com.nearbite.common.distance.DistanceService` | `HaversineDistanceService` (pure Java/SQL math) | `PostGisDistanceService` (`ST_DWithin` / `ST_Distance`) | `nearbite.distance.provider=postgis` (when PostGIS extension is enabled) |
