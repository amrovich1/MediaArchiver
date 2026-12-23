# Velo (`com.mediaarchiver`)

**Velo** is a dual-flavor Kotlin + Jetpack Compose Android download manager, protocol client, and media library built on a single codebase targeting **Android 10–16 (`minSdk = 29`, `compileSdk = 36`, `targetSdk = 36`)**.

---

## 1. Dual-Flavor Architecture (`play` vs `full`)

| Feature / Dependency | `play` Flavor (Google Play Store) | `full` Flavor (Unrestricted GitHub Release) |
| :--- | :--- | :--- |
| **App Identity & Package** | `Velo` (`com.mediaarchiver`) | `Velo` (`com.mediaarchiver`) |
| **Direct & Protocol Engines** | Multi-part HTTP/HTTPS (work-stealing + Range repair), FTP, SFTP (`JSch`), SMB (`SMBJ`), WebDAV, Torrent/Magnet (`libtorrent4j`), Kotlin parallel HLS/DASH + Media3 muxer | Everything in `play` + **`yt-dlp` (`0.18.1`) / Chaquopy Python + FFmpeg** |
| **Extractors & Resolvers** | Direct files, RSS/Podcasts, Cloud shares (Drive/Dropbox/OneDrive/MediaFire), open-licensed portals (`Archive.org`, `GitHub` Releases, `SourceForge`, `Unsplash`, `Flickr`, `Imgur`, `Giphy`, Creative Commons) | Everything in `play` + **Pinterest (6-stage + story/carousel + multi-quality), YouTube (PO Token, Visitor Data, client ladder), Instagram, TikTok, Facebook, X/Twitter, Reddit, Twitch, Vimeo, Bilibili, VK, Telegram** |
| **Pro Unlock & Billing** | **Google Play Billing 8.0** (`PendingPurchasesParams`, Subscriptions + One-time Lifetime INAPP + official Play Promo Code redemption) | **Owner Full Edition (`OWNER_LIFETIME` unlocked by default)** + Offline ECDSA P-256 Signed Entitlement Codes (`VELO1.<b64>.<sig>`, 1%–100% discount, custom days or Lifetime) |
| **Self-Updater** | Disabled (Play Store handles updates) | Enabled (checks `amrovich1/MediaArchiver` GitHub Releases) |
| **Ads** | **0 ads, 0 ad SDKs, 0 third-party analytics** | **0 ads, 0 ad SDKs, 0 third-party analytics** |

### Velo Identity Pack v4 (Both Flavors — Permanent 3D Standard)
- **Permanent 3D Mimo/Duolingo Rule (`VELO_DESIGN_SYSTEM.md`)**: **Every** button, action, tab, menu item, chip, checkbox, toggle, sheet, and interactive card uses shared DS 3D primitives (`VeloButton`, `VeloIconButton`, `VeloLayoutToggleButton`, `VeloGradientTileCard`, `VeloDropdownMenu`, `VeloCheckbox`) with vivid colored faces, thick darker bottom lips (`veloLipColor`), bouncy press-into-lip physics, gentle idle animations (`veloIdleBreath` / `veloIdleFloat`, honoring reduce-motion), Readex Pro / IBM Plex Sans Arabic / JetBrains Mono typography, and zero default flat Material controls.
- **Zero-Blue Interaction Feedback**: Global Material ripple disabled (`LocalRippleConfiguration = null`); all buttons, cards, chips, and tabs use calm scale (`~0.97f`) + section-tinted feedback and freeze when motion is reduced/off.
- **Pure Gold Premium & Richer V+Download Logo**: Pure gold gradient (`#F6D365 → #D4A017 → #B8860B`, dark `#3A2A00` ink, single `4.8s` cycle / `2.3s` directional sweep applied across unified Premium blocks as ONE sweep following LTR/RTL) and redesigned non-mirrored two-tone V arrow + shaft + tray logo.
- **Launcher Icon Color Switcher (`activity-alias`)**: Switch between **Turquoise** (`.LauncherTurquoise`) and **Gold** (`.LauncherGold`) inside Settings → Appearance & Language (unlocked for Pro / Full owner mode; auto-reverts to Turquoise on Play if Pro expires).
- **5-Tab Section-Colored Navigation**: Home (Teal `#00B8A9`), Downloads (Blue `#2F7CF6` w/ live count badge), Library (Purple `#7C5CFF`), Tools (Orange `#F97316`), Settings (Slate `#64748B` w/ subtle update dot).
- **Clean Home & Folded Settings**: Clean Capture screen with Velo logo on start and unclipped rotating 4-color conic-ring Google pill on the opposite side (trailing ringed Google mark mirroring LTR/RTL), accessible 48dp Paste button (warns when clipboard is empty), hero teal gradient card, no middle Google card, and no Recent Links card. Settings keeps all existing controls across 7 folded color-coded groups with instant Sun/Moon toggle, non-sticky solid pure-gold single-line `"Velo Premium"` card, nested Advanced accordions with `(i)` info sheets, and AR+EN search auto-expansion.
- **6 Named Asset Slots (`VeloAssetSlots`)**: Compose fallback animations for `DownloadProgress`, `SuccessCheck`, `EmptyLibrary`, `EmptyDownloads`, `PremiumCrown`, and `ErrorRetry` (static when reduce-motion is enabled).

