# Webshelf – Requirements (v0.2)

> Status: **Draft, decisions merged.** Remaining minor open points are in section 9 (each has a proposed default).

## 1. Vision

Webshelf turns websites into "real" Android apps. Each web app runs full-screen in an
isolated container (cookies, storage, cache), can be launched from inside Webshelf or from a
home-screen icon, and behaves like a standalone app (own task in Recents, own icon, own title).

Audience: **personal use**, no Play Store release planned.

## 2. Glossary

| Term          | Meaning                                                                                     |
|---------------|---------------------------------------------------------------------------------------------|
| **Web app**   | A website registered in Webshelf (start URL, title, icon, settings).                        |
| **Container** | An isolated WebView profile: cookies, localStorage, IndexedDB, cache, service workers, etc. |
| **Shelf**     | The Webshelf main screen listing all web apps.                                              |
| **Shortcut**  | A pinned home-screen icon that launches one web app directly.                               |
| **Popover**   | Overlay sheet showing an external (off-domain) link without leaving the web app.            |

## 3. Functional Requirements

### 3.1 Adding a web app
- **FR-1** User enters a domain or URL (e.g. `github.com`, `https://app.example.com/inbox`).
  Missing scheme → `https://`. URL is validated and normalized.
- **FR-2** Webshelf fetches metadata from the site:
  - Title: manifest `short_name` → manifest `name` → `og:site_name` → `<title>` (short name first because it fits launcher labels).
  - Icon: candidates from manifest icons, `apple-touch-icon`, `<link rel="icon">`, `/favicon.ico`; icons ≥ 96 px first, maskable preferred among those, then largest. Only https icon URLs; SVG icons are not supported (cannot be decoded natively). Icons are scaled to ≤ 512 px and stored as PNG.
  - Theme color: manifest `theme_color` → `<meta name="theme-color">` (non-dark variant preferred). Supported formats: hex, `rgb()/rgba()`, `white`/`black`.
  - Fetching starts automatically ~0.7 s after the URL is typed and shows the icon/title preview; requests use the WebView user agent and go only to the website itself (NFR-4).
- **FR-3** Title is pre-filled and editable before saving.
- **FR-4** Default: a **new container** is created. User can instead choose an **existing container**.
- **FR-5** Checkbox "Add to home screen" in the add flow.
- **FR-6** **Share target:** sharing a URL/text containing a URL to Webshelf opens the add flow pre-filled.

### 3.2 Shelf (main screen)
- **FR-10** **List** of web apps (not a grid), sorted alphabetically. Each row, from left to right: **icon**, **title**, **edit icon** (opens the edit screen), **three-dot icon** for additional actions.
- **FR-11** Tap on the row → open web app (in its own task). Three-dot menu → Add to home screen, Delete. (No long-press menu.)
- **FR-12** Entry points to: Add web app (FAB), Containers, Settings.

### 3.3 Running a web app
- **FR-20** Full-screen WebView bound to the web app's container profile.
- **FR-21** Each web app runs in its **own task** (own Recents entry with title + icon via `TaskDescription`). Several web apps can be open in parallel. Re-launching an open web app brings its existing task to front.
- **FR-22** Back gesture → WebView history back; at history start → task moves to background.
- **FR-23** Supported web features:
  - JavaScript, DOM storage, cookies incl. third-party cookies (needed for many login flows).
  - File upload (`<input type="file">`) via the system document picker (single/multiple, accept types); no direct camera capture.
  - Downloads → public Downloads folder (DownloadManager), using the container's cookies and the web app's user agent. `blob:`/`data:` downloads are not supported yet (would need a JS bridge).
  - Camera, microphone, geolocation: Webshelf dialog "Allow <host>?" (Allow/Block) → Android runtime permission. Decision remembered per web app + origin (dismissing the dialog is not remembered); "Reset site permissions" in the edit screen. DRM playback (protected media id) is granted without asking; MIDI sysex is denied.
  - Fullscreen video (`onShowCustomView`), system bars hidden; back leaves fullscreen.
