# CrowdFlow apps (web, desktop, mobile)

One React UI, three platforms. Requirements covered so far: RF-01, RF-03, RF-04, RF-05 (auth) and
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
packages/ui     View       React screens; useViewModel() subscribes a view to its view model
apps/web        Vite                 refresh token in localStorage
apps/desktop    Electron             refresh token encrypted with the OS keychain (safeStorage)
apps/mobile     Capacitor (Android)  refresh token in Capacitor Preferences
```

Each app only calls `createServices({ authUrl, venueUrl, tokenStorage })` and renders `<CrowdFlowApp>`.

## Backend URLs

| Where | `VITE_AUTH_URL` | `VITE_VENUE_URL` |
|---|---|---|
| Local (docker compose) | `http://localhost:8081` | `http://localhost:8082` |
| AWS QA | API Gateway endpoint (`./tf.sh qa-1 output api_endpoint`) | same as auth |
| Android emulator, local backend | `http://10.0.2.2:8081` | `http://10.0.2.2:8082` |

Copy `.env.example` to `.env` in the app folder, or set the variables when building.
The origins of the three apps are in the CORS allow list of auth and venue
(`http://localhost:5173`, `:4173`, `app://crowdflow`, `https://localhost`, `capacitor://localhost`).

## Commands (from the repository root)

```bash
pnpm install
pnpm dev:web                                    # http://localhost:5173
pnpm dev:desktop                                # builds and opens the Electron window
pnpm --filter @crowdflow/mobile android:add     # once: creates apps/mobile/android (git-ignored)
pnpm --filter @crowdflow/mobile android:sync    # build + copy into the Android project
pnpm --filter @crowdflow/mobile android:open    # open in Android Studio to run or build the APK
pnpm ci                                         # typecheck + tests + build of every package
```

The web image (`apps/web/Dockerfile`, Nginx on port 8080 with `/healthz`) calls the API on its own
origin, because in AWS the same API Gateway serves the web (EC2 behind the ALB) and the services.
`infra/terraform/push-images.sh` builds and pushes it with the service images.

## Tests

| Package | What | Tool |
|---|---|---|
| `packages/core` | session, token renewal, every view model and its validation | Vitest (coverage ≥ 80%) |
| `packages/ui` | screens rendered with a fake backend: login, roles, venues, layout, users | Vitest + Testing Library (≥ 70%) |

They run in CI (`ci.yml`, job "Frontend") on every pull request that touches `apps/` or `packages/`.

## Next

Heat map (RF-19), alerts over WebSocket (RF-27, RNF-03), emergency mode (RF-25), floor plans (RF-07),
packaging the desktop app (electron-builder) and browser end-to-end tests (Playwright).
