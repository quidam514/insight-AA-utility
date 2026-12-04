# Phone Dashboard Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add a real phone dashboard to the web cockpit and the Android app: device/Android version, Android Auto install/version, storage, battery, access state, and safe quick actions.

**Architecture:** The Node server gains one read endpoint that collects ADB data and one action endpoint for wake/open-Android-Auto/app-info. The web cockpit renders the data in a dedicated card and polls it while visible. The Android app gains a dedicated `PhoneActivity` screen reached from the toolbar menu, using `PackageManager`, `StatFs`, the battery sticky broadcast, `RootAccess`, and Shizuku.

**Tech Stack:** Node.js/E*Express/multer, ADB platform-tools, vanilla HTML/CSS/JS, Android Kotlin + Material 3 + view binding.

**Spec:** User-selected expansion option: "Phone dashboard — device/Android Auto status, storage, installed apps, and quick actions in one panel."

## Global Constraints

- Never invent device data. If a value is unavailable, show "Not available" or the reason.
- Never expose a generic ADB shell endpoint. Actions are a fixed allowlist.
- Use the existing design tokens and Material 3 theme; no new colors or one-off styling systems.
- Web action buttons are disabled when the phone or Android Auto is unavailable.
- Android text must be in `strings.xml`; no hard-coded user-facing strings in new Kotlin UI.
- All new Node parser logic must be unit tested with fixture strings.

## Review Focus

- ADB is installed but no phone is connected: the dashboard must explain that state without breaking the rest of the page.
- Android Auto is not installed: version fields show "Not installed" and open/app-info actions are disabled.
- A device returns unexpected `df`, `dumpsys battery`, or `dumpsys package` output: the dashboard keeps rendering the other fields.
- Multiple phones are connected: the first device is used consistently and the UI does not claim data from another phone.
- Android app on Android 8/9: storage and battery formatting must work without newer APIs.

---

### Task 1: ADB dashboard collection and parsers

**Files:**
- Modify: `lib/deviceInstall.js`
- Test: `lib/deviceDashboard.test.js`

**Interfaces:**
- Consumes: existing `findAdb()`, `connectedDevice()`, `run()`.
- Produces:
  - `parseAdbDevices(output: string): Array<{ serial, state, usb, product, model, device, transportId }>`
  - `parseBatteryState(output: string): { level, charging, plugged, temperatureC } | null`
  - `parseDiskUsage(output: string): { totalBytes, usedBytes, freeBytes, usedPercent } | null`
  - `parsePackageVersion(output: string, installed: boolean): { installed, versionName, versionCode }`
  - `countThirdPartyPackages(output: string): number`
  - `getPhoneDashboard(): Promise<object>`
  - `runPhoneAction(action: string): Promise<{ message: string }>`

- [ ] **Step 1: Write parser tests**

Create `lib/deviceDashboard.test.js` covering:
- `adb devices -l` with a USB phone and a wireless phone.
- `dumpsys battery` with USB-powered charging and with battery-only.
- `df -k /data` with a normal row and with a malformed row.
- `dumpsys package` with `versionName`/`versionCode` and without.
- `pm list packages -3` counting duplicates once.
- `runPhoneAction("nope")` rejects without running ADB.
- `phoneActionArguments` returns fixed argv for wake/open/app-info and rejects unknown actions.

- [ ] **Step 2: Run the new test file and confirm it fails**

Run: `node --test lib/deviceDashboard.test.js`
Expected: FAIL because the exports do not exist.

- [ ] **Step 3: Implement the parsers and collection**

In `lib/deviceInstall.js`:
- Export the pure parsers above.
- Add `phoneActionArguments(action, serial)` returning `{ adbArgs, message }` for:
  - `wake`: `["-s", serial, "shell", "input", "keyevent", "KEYCODE_WAKEUP"]`
  - `open-android-auto`: resolve the launcher activity from `cmd package resolve-activity --brief ...`; fallback to `monkey -p ... -c android.intent.category.LAUNCHER 1`.
  - `open-android-auto-settings`: `["-s", serial, "shell", "am", "start", "-a", "android.settings.APPLICATION_DETAILS_SETTINGS", "-d", "package:com.google.android.projection.gearhead"]`
- `getPhoneDashboard()`:
  - Return `{ available: false, connected: false, error }` when ADB is missing.
  - Return `{ available: true, connected: false, deviceCount: 0 }` when no device is attached.
  - Otherwise use the first device and run quick ADB commands in parallel: manufacturer, model, release, SDK, battery, `df -k /data` (fallback `df -k`), Android Auto path/package, third-party package list.
  - Return connection type, serial, battery, storage, Android Auto, third-party count, and `checkedAt`.
  - Bound each command with a 15-second timeout; a failed command yields a null/empty field, not a failed dashboard.
- `runPhoneAction(action)`:
  - Validate the allowlist before touching ADB.
  - Use the first connected device.
  - For `open-android-auto`, reject when Android Auto is not installed.
  - Return a friendly message; never return raw shell output.

- [ ] **Step 4: Run the tests and the full Node suite**

Run: `node --test lib/deviceDashboard.test.js` then `npm test`
Expected: PASS.

---

### Task 2: Server endpoints

**Files:**
- Modify: `server.js`

**Interfaces:**
- Consumes: `getPhoneDashboard`, `runPhoneAction` from `lib/deviceInstall.js`.
- Produces:
  - `GET /api/device/dashboard` -> dashboard JSON
  - `POST /api/device/action` with `{ action }` -> `{ message }`

- [ ] **Step 1: Add imports and routes**