- **FR-24** **External links** (off-domain, not part of an auth redirect), configurable per web app:
  - **Popover (default):** overlay sheet with a WebView in the **same container** as the web app; actions *Close*, *Open in browser*, *Copy link*; content inside the popover may navigate freely.
  - **Open in browser:** hand off to the default browser.
  - **Stay in app:** navigate within the main WebView.
  - "In-scope" = same registrable domain (eTLD+1, via the public suffix list) as the start URL. Auth/SSO hosts (e.g. `accounts.google.com`, `login.microsoftonline.com`, Okta, Auth0) stay in the main WebView – maintained allowlist + per-app additional domains (FR-55).
  - Only **user-initiated main-frame navigations** (link taps) can be external. Redirects and script-initiated navigations always stay in the app, so OAuth/SSO flows via arbitrary identity providers keep working.
  - Popups (`window.open`, `target=_blank`) always open in the popover, independent of the mode, so login popups keep their `opener`. Popovers don't open further popups.
  - Non-http(s) schemes (`mailto:`, `tel:`, `intent:`, app links) → handed to Android.
- **FR-25** Minimal chrome: no toolbar by default; an overflow/handle gives Reload, Copy URL, Open in browser, Go to start URL, Web app settings. *(not scheduled yet, see 9)*
- **FR-26** Edge-to-edge; system bars tinted with theme color.

### 3.4 Home-screen shortcuts
- **FR-30** Pin via `ShortcutManagerCompat.requestPinShortcut` (adaptive icon generated from the fetched/custom icon: maskable icons mapped to the adaptive safe zone, other icons on a background per FR-33, letter icon as fallback). Available from the add flow (FR-5) and the shelf three-dot menu (FR-11).
- **FR-31** Shortcut launches the web app directly in its own task.
- **FR-32** Editing title/icon updates the shortcut; deleting the web app disables it ("Web app was removed").
- **FR-33** **Icon background** for non-maskable icons (shelf circle, add/edit preview, shortcut) is derived from the icon, never plain white by default:
  - Opaque icon edges (rounded corners ignored), uniform color → that edge color, icon drawn large (80 % of the shape) so it blends in.
  - Opaque icon edges, varied colors (e.g. photos) → icon fills the whole shape.
  - Transparent edges → icon at 70 % on the site's theme color if it contrasts with the icon (WCAG ratio ≥ 3), otherwise on a tint of the icon's own average color (pastel for dark/colored icons, dark for light icons).

### 3.5 Containers
- **FR-40** Container = WebView profile (androidx.webkit `ProfileStore`); fully isolated cookies, storage, cache, service workers.
- **FR-41** New web app → new container named after the web app.
- **FR-42** A web app can be reassigned to any existing container (e.g. two sites sharing a login). Data is **not** migrated; user is warned.
- **FR-43** Container screen (shelf overflow menu → Containers): list, rename, show assigned web apps, **clear data**, delete (with confirmation; its web apps each move to a new empty container). "Clear data" switches the container to a fresh WebView profile (the old one is deleted), which also clears cache, IndexedDB and service workers. Open web apps affected by clear/delete/reassignment are closed so they restart with the new profile. WebView keeps a profile "in use" for the lifetime of the process, so the old profile's files are physically deleted on the next cold start of Webshelf (cleanup runs when the shelf or any web app starts); its data is never used again in the meantime.
- **FR-44** When the last web app of a container is deleted (or moved away), the **container and its data are deleted automatically**.

