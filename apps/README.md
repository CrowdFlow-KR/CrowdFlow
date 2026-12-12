# CrowdFlow apps (web, desktop, mobile)

Three apps on one MVVM core. Requirements covered so far: RF-01, RF-03, RF-04, RF-05 (auth) and
RF-06, RF-08, RF-09, RF-10 (venue). Roles decide what each screen shows (ADR-10).

| Screen | Super Admin | Venue Administrator | Emergency Operator |
|---|---|---|---|
| Sign in / sign out, session kept after restart | yes | yes | yes |
| Venues: list, details, zones, exits, connections, route check | read and change | read and change | read |
| Users: create, change roles, disable | yes | no | no |

## Architecture (MVVM, ADR-11)

```
packages/core   Model      types, HttpClient (renews the token once on a 401), SessionService,
                           UserRepository, VenueRepository, permissions
                ViewModel  SessionViewModel, LoginViewModel, VenueListViewModel,
                           VenueDetailViewModel, UserAdminViewModel (state + commands, no React)
packages/ui     View (web) React DOM screens, shared by web and desktop
apps/web        React + Vite, served by Nginx    refresh token in localStorage
apps/desktop    Electron desktop app              refresh token encrypted with the OS keychain
apps/mobile     React Native (Expo), native views refresh token in Keychain / Keystore (expo-secure-store)
```

The view models are written once. Web and desktop render them with React DOM (`packages/ui`);
mobile renders the same view models with native React Native components (`apps/mobile/src/screens`).

### Desktop (Electron)

A desktop application, not a website in a window:
- native menu with shortcuts: `Ctrl+1` venues, `Ctrl+2` users, `Alt+←/→` back and forward, zoom, full screen;
- one instance only (a second launch focuses the open window), size and position remembered;
- UI bundled inside the app and served from `app://crowdflow` (allowed in CORS), `contextIsolation` and
  `sandbox` on, DevTools only in development builds, links to other sites open in the system browser;
- installer for Windows (NSIS), macOS (dmg) and Linux (AppImage) with electron-builder.

### Mobile (React Native)

Native screens (React Navigation native stack), light and dark themes, numeric keyboards on numeric
fields, confirmation dialog before deleting a venue. Android package `ec.edu.uce.crowdflow`.

## Backend URLs

| App | Variables | Local (docker compose) | AWS QA |
|---|---|---|---|
| web (dev) | `VITE_AUTH_URL`, `VITE_VENUE_URL` | `http://localhost:8081`, `:8082` (default) | API Gateway endpoint |
| web (image) | none | | same origin: the API Gateway serves the web and the API |
| desktop | `VITE_AUTH_URL`, `VITE_VENUE_URL` | default | API Gateway endpoint |
| mobile | `EXPO_PUBLIC_AUTH_URL`, `EXPO_PUBLIC_VENUE_URL` | `http://10.0.2.2:8081`, `:8082` (Android emulator) | API Gateway endpoint |

The API Gateway endpoint is `./tf.sh qa-1 output api_endpoint` (in `infra/terraform`); when only the
auth variable is set, venue uses the same URL. Copy `.env.example` to `.env` in the app folder.

## Commands (from the repository root)

```bash
pnpm install
pnpm dev:web                                   # http://localhost:5173
pnpm dev:desktop                               # builds and opens the Electron window
pnpm dev:mobile                                # Expo dev server: scan the QR with Expo Go, or press "a" for Android
pnpm --filter @crowdflow/desktop package       # installer in apps/desktop/release/
pnpm --filter @crowdflow/mobile android        # native Android build (needs Android Studio / SDK)
pnpm --filter @crowdflow/mobile build:web      # the native screens in a browser (react-native-web), quick check
pnpm --filter @crowdflow/desktop e2e           # opens the Electron app and tests it (Playwright)
pnpm ci                                        # typecheck + tests + build of every package
```

The web image (`apps/web/Dockerfile`, Nginx on port 8080 with `/healthz`) calls the API on its own
origin, because in AWS the same API Gateway serves the web (EC2 behind the ALB) and the services.
`infra/terraform/push-images.sh` builds and pushes it with the service images.

## Tests

| Package | What | Tool |
|---|---|---|
| `packages/core` | session, token renewal, every view model and its validation | Vitest (coverage ≥ 80%) |
| `packages/ui` | web screens with a fake backend: login, roles, venues, layout, users | Vitest + Testing Library (≥ 70%) |
| `apps/mobile` | native screens with the same fake backend, secure token storage | Jest (jest-expo) + RN Testing Library (≥ 70% lines) |
| `apps/mobile` build | the Android JavaScript bundle compiles (Metro + Hermes) | `expo export` |
| `apps/desktop` e2e | launches the real app: one window on `app://crowdflow`, no Node in the page, native menu, external links blocked; with `E2E_EMAIL`/`E2E_PASSWORD` and `VITE_AUTH_URL` it also signs in against a real backend | Playwright for Electron (local, needs a display) |

They run in CI (`ci.yml`, job "Frontend") on every pull request that touches `apps/` or `packages/`.

## Next

Heat map (RF-19), alerts over WebSocket (RF-27, RNF-03) with desktop and push notifications,
emergency mode (RF-25), floor plans (RF-07), browser end-to-end tests (Playwright).