- Import the two new functions.
- Add `GET /api/device/dashboard` returning the dashboard object; on unexpected errors return 500 with a friendly message.
- Add `POST /api/device/action`; accept only `wake`, `open-android-auto`, `open-android-auto-settings`; map invalid actions to 400.
- Keep the existing same-origin POST guard and security headers.

- [ ] **Step 2: Run a server smoke test**

Run the server, then:
- `GET /api/device/dashboard` returns JSON with `available` and `connected` booleans.
- `POST /api/device/action` with an invalid action returns 400.
- A cross-origin POST is still rejected (403).

---

### Task 3: Web cockpit phone dashboard

**Files:**
- Modify: `public/index.html`
- Modify: `public/styles.css`
- Modify: `public/app.js`
- Test: manual in browser

**Interfaces:**
- Consumes: `GET /api/device/dashboard`, `POST /api/device/action`.
- Produces: DOM ids used only within `app.js`.

- [ ] **Step 1: Restructure the right column**

- Wrap the existing guidance card in `<div class="side-column">` and add the phone card above it.
- Phone card ids: `phone-dot`, `phone-name`, `phone-sub`, `phone-connection`, `phone-android`, `phone-android-sub`, `phone-auto`, `phone-auto-sub`, `phone-storage`, `phone-storage-sub`, `phone-battery`, `phone-battery-sub`, `phone-refresh`, `phone-open-auto`, `phone-aa-settings`, `phone-wake`, `phone-status`.
- Add `aria-live="polite"` on the status line.

- [ ] **Step 2: Add scoped CSS**

- `.side-column` stacks the phone card and guidance card with the existing gap; sticky at `min-width: 900px`.
- `.phone-identity`, `.phone-metrics` (2x2), `.phone-metric`, `.phone-actions`, `.phone-status`, `.phone-empty`.
- 48px minimum action targets, responsive collapse below 640px, no new colors.

- [ ] **Step 3: Add rendering and actions**

- `refreshPhoneDashboard()` fetches the endpoint, renders all fields, disables actions when unavailable, and handles stale responses with a request token.
- Poll every 30 seconds only while the page is visible; refresh on `visibilitychange`.
- Action buttons call `/api/device/action` and show a snackbar with the server message, then refresh.
- Format bytes with the existing `formatSize`; show Android Auto as "Not installed" when missing; show "Not available" for null battery/storage.

- [ ] **Step 4: Verify in the browser**

- No ADB/phone state renders without console errors.
- Connected state shows real values and actions.
- Keyboard focus reaches the new buttons; `:focus-visible` ring is visible.
- Reduced-motion/transparency modes still render.

---

### Task 4: Android phone dashboard screen

**Files:**
- Create: `android/app/src/main/java/com/insightaautility/app/PhoneActivity.kt`
- Create: `android/app/src/main/res/layout/activity_phone.xml`
- Create: `android/app/src/main/res/menu/menu_main.xml`
- Create: `android/app/src/main/res/drawable/ic_phone.xml`
- Create: `android/app/src/main/res/drawable/ic_arrow_back.xml`
- Modify: `android/app/src/main/AndroidManifest.xml`
- Modify: `android/app/src/main/java/com/insightaautility/app/MainActivity.kt`
- Modify: `android/app/src/main/res/values/strings.xml`

**Interfaces:**
- Consumes: `InstalledAppActivity`, `RootAccess`, Shizuku API.
- Produces: a `PhoneActivity` reached from `MainActivity`'s toolbar menu.

- [ ] **Step 1: Add the layout and resources**

- Toolbar titled "This phone" with a back arrow.
- Identity card: manufacturer/model, Android release + SDK.
- Status card: Android Auto version or "Not installed", storage free/total, battery level and charging state, access state (Root / Shizuku / Standard).
- Actions card: Refresh, Open Android Auto, Android Auto info, Installed apps.
- Add all strings.

- [ ] **Step 2: Implement `PhoneActivity`**

- Refresh runs on `Dispatchers.IO`; UI updates on Main.
- Android Auto via `PackageManager` (`QUERY_ALL_PACKAGES` already present).
- Storage via `StatFs(Environment.getDataDirectory().path)` and `Formatter.formatShortFileSize`.
- Battery via the `ACTION_BATTERY_CHANGED` sticky broadcast; handle a null intent.
- Access: `RootAccess.available()` then `Shizuku.pingBinder()`, catching all failures.
- Open Android Auto uses `getLaunchIntentForPackage`; show a snackbar when missing.
- App info uses `Settings.ACTION_APPLICATION_DETAILS_SETTINGS`; Installed apps starts `InstalledAppActivity`.

- [ ] **Step 3: Add the toolbar entry point**

- Inflate `menu_main.xml` in `MainActivity`; `action_phone` starts `PhoneActivity`.
- Register `PhoneActivity` in the manifest with `exported="false"`.

- [ ] **Step 4: Verify the Android build**

Run: `.\gradlew.bat :app:testReleaseUnitTest :app:lintRelease :app:assembleRelease`
Expected: tests pass, lint has no errors, APK is produced.

---

### Task 5: Documentation and final verification

**Files:**
- Modify: `README.md`

- [ ] **Step 1: Document the dashboard**

- Under the website section, describe the connected phone card and its actions.
- Under the Android section, describe the toolbar phone-status screen.
- Keep the README's plain, concrete tone.

- [ ] **Step 2: Run the full verification**

- `npm test`
- Android unit tests, lint, and release build
- Server smoke test for dashboard/action endpoints
- `build.bat` to package the latest APK

- [ ] **Step 3: Report evidence**

Include test counts, lint result, APK path/hash, and the exact phone states exercised (no ADB/phone vs. fixture-parsed connected state). Do not claim a real device test if no phone was attached.
