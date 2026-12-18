# Changelog — Velo (`com.mediaarchiver`)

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
- **Verification Pending**: Standalone release builds (`:app:bundlePlayRelease`, `:app:assembleFullRelease`) and physical-device release smoke testing remain pending.