### Generous Free Tier vs Velo Pro
- **Free Tier Forever (Ad-Free)**: Unlimited direct/RSS/Torrent downloads at full native speed, Media3 player (gestures, subtitles, speed control, PiP, sleep timer), collections/tags/library search, Google Drive manual JSON export/import, Dark/AMOLED/Light themes, and first automation rule.
- **Velo Pro**: Higher multi-connection segments & Wi-Fi + Cellular Network Bonding, Smart Queue & Charging/Delayed Scheduler, 5-band Equalizer & Cast/DLNA discovery, Browser AdBlock + Download All Page Media HUD, On-device Media3 Conversion Studio (M4A extract & 720p/480p compression), Send-from-PC & Offline QR LAN Share, Unlimited Automation Recipes + WebDAV Auto-Sync, Decoy Vault PIN + Tink Encrypted File Vault, and Gold Velo app & launcher icon.

---

## 2. Finalized Regional Pricing & Two-Layer Discount Codes

### Google Play Billing (`play` Flavor)

| Plan | Product ID | Billing Type | Egypt (EGP) | Saudi Arabia (SAR) | Global Ref (USD) | Trial & Launch Offer |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **Weekly** | `velo_pro_weekly` | Subscription (`P1W`) | **19 EGP** | 5 SAR | $0.79 | Standard weekly pass |
| **Monthly** | `velo_pro_monthly` | Subscription (`P1M`) | **49 EGP** | 12 SAR | $1.99 | **3-day Free Trial** + **50% Launch Offer** (1st month) |
| **Yearly** *(Best Value)* | `velo_pro_yearly` | Subscription (`P1Y`) | **299 EGP** | 75 SAR | $11.99 | **3-day Free Trial** (~49% savings vs Monthly) |
| **Lifetime** | `velo_pro_lifetime` | One-time `INAPP` | **599 EGP** | 149 SAR | $24.99 | **50% Launch Offer** supported (breaks even in ~2 yrs) |

