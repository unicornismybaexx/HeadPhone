# HeadPhone & CVNT

Music distribution + streaming ecosystem by CVNT, built from the BitChord codebase.

- **HeadPhone** — public listener app. Streams only releases that CVNT has approved.
- **HeadPhone Admin** — the same listener app with the CVNT Label Approval Dashboard built in.
- **CVNT** — Jumpstr-style artist distribution studio: sign up with username + password, customize Avatar / Banner / Transparent Logo, upload Singles, EPs and Albums to CVNT for approval.

All apps use the live Supabase backend (`https://gyyozdqnruwgwuzvijni.supabase.co`).

## Deliverables

| Platform | Apps |
| --- | --- |
| Android APK | `:app` public flavor → **HeadPhone** (`com.headphone.music`), `:app` admin flavor → **HeadPhone Admin** (`com.headphone.admin`), `:cvnt` → **CVNT** (`com.cvnt.distribution`) |
| Windows PC (.exe) | `pc-desktop/` → **HeadPhone.exe**, **HeadPhone-Admin.exe**, **CVNT.exe** |
| iOS Safari PWA | `headphone-web/` (HeadPhone) and `cvnt-web/` (CVNT Studio) |

## 1. Set up Supabase

Run [`supabase/schema.sql`](supabase/schema.sql) once in the Supabase SQL editor. It creates:

- `users`, `releases`, `tracks` tables with permissive anon/public RLS policies
- public storage buckets: `avatars`, `banners`, `logos`, `covers`, `audio`
- the `increment_play_count(track_id)` RPC
- the seed CVNT admin account: username **`CVNT`**, password **`CVNT2026!`**

Auth is username + password only (no email). Passwords are stored as lowercase SHA-256 hex in `password_hash`.

## 2. Pre-configured Supabase credentials

The live URL and publishable anon key are stored in central config files:

- `app/src/main/assets/supabase.json` and `cvnt/src/main/assets/supabase.json` (also baked into `BuildConfig`)
- `pc-desktop/config/supabase.json`
- `headphone-web/config.js` and `cvnt-web/config.js`

Every REST and Storage request sends `apikey` and `Authorization: Bearer <anon key>`.

## 3. Android apps

- `:app` has two product flavors:
  - `public` → HeadPhone (`com.headphone.music`) — Home, Search, Library, Artist pages, Now Playing with animated covers. No admin UI.
  - `admin` → HeadPhone Admin (`com.headphone.admin`) — identical listener plus the CVNT shield button that opens the Label Approval Dashboard (preview pending releases, verify artists, Approve & Publish, Reject with Note).
- `:cvnt` → CVNT (`com.cvnt.distribution`) — username-only auth, artist dashboard with live status badges and stream counts, Artist Profile Studio (raw-byte uploads keep PNG/WebP/GIF transparency), and the New Release wizard (Single/EP/Album, cover, animated cover, multiple audio files, explicit toggles).

The old BitChord YouTube Music network layer (InnerTube, Piped, YouTube extractors) was removed. HeadPhone connects only to Supabase and local state.

## 4. iOS Safari PWAs

Serve each folder over HTTPS, open it in Safari, then **Share → Add to Home Screen**:

- `headphone-web/` — stream CVNT-approved releases, search, artist pages, animated covers, background playback via Media Session.
- `cvnt-web/` — artist sign up/in, profile studio, release wizard and uploads.

## 5. Windows desktop apps

```bash
cd pc-desktop
npm install
npm start                  # run locally (HeadPhone mode)
npm run pack:all           # builds HeadPhone.exe, HeadPhone-Admin.exe, CVNT.exe
```

Each packaged app lands in its own folder with the `.exe` and assets:

- `pc-desktop/dist/head-phone-windows-exe/HeadPhone.exe`
- `pc-desktop/dist/head-phone-admin-windows-exe/HeadPhone-Admin.exe`
- `pc-desktop/dist/cvnt-windows-exe/CVNT.exe`

## 6. CI builds

[`.github/workflows/build-apps.yml`](.github/workflows/build-apps.yml) runs on every push to `main`:

- **android-apks** (ubuntu-latest, JDK 17): builds `:app:assemblePublicDebug`, `:app:assembleAdminDebug`, `:cvnt:assembleDebug` and uploads `head-phone-public-apk`, `head-phone-cvnt-admin-apk`, `cvnt-artist-dashboard-apk`.
- **windows-exes** (windows-latest): installs `pc-desktop/` dependencies, packages all three Windows apps and uploads `head-phone-windows-exe`, `head-phone-admin-windows-exe`, `cvnt-windows-exe`.
