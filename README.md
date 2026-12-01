# Nearbite

Hyperlocal food delivery platform MVP designed for low-bandwidth networks, budget Android phones, and Tamil + English bilingual UX.

## Tech Stack
- **Backend**: Java 21, Spring Boot 3, Maven, Spring Data JPA, Spring Security, Spring WebSocket (STOMP), Flyway, PostgreSQL 16, Redis 7, springdoc-openapi
- **Frontend**: React 18, Vite, TypeScript, Tailwind CSS, Radix UI, TanStack Query, Zustand, react-i18next, Lucide icons, Motion (`LazyMotion`), Leaflet

## Prerequisites
- Java 21+
- Node.js 20+ & npm
- Docker & Docker Compose (for PostgreSQL 16 & Redis 7)

## Quick Start

1. **Copy environment variables**:
   ```bash
   cp .env.example .env
   ```

2. **Start PostgreSQL & Redis** (or the full stack):
   ```bash
   docker compose up -d postgres redis
   ```
   Or start Postgres, Redis, and the backend together:
   ```bash
   docker compose up --build
   ```

3. **Run the Backend locally** (from `backend/`):
   ```bash
   # Linux/macOS
   SPRING_PROFILES_ACTIVE=dev ./mvnw spring-boot:run
   ```
   ```powershell
   # Windows PowerShell
   $env:SPRING_PROFILES_ACTIVE="dev"; .\mvnw.cmd spring-boot:run
   ```
   - Health endpoint: `http://localhost:8080/api/v1/health`
   - Swagger UI: `http://localhost:8080/swagger-ui.html`

   ### Dev Seed Accounts (`dev` profile)
   When running with `SPRING_PROFILES_ACTIVE=dev`, [DevSeedDataRunner.java](backend/src/main/java/com/nearbite/common/seed/DevSeedDataRunner.java) (plus [AdminInitializer.java](backend/src/main/java/com/nearbite/common/seed/AdminInitializer.java)) seeds the following test accounts. Request an OTP on `/login` and copy the 6-digit code printed by `ConsoleSmsProvider` in the backend logs (`[DEV OTP] phone=... otp=...`):

   | Role | Phone Number | Name | Details / Approval Status |
   |---|---|---|---|
   | `ADMIN` | `+919999999999` | Nearbite Admin | Active (configured via `ADMIN_SEED_PHONE`) |
   | `CUSTOMER` | `+919000000101` | Karthik Sundaram | Language `ta`, saved Home address |
   | `CUSTOMER` | `+919000000102` | Priya Ramesh | Language `en`, saved Office address |
   | `HOTEL_OWNER` | `+919000000201` | Senthil Kumar | Annapoorna Mess & Tiffin (`APPROVED`, open) |
   | `HOTEL_OWNER` | `+919000000202` | Muthu Vel | Madurai Muniyandi Vilas (`APPROVED`, open) |
   | `HOTEL_OWNER` | `+919000000203` | Lakshmi Narayanan | Karpagam Bhavan Veg (`APPROVED`, open) |
   | `HOTEL_OWNER` | `+919000000204` | Arjun Pandian | Marina Grill & Shawarma (`PENDING`, closed) |
   | `DELIVERY_PARTNER` | `+919000000301` | Vignesh B | `BIKE` (`TN09AB1234`, `APPROVED`, online) |
   | `DELIVERY_PARTNER` | `+919000000302` | Surya M | `SCOOTER` (`TN09CD5678`, `PENDING`, offline) |

4. **Run the Frontend locally** (from `frontend/`):
   ```bash
   npm install
   npm run dev
   ```
   - App: `http://localhost:5173`
   - Design System Preview: `http://localhost:5173/design`

## Running Tests
- **Backend**:
  ```bash
  cd backend
  ./mvnw test
  ```
- **Frontend**:
  ```bash
  cd frontend
  npm test
  ```

## Documentation
- [Design System](docs/design-system.md)
- [Architecture Decisions](docs/decisions.md)
- [Paid & External Services](docs/paid-services.md)

## Persistence & Backups
Uploaded WebP images are stored outside the application JAR in `/app/uploads` (`LOCAL_STORAGE_DIR`), backed by the persistent Docker volume `nearbite_uploads` in [docker-compose.yml](docker-compose.yml).

- **Backup uploads volume**:
  ```bash
  docker run --rm -v nearbite_nearbite_uploads:/data -v $(pwd)/backups:/backup alpine tar czf /backup/nearbite-uploads-$(date +%F).tar.gz -C /data .
  ```
- **Backup PostgreSQL**:
  ```bash
  docker exec nearbite-postgres pg_dump -U nearbite nearbite > backups/nearbite-db-$(date +%F).sql
  ```