### Two-Layer Discount & Entitlement Code Design
1. **Layer A (`play`)**: Google Play Payments Policy prohibits custom offline promo-code bypasses inside Play Store APKs. Discounts (1%–99% intro offers) are configured in Google Play Console Subscription Offers, and 100% promo unlocks use **Play Console Promo Codes** (up to Google's 500 codes/quarter quota for Lifetime `INAPP` or subscription trials) redeemed natively via Play Store.
2. **Layer B (`full`)**: Defaults to active **`OWNER_LIFETIME`** for the owner build while preserving offline ECDSA P-256 (`SHA256withECDSA`) signed codes (`VELO1.<b64url_json>.<b64url_der_sig>`) supporting any discount (`1..100%`), any duration (`days > 0` or `0` for **Lifetime**), optional redemption expiration (`exp`), and custom note (`note`), verified offline with Tink-encrypted anti-replay tracking.
   - **Rotate Production Keys Before Distribution** *(NEVER commit `tools/velo_private.pem`!)*:
     ```bash
     python3 tools/generate_code.py --keygen
     # Copy the printed SPKI Base64 into EntitlementCodeVerifier.DEFAULT_PUBLIC_KEY_SPKI_B64
     # Issue a signed Lifetime or 50% promo code:
     python3 tools/generate_code.py --priv tools/velo_private.pem --id VIP-2026-01 --pct 100 --days 0 --note "Owner VIP"
     ```
   - Or open `tools/velo-code-generator.html` locally in your browser (pure WebCrypto, zero server/upload).
   - **Technical Note on Multi-User Limits**: Without a central backend database, offline verification enforces single redemption *per device* (`VeloSecurePrefs`) and signature/expiry validity; global cross-device usage counters across strangers require an online backend.

---

## 3. Manual Setup Checklist for Amr (Play Console, SHA-1 & Google OAuth)

Complete these one-time manual steps in your Google Play Console and Google Cloud Console before uploading `Velo-play-release.aab` to Production:

### Step A — Google Play App Signing SHA-1 & Google Cloud OAuth
Velo's optional Google Drive `appDataFolder` sync and Credential Manager Sign-In require OAuth Client IDs bound to your actual signing certificates:
1. Extract your **Upload Keystore** SHA-1:
   ```bash
   keytool -list -v -keystore <your-upload-keystore.jks> -alias <KEY_ALIAS>
   ```
2. Open **Google Play Console -> App Integrity -> App Signing**, copy both the **App signing key certificate SHA-1** and the **Upload key certificate SHA-1**.
3. Open **Google Cloud Console -> APIs & Services -> Credentials** in your project:
   - Enable the **Google Drive API** and configure the **OAuth consent screen** (scopes: `openid`, `email`, `profile`, `https://www.googleapis.com/auth/drive.appdata`).
   - Create an **Android OAuth Client ID** for package `com.mediaarchiver` using the **Play App Signing SHA-1** (and a second Android OAuth Client ID for your Upload/CI SHA-1 for local release testing).
   - Create a **Web application OAuth Client ID** in the same Cloud project and save its Client ID as the GitHub repository secret **`GOOGLE_WEB_CLIENT_ID`**.

### Step B — Play Console Products, Offers & Promo Codes
1. Under **Monetize -> Products -> Subscriptions**, create:
   - `velo_pro_weekly` (base plan `P1W`: 19 EGP / 5 SAR / $0.79).
   - `velo_pro_monthly` (base plan `P1M`: 49 EGP / 12 SAR / $1.99) + **Offer**: 3-day Free Trial -> 50% off for 1 billing cycle (launch offer).
   - `velo_pro_yearly` (base plan `P1Y`: 299 EGP / 75 SAR / $11.99) + **Offer**: 3-day Free Trial.
2. Under **Monetize -> Products -> In-app products**, create:
   - `velo_pro_lifetime` (599 EGP / 149 SAR / $24.99; optionally run temporary sale pricing for 50% Launch Offer).
3. Under **Monetize -> Promo codes**, generate one-time-use promo codes as needed (subject to Google Play's quarterly promo-code limits).

### Step C — Data Safety, Foreground Service & Closed Testing
1. **Privacy Policy URL**: Host `app/src/main/assets/privacy.html` (or `docs/privacy.html`) over HTTPS (e.g., GitHub Pages on `amrovich1/MediaArchiver`) and paste that URL in **App content -> Privacy policy** and **Data safety**.
2. **Data Safety Form**:
   - Declare **Zero Ads** and **No data shared with third parties**.
   - Optional collected data: Google Account Email/ID (Account info — **Optional**, solely for Google Drive backup sync) and Purchase History (App functionality via Play Billing). All data is encrypted in transit (HTTPS) and the user can delete cloud backups directly inside Settings -> Google Drive Backup -> Delete Cloud Backup.
3. **Foreground Service (`dataSync` / `mediaPlayback`) & UIDT Declaration**:
   - When Play Console requests justification for `FOREGROUND_SERVICE_DATA_SYNC`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, and `RUN_USER_INITIATED_JOBS`: record a concise **25–30 second screencast** on a physical device showing: (1) adding a download link in Capture, (2) ongoing download progress in Queue + system notification with Pause/Cancel actions, (3) resuming transfer, and (4) background audio playback controls.
4. **Closed Testing Gate**: For new personal Play Developer accounts, run **Closed Testing with at least 12 opted-in testers for 14 continuous days** before applying for Production access.

---

## 4. Building, Testing, Baseline Profile & R8 Release Verification

### CI / Local Commands (Run Play & Full Separately)
```bash
# Run dual-flavor JVM + Robolectric unit tests (Play + Full separately)
./gradlew :app:testPlayDebugUnitTest --console=plain
./gradlew :app:testFullDebugUnitTest --console=plain

# Build Play Store release AAB (R8 minified + Baseline Profile compiled)
./gradlew :app:bundlePlayRelease --console=plain

# Build Full GitHub split APKs (R8 minified; arm64-v8a, armeabi-v7a, x86_64)
./gradlew :app:assembleFullRelease --console=plain
```

### Verification Status (2026-12-18)
- **Passed locally**:
  - `./gradlew :app:compilePlayDebugKotlin --console=plain` — `BUILD SUCCESSFUL in 30s`
  - `./gradlew :app:compileFullDebugKotlin --console=plain` — `BUILD SUCCESSFUL in 26s`
  - `./gradlew :app:testPlayDebugUnitTest --console=plain` — `BUILD SUCCESSFUL in 31s`
  - `./gradlew :app:testFullDebugUnitTest --console=plain` — `BUILD SUCCESSFUL in 5s`
  - `./gradlew :app:compilePlayReleaseKotlin --console=plain` — `BUILD SUCCESSFUL in 32s`
- **Deferred to GitHub CI (`amrovich1/MediaArchiver`)**:
  - `./gradlew :app:minifyPlayReleaseWithR8 --console=plain` — timed out in container (`RPC::DEADLINE_EXCEEDED` at 900s after `mergePlayReleaseJavaResource`).
  - `./gradlew :app:compileFullReleaseKotlin --console=plain` — container backend returned HTTP `503 URL_UNREACHABLE`.
  - `./gradlew :app:bundlePlayRelease --console=plain` and `./gradlew :app:assembleFullRelease --console=plain` — pending separate CI runs.

### R8 & Physical-Device Testing Note (Important)
- Release builds (`playRelease` and `fullRelease`) enable **R8 (`isMinifyEnabled = true`, `isShrinkResources = true`)** with strict rules in `app/proguard-rules.pro` covering `com.chaquo.**`, `com.yausername.**`, `org.libtorrent4j.**`, `net.engio.mbassy.**`, `javax.el.**`, Kotlinx Serialization, Room, Tink, CredentialManager, BillingClient 8, and Media3, plus `app/src/main/baseline-prof.txt` bundled via `androidx.profileinstaller`.
- **Mandatory Real-Device Check**: Always smoke-test both `playRelease` (internal test track) and `fullRelease` (split APK on `arm64-v8a`) on a physical Android device covering:
  - Light/Dark × Arabic (RTL) / English (LTR) visual parity and `"Velo Premium"` single-line rendering
  - Zero-blue press feedback, rotating conic Google pill ring, 48dp Paste button (populated & empty clipboard)
  - Launcher icon alias switch (`.LauncherTurquoise` ↔ `.LauncherGold`) and auto-revert on Play expiry
  - Paywall (`19 / 49 / 299 / 599 EGP`), Full owner unlock & ECDSA code redeem, Play Billing & Restore
  - Pinterest/YouTube capture on `full`, direct HTTPS download, Media3 playback, and Downloads live badge.
- **Fallback for `fullRelease` if Chaquopy/`yt-dlp` regresses under R8**: Add any missing `-keep` class rule to `app/proguard-rules.pro`, or scope minification specifically if needed while keeping `playRelease` minified.

### GitHub Actions CI & Secrets (`amrovich1/MediaArchiver`)
`.github/workflows/build.yml` keeps the existing repository secret names unchanged:
- `KEYSTORE_B64` (base64-encoded release `.jks`)
- `KS_PASS`, `KEY_ALIAS`, `KEY_PASSWORD`
- `GOOGLE_WEB_CLIENT_ID`

CI target guards ensure GitHub Release publishing only runs when `github.repository == 'amrovich1/MediaArchiver'`.
*(Note: No `.git` repository exists in this AI Studio workspace; no repository was created and no push was performed.)*

