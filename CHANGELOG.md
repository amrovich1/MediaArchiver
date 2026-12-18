# Changelog — Velo (`com.mediaarchiver`)

## Unreleased — Identity exactness pass
- Readex Pro headings/English + IBM Plex Sans Arabic body, corrected icon registry, settings live values + search auto-expand, distinct Premium status/redeem destinations, destructive-action confirmations, global-search dedupe/empty/keywords, player pause/seek labels, onboarding disabled reason, 48dp touch targets.

## v2.2.0 — Velo Identity Pack v4 Redesign & Owner Full Edition

### Identity, Motion & Navigation
- **Zero-Blue Interaction Policy**: Disabled Material blue ripples globally (`LocalRippleConfiguration = null`), replaced all custom `ripple(...)` calls with `veloPressScale` (`~0.97f`) and section-tinted calm press states; freezes cleanly under reduced/off motion.
- **Pure Gold Premium & V+Download Logo**: Implemented solid pure gold gradient (`#F6D365 → #D4A017 → #B8860B`, `#3A2A00` ink, `4.8s` cycle / `2.3s` directional sweep following LTR/RTL), richer two-tone V arrow + shaft + tray `VeloLogo`, and 6 Compose-backed `VeloAssetSlots`.
- **Launcher Icon Switcher (`activity-alias`)**: Added mutually exclusive `.LauncherTurquoise` and `.LauncherGold` manifest aliases controlled by `LauncherIconManager` (auto-reverts to Turquoise on Play if Pro expires).
- **5-Tab Section-Colored Dock**: Added `ToolsScreen` (Orange `#F97316`) alongside Home (Teal), Downloads (Blue w/ live badge), Library (Purple), and Settings (Slate w/ update dot) using `nav_tools` in EN+AR resources.
- **Clean Home & Conic Google Pill**: Rebuilt `CaptureScreen` header with `VeloBrandHeader` on start and unclipped rotating 4-color conic-ring `VeloGoogleRingPill` on the opposite side (trailing ringed Google mark mirroring RTL/LTR), accessible 48dp Paste button (empty-clipboard warning toast), hero teal gradient card; removed middle Google card and Recent Links card.
- **Folded Settings Overhaul**: Rewrote root `SettingsScreen` + `SettingsIdentityCards` with instant Sun/Moon toggle, non-sticky solid pure-gold single-line `"Velo Premium"` card (closed by default w/ peek strip), 7 folded color-coded groups, nested Advanced accordions with `(i)` info sheets, AR+EN search auto-expansion, Logo Color picker, Motion level (`FULL`/`REDUCED`/`OFF`), and Haptics toggle.

### Billing & Paywall
- **Full Owner Pro Default**: `app/src/full/.../FlavorBillingProvider.kt` now defaults to unlocked `OWNER_LIFETIME` (`isProActive = true`) while keeping offline ECDSA P-256 code redemption (Paste / Verify / Confirm). Play flavor remains strictly Play Billing 8.0 + Play Promo Codes.
- **Gold Paywall Redesign**: Rebuilt `ProPaywallSheet` with pure gold sweep header, `VeloAssetSlots.PremiumCrown`, green Free vs gold Premium feature comparison, and exact `19 / 49 / 299 / 599 EGP` pricing (Yearly highlighted Best Value).

### Cleanup & Verification Status (2026-12-18)
- **Audited**: Replaced stray hardcoded `Color(0xFF38BDF8)` audio bar color in `LibraryOrganizationSheets.kt` with `VeloDS.sections.browser.primary`; confirmed zero remaining `ripple(` calls in `ui/`; added `nav_tools` in EN/AR `strings.xml`; verified `app/proguard-rules.pro` includes `net.engio.mbassy.**` and `javax.el.**`.
- **Verified Locally**:
  - `:app:compilePlayDebugKotlin` — `BUILD SUCCESSFUL in 30s`
  - `:app:compileFullDebugKotlin` — `BUILD SUCCESSFUL in 26s`
  - `:app:testPlayDebugUnitTest` — `BUILD SUCCESSFUL in 31s`
  - `:app:testFullDebugUnitTest` — `BUILD SUCCESSFUL in 5s`
  - `:app:compilePlayReleaseKotlin` — `BUILD SUCCESSFUL in 32s`