### 3.6 Per-web-app settings
- **FR-50** Title.
- **FR-51** Icon: auto-fetched (re-fetch button), **custom from gallery**, or **generated letter icon**.
- **FR-52** Start URL.
- **FR-53** User agent: Default (WebView) / Mobile Chrome (WebView UA without the `wv` and `Version/x` markers) / Desktop (Linux Chrome UA with the WebView's Chrome version, plus wide viewport and zoom) / Custom string.
  - Web apps with a non-default user agent run **without service workers**, because WebView sends the default user agent for service-worker requests (see section 7). New registrations are blocked by a document-start script; existing registrations are removed once per container and origin (`WebStorage.deleteOrigin`), and again once per session if a main-frame load fails. Consequence: no offline caching for these web apps.
- **FR-54** Container assignment.
- **FR-55** External-link behavior: Popover (default) / Open in browser / Stay in app; extra in-scope domains.
- **FR-56** **Force dark mode** on/off: the web app always renders dark (dark activity theme → `prefers-color-scheme: dark` + algorithmic darkening for sites without a dark theme). When off, web apps follow the system light/dark setting (sites with their own dark theme turn dark in system dark mode; no algorithmic darkening).
- **FR-57** **Tracker/ad blocking** on/off; new web apps use the global default ("Block trackers in new web apps", on by default).
- **FR-59** Settings that only take effect when the WebView is created (start URL, user agent, force dark, container, theme color) close a running instance of the web app on save. Editing title/icon updates a pinned shortcut (FR-32).
- *Later:* text zoom, pull-to-refresh, orientation lock, keep screen on.

### 3.7 Tracker / ad blocking
- **FR-60** Host-based blocking in `shouldInterceptRequest` (empty 204 response for blocked hosts incl. subdomains), in the web app and its popover. Main-frame navigations and hosts of the web app's own registrable domain are never blocked.
- **FR-61** Bundled StevenBlack unified hosts list (gzipped asset, ~82k domains as of 2026-11-28), attributed in Settings → About.
- **FR-62** Background refresh **weekly** via WorkManager (unmetered network) from `raw.githubusercontent.com/StevenBlack/hosts`; downloads with < 10k domains are rejected. Settings shows domain count + last update and offers "Update now" (any network).
- **FR-63** Lookup must be fast: sorted array of 64-bit FNV-1a hashes (~8 bytes/domain), binary search per host and parent domain; cached as a binary file so later starts load in milliseconds.
- **FR-64** Scope limit: host-based blocking cannot block ads served from the site's own domains. In particular **YouTube ads are not blocked** (served via `youtube.com`/`googlevideo.com` like the videos). Cosmetic filters/scriptlets (uBlock-style) are out of scope for now (user decision 2026-11-29).

### 3.8 Backup / export
- **FR-70** Export web apps + containers + settings (incl. icons) as a single file via Storage Access Framework: zip with `webshelf.json` (format version 1) and `icons/<id>.png`. Site permissions and pinned shortcuts are not exported.
- **FR-71** Import adds web apps; containers are recreated **empty** (no cookies/logins exported), only if a web app uses them. Imports the global settings.
- **FR-72** Import conflict: web apps whose start URL already exists are **skipped** (result shows imported/skipped counts). Invalid/non-https URLs are skipped too.

### 3.9 Global settings
- Settings screen (shelf overflow → Settings), stored in DataStore: default tracker blocking, blocklist status + update, export/import, about (implemented in M5).
- *Later:* default user agent, default external-link behavior, app theme (system/light/dark).

## 4. Non-Functional Requirements

- **NFR-1 Platform:** Kotlin, Jetpack Compose, Material 3. **minSdk 29**, target/compileSdk latest.
  (minSdk 33 gives no relevant benefit: algorithmic darkening depends on targetSdk ≥ 33 + WebView version.)
- **NFR-2 Isolation:** androidx.webkit **Multi-Profile API** (`WebViewFeature.MULTI_PROFILE`, `ProfileStore`, `WebViewCompat.setProfile`). No fallback: if unsupported, show a blocking "Update Android System WebView" screen.
- **NFR-3 Performance:** web app interactive ≈ 1 s after tap on a mid-range device.
- **NFR-4 Privacy:** no analytics/telemetry. Network traffic only to the web apps themselves, their icons, and the blocklist source.
- **NFR-5 Persistence:** Room for web apps/containers; icons as files in internal storage; DataStore for global settings.
- **NFR-6 Security:** no `addJavascriptInterface`; only http(s) loaded in WebViews; HTTP sites allowed only with an explicit per-app warning; activities exported only where required (launcher, shortcut, share).
- **NFR-7 Architecture:** single module, MVVM/UDF, Hilt, Coroutines/Flow, Navigation 3 for the Shelf UI.
- **NFR-8 App icon:** adaptive vector icon – a globe resting on two books on a shelf, dark slate `#37474F` on light grey-blue `#ECEFF1`; the glyph doubles as the monochrome (themed icon) layer. Kept simple and muted because launchers show it as a small badge on every pinned web app shortcut. The glyph (tinted with the content color) also appears left of the title in the shelf's top bar (FR-10), and the icon is shown in the README.
- **NFR-9 Build variants:** release builds use `de.hellerhoff.webshelf` (signed with the personal release key); debug builds use `de.hellerhoff.webshelf.debug`, are labelled "Webshelf Debug" and have an orange icon background, so both can be installed side by side with separate data.

## 5. Data Model

```
Container(id, name, profileName, createdAt)
WebApp(
  id, title, startUrl, iconPath? /* null = letter icon */, iconMaskable, themeColor?,
  containerId, userAgentMode /* SYSTEM | MOBILE | DESKTOP | CUSTOM */, customUserAgent?,
  externalLinkMode /* POPOVER | BROWSER | IN_APP */, extraAllowedDomains,
  forceDark, blockTrackers /* default true */, allowHttp, createdAt
)
SitePermission(webAppId, origin, permission /* CAMERA | MICROPHONE | LOCATION */, granted)  // cascade-deleted with the web app
WebApp += externalLinkMode /* POPOVER | BROWSER | IN_APP */, extraAllowedDomains (comma-separated text)
```

## 6. Out of Scope (v1)
- Web push notifications (WebView doesn't support the Push API).
- Sync between devices, cookie/login export.
- General-browser features (tabs, URL bar, bookmarks), extensions/userscripts.
- Shelf grouping / drag-and-drop ordering, pull-to-refresh.

## 7. Known Technical Constraints / Risks
- Google sign-in may block embedded WebViews ("browser not secure"); custom UA may help, not guaranteed.
- WebView ignores `WebSettings.userAgentString` for service-worker requests. Sites that serve different content per user agent (e.g. Microsoft Teams redirects mobile UAs to `/v2/unsupported-browser`) then fail with `net::ERR_FAILED` once their service worker is installed. Handled by FR-53 (no service workers with a custom UA).
- Multi-profile requires a recent Android System WebView.
- Separate tasks per web app → one activity instance per web app (`documentLaunchMode` / `FLAG_ACTIVITY_NEW_DOCUMENT` + `MULTIPLE_TASK` keyed by web app id); WebViews in the same process share one renderer configuration.
- Pinned shortcuts require launcher support; the system shows a confirmation dialog.

## 8. Milestones
1. **M1 – Core:** add web app (URL + title), shelf, WebView activity in own task, one profile per web app, MULTI_PROFILE check.
2. **M2 – App feel:** metadata/icon fetching, home-screen shortcuts, theme color, share target.
3. **M3 – Containers & settings:** container screen, reassignment, auto-delete, user agent, force dark, custom/letter icon.
4. **M4 – Web features:** external-link popover & modes, downloads, uploads, permissions, fullscreen video.
5. **M5 – Blocking & backup:** tracker blocklist + WorkManager updates, export/import.

## 9. Remaining Open Points (proposed defaults)
1. ~~Tracker blocking on by default for new web apps?~~ → resolved: **yes** (global default, FR-57).
2. ~~Import conflict handling?~~ → resolved: **skip existing (matched by start URL), add new** (FR-72).
3. Should a running web app be lockable (biometric) – e.g. for banking? → **Not in v1.**
4. ~~Package name~~ → resolved: **`de.hellerhoff.webshelf`** (confirmed 2026-11-23).
5. FR-25 (in-app overflow: reload, copy URL, open in browser, go to start URL, settings) is not part of any milestone. → **Deferred** (user decision 2026-11-29): not in M5; to be scheduled later.

## 10. Decision Log

| Date       | Change | Reason |
|------------|--------|--------|
| 2026-11-23 | v0.1 initial draft | Initial requirements from user brief |
| 2026-11-23 | v0.2: popover default for external links (same container), minSdk 29 + Multi-Profile only, force dark / custom icon / tracker blocking (bundled + weekly update), own Recents task, personal use, auto-delete orphan containers, share target, export/import | User answers to clarification questions |
| 2026-11-23 | Added AGENTS.md / CLAUDE.md rule to keep this file in sync | Requirements must stay current across agents |
| 2026-11-23 | Package name `de.hellerhoff.webshelf` confirmed; Stop hook added that reminds agents to update this file when code changes | User confirmation |
| 2026-12-06 | NFR-9 added: debug builds get their own app ID (`.debug` suffix), label and icon color | Release APK failed to install over a debug build from Android Studio (signature mismatch); user chose side-by-side debug/release |
| 2026-12-06 | NFR-8 added: app icon "globe on books" (variant A light), replacing the template icon | User chose it from icon proposals; must be unobtrusive as a shortcut badge and hint at a list |
| 2026-12-01 | FR-33 added: icon backgrounds derived from the icon (edge color / full bleed / contrasting theme color or tint) instead of white; FR-30 updated accordingly. Existing pinned shortcuts get the new look when the web app is next edited | User disliked the white icon background; chose "derived from icon" |
| 2026-11-29 | M5: tracker blocking (FR-57, FR-60–FR-63) and backup (FR-70–FR-72) implemented; open points 1 and 2 resolved with their proposed defaults; Settings screen added (3.9, partial); FR-64 added: YouTube ads are not blocked, host-based blocking only (user chose option 1) | Implementation of M5; user decision on YouTube |
| 2026-11-29 | FR-25 stays unscheduled (not added to M5) | User decision |
| 2026-11-29 | FR-10/FR-11: shelf changed from grid to list; row = icon, title, edit icon, three-dot menu (Add to home screen, Delete); long-press menu removed | New requirement from user |
| 2026-11-24 | M4: FR-24 refined — only user-initiated main-frame navigations count as external (keeps SSO flows working), popups always open in the popover; eTLD+1 via OkHttp's public suffix list; FR-23 details (permission dialog + reset, DRM auto-grant, blob downloads unsupported, no camera capture in file picker); FR-55 implemented in edit screen; Room schema v4 (site_permissions). FR-25 found unscheduled → open point 5 | Implementation of M4 |
| 2026-11-23 | FR-53: web apps with a non-default user agent run without service workers | Bug: Microsoft Teams (Desktop UA) failed with net::ERR_FAILED after login, because its service worker fetched with the mobile WebView UA and got redirected to "unsupported browser". User chose auto-disable over a per-app toggle or re-fetching SW requests |
| 2026-11-23 | M3: edit screen (FR-50–FR-56, FR-59 added), container picker in add + edit (FR-4, FR-42), container screen (FR-43: clear data = switch to fresh profile, delete moves apps to new containers), web apps now follow system light/dark and FR-56 means "always dark"; data model: `iconSource` replaced by nullable `iconPath` + `iconMaskable`; Room schema v3 | Implementation of M3 |
| 2026-11-23 | M2: FR-2 title order changed to prefer manifest `short_name`; SVG and http icons excluded; FR-30 adaptive icon rendering defined; shortcut "Add to home screen" also in shelf menu; task icon in Recents uses the web app icon; system bar areas use the theme color, white if none (FR-26). Room schema v2 (auto-migration). Editing title/icon and updating pinned shortcuts (FR-32 update part) is in M3 together with the edit screen | Implementation of M2 |
| 2026-11-23 | M1 implementation notes: one task per web app via `documentLaunchMode="intoExisting"` keyed by a `webshelf://app/<id>` data URI (FR-21); orphaned WebView profiles are deleted on Shelf start / after deletion, retried later if a profile is still in use by an open web app (FR-44); in M1 all http(s) navigation stays in-app until FR-24 lands (M4), non-web schemes are handed to Android; HTTP start URLs are rejected until the per-app opt-in (NFR-6) exists; shelf shows letter icons until favicon fetching (M2) | Implementation of M1 |