- **Deferred to GitHub CI (`amrovich1/MediaArchiver`)**:
  - `:app:minifyPlayReleaseWithR8` (`RPC::DEADLINE_EXCEEDED` at 900s in container)
  - `:app:compileFullReleaseKotlin` (HTTP `503 URL_UNREACHABLE` in container)
  - Separate `:app:bundlePlayRelease` and `:app:assembleFullRelease` runs + physical-device R8/icon-switch smoke tests.

---

## v2.1.0 — Dual-Flavor Architecture, Velo Pro & Engine Upgrades

### Architecture & Compliance
- **Dual-Flavor Build (`play` & `full`)**: Separated Google Play–compliant direct/cloud/RSS/Torrent engine (`play`) from the unrestricted `yt-dlp` + `FFmpeg` + social extractor edition (`full`) behind `FlavorEngineProvider` and `FlavorBillingProvider`.
- **Android 16 (`targetSdk = 36`, `minSdk = 29`) & UIDT**: Added API 34+ `JobScheduler` User-Initiated Data Transfer (`TransferUidtJobService`) paired with `DownloadService` FGS fallback for API 29–33.
- **Baseline Profile & R8 Hardening**: Added `app/src/main/baseline-prof.txt` + `androidx.profileinstaller` and enabled R8 minification/resource shrinking with strict keep rules in `app/proguard-rules.pro`.
- **Tink AEAD Security & Network Hardening**: Migrated secure storage to Google Tink AEAD (`AES256_GCM` / StreamingAEAD), added `network_security_config.xml`, DoH selector (System/Cloudflare/Quad9), in-app Privacy Policy + Consent Gate, and Open-Source Licenses sheet.

### Monetization & Discount Codes
- **Velo Pro Plans**: Weekly (`19 EGP / 5 SAR / $0.79`), Monthly (`49 EGP / 12 SAR / $1.99` w/ 3-day Free Trial + 50% Launch Offer), Yearly (`299 EGP / 75 SAR / $11.99` w/ 3-day Free Trial), and Lifetime (`599 EGP / 149 SAR / $24.99`).
- **Two-Layer Code System**: Google Play Billing 8.0 + Play Console Promo Codes in `play`; offline ECDSA P-256 signed codes (`VELO1.<b64>.<sig>`) in `full` with companion CLI (`tools/generate_code.py`) and local WebCrypto generator (`tools/velo-code-generator.html`).

### Download Engine, Protocols & UX Upgrades
- **Direct & Protocol Enhancements**: Added `WorkStealingRangeCoordinator`, `GlobalSpeedLimiter`, `HostCircuitBreaker`, `DeviceMemoryProfiler`, experimental `NetworkBondingManager`, `SFTP` (`JSch`), `SMB` (`SMBJ`), `WebDAV` (`WebDavClient`), `Zip-Slip`-guarded archive unpacking, `ImageFormatConverter`, and `WebSnapshotSaver`.
- **Browser, Player & Power Studio**: Added in-app `BrowserAdBlockFilter` + floating Download All HUD, 5-band ExoPlayer Equalizer + SSDP DLNA Cast discovery, Media3 horizontal swipe-seek, Simple/Advanced Settings mode toggle, Sanitized Bug Report ZIP exporter, on-device Media3 Conversion Studio (`M4A` / `720p` / `480p`), Send-from-PC & offline QR LAN transfer server, Automation Recipes + WebDAV Auto-Sync Worker, and Decoy Vault PIN mode.

### Milestone & Verification Status
- **Steps 1–6 Completed**: Dual-flavor build & compliance, flavor engine/resolver separation, Pro billing & ECDSA P-256 signed codes, protocol/direct engine upgrades, UX/AdBlock/player tools, and Pro studio/LAN/automation/decoy vault features.
- **Step 7 Documentation Done**: Updated `README.md` (Play Console, SHA-1 OAuth, pricing, Baseline Profile, R8 keep rules & real-device test note) and `CHANGELOG.md`.
- **Verification Pending**: Separate GitHub CI release builds (`:app:bundlePlayRelease`, `:app:assembleFullRelease`) and physical-device release smoke testing remain pending.
