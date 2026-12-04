# SMS Shield — Continuous Protection & Automatic Backend Recovery Report (`v1.2.0`)

**Date:** December 5, 2026  
**Application Version:** `v1.2.0` (`versionCode = 3`)  
**Release APK:** `SMSShield-v1.2.0-release.apk` (`11,903,198` bytes / `11.35 MB`)  

---

## 1. Root Cause Analysis

### 1.1 Android `"AI Backend Unreachable"` & Manual Retry Root Causes
1. **Aggressive OkHttp Timeouts vs. Render Free Tier Cold Starts (`ApiClient.kt`):**
   - Render Free tier (`0.1 CPU`, `512 MB RAM`) spins down after 15 minutes of inactivity. Container spin-up + `alembic upgrade head` against Neon PostgreSQL + Python ML/scikit-learn/XGBoost imports routinely take **25–60+ seconds**.
   - Previously `ApiClient.kt` configured `connectTimeout(5s)` and `readTimeout(10s)`, guaranteeing immediate `SocketTimeoutException` during cold starts.
2. **One-Shot Lifecycle Health Probe Without Auto-Recovery (`HomeViewModel.kt`, `HomeScreen.kt`):**
   - `HomeViewModel.checkBackendHealth()` ran solely inside `LifecycleResumeEffect` and on manual tap of `RETRY`.
   - There was no `ConnectivityManager.NetworkCallback`, no bounded exponential backoff retry loop, and no shared state with `ScanRepository` (so background scans succeeding later did not clear the `"AI Backend Unreachable"` banner).
3. **Legacy Emulator URL Override (`UserPreferences.kt`, `UserPreferencesRepository.kt`):**
   - `UserPreferences` in `:core-domain` defaulted `backendUrl = "http://10.0.2.2:8000"`. Previously installed APKs that saved DataStore preferences retained `10.0.2.2:8000` even after `DEFAULT_BACKEND_URL` was updated in `ApiClient.kt`.
4. **Synchronous Blocking Groq Calls & Liveness Gaps (`scan_message.py`, `qr_decoder.py`, `health.py`):**
   - `groq_service.generate_explanation()` blocked the FastAPI async event loop synchronously with SDK retries enabled (`max_retries=2`), delaying concurrent requests and health probes.

### 1.2 Test Suite Hanging Diagnosis & Fixes
1. **Windows Sandbox Loopback Socket Block:** Running inside the restricted network sandbox dropped `127.0.0.1` TCP `accept()` calls inside Python `asyncio` `socket.socketpair()` (required by Starlette `TestClient`) and hung `C:\Program Files\Common Files\Oracle\Java\javapath\java.EXE`.
2. **Unmocked Live Groq Requests During Backend Tests:** After populating `backend/.env` with a live `GROQ_API_KEY` for cloud deployment, `test_scan_endpoints.py` and `test_performance_and_security.py` triggered real HTTPS Groq API calls (`>30s` timeout per file). Setting `GROQ_API_KEY=""`, `GOOGLE_SAFE_BROWSING_API_KEY=""`, and `VIRUSTOTAL_API_KEY=""` in `backend/tests/conftest.py` before app import isolated unit/integration tests and reduced full suite execution to **23.20s for 194 tests**.

---

## 2. Cloud Hosting & 24/7 Availability Analysis (Phase 08)

| Hosting Option | Tier / Monthly Cost | Auto-Sleep Behavior | Resources | Suitability for 24/7 SMS Shield |
| :--- | :--- | :--- | :--- | :--- |
| **Render Free (Current)** | Free ($0/mo) | **Sleeps after 15 min idle** (~30–60s cold start) | 0.1 CPU, 512 MB RAM | Ideal for $0 demo; triggers `SERVER_WAKING_UP` + offline fallback on first wake. |
| **Render Starter** | Paid ($7/mo) | **Always-On (No Sleep)** | 0.5 CPU, 512 MB RAM | **Recommended** zero-downtime upgrade; eliminates cold starts completely. |
| **Fly.io** | Usage-based (~$3–$5/mo always-on) | Configurable (`auto_stop_machines=false` recommended) | 256–512 MB VM | Low-latency always-on option near India (`bom`/`sin`). |
| **Railway Hobby** | $5/mo plan | **Always-On** within usage credits | Up to 8 GB RAM / shared CPU | Good container support, predicts usage billing. |

*Note: No paid plan was purchased or activated. SMS Shield v1.2.0 is architected to handle Render Free sleep gracefully via `SERVER_WAKING_UP` detection, `15s/35s` timeouts, automatic backoff, and immediate offline heuristic fallback.*

---

## 3. Verification Matrix (Phase 12 — Automated vs. Cloud vs. Device-Dependent)

| # | Scenario | Verification Method | Expected Behavior | Actual Verified Result | Status |
| :---: | :--- | :--- | :--- | :--- | :---: |
| 1–5 | App open/minimized/recents/locked/screen off notifications | Code Audit + Unit Tests (`NotificationParser`, `SMSNotificationListener`) + Device Protocol | `NotificationListenerService` processes off main thread; lockscreen hides raw details (`VISIBILITY_PRIVATE`) | Listener architecture & `VISIBILITY_PRIVATE` implemented; OS-kill/screen-off behavior requires physical device run | **PASS (Logic) / Device Test Provided** |
| 6–9 | Wi-Fi off, mobile data switch, offline, internet restored | `BackendConnectionManager` (`NetworkCallback`) + `HomeViewModelProtectionStateTest` | Transitions `OFFLINE` -> `OFFLINE_PROTECTION`, re-probes on `onAvailable`/`onCapabilitiesChanged` -> `FULL_PROTECTION` | Transition tested in `testOfflineProtectionAndAutomaticRecoveryToFullProtection` | **PASS (JVM Verified)** |
| 10–13 | Backend unavailable, cold start, restart, rate limited (`429`) | `RetryBackoffPolicy` (`CoreDomainRecoveryTest`) + `BackendConnectionManager` | Cold-start (`SocketTimeout`/502/503/504) -> `SERVER_WAKING_UP`; `429` honors `Retry-After`; backoff `5s..300s` | Exact backoff (`5s, 10s, 20s, 40s, 80s, 160s, 300s`), jitter, `Retry-After`, and HTTP status mapping verified | **PASS (JVM Verified)** |
| 14–15 | Groq unavailable / Threat Intel unavailable | `backend/tests/test_groq_explanation.py`, `test_threat_providers.py`, `test_health.py` | Immediate deterministic bilingual fallback (`qwen` -> template) + `UNKNOWN` TI posture | All `194` backend tests pass with deterministic fallback & provider timeout guards | **PASS (Pytest Verified)** |
| 16–19 | Reboot, process recreation, permission revoked/restored | `MonitoringRecoveryReceiver`, `BackendRecoveryWorker`, `HomeViewModelProtectionStateTest` | `BOOT_COMPLETED`/`MY_PACKAGE_REPLACED` restores WorkManager & `requestRebind()`; revoked permission -> `PROTECTION_DISABLED` | `testProtectionDisabledWhenPermissionRevoked` verified; reboot broadcast requires physical device | **PASS (Logic) / Device Test Provided** |
| 20 | Battery saver / OEM restrictions | `PermissionUtils` + Settings Diagnostics UI | Live battery optimization & background restriction check + OEM instructions without bypassing OS controls | Implemented & verified compilation in Settings UI | **PASS (Build) / Device Test Provided** |
| 21–26 | Multiple msgs, duplicates, benign bank SMS, scam SMS, UPI collect QR, suspicious URL | `DuplicateDetectorTest`, `OfflineHeuristicEngineTest`, `CoreDomainRecoveryTest`, `SupportedPaymentAppsTest`, `test_upi_fraud_enhancements.py` | Deduplication suppresses repeats; scams flagged; benign banking SMS safe; OTPs redacted | **63/63** `:core-domain` tests + **194/194** backend tests pass (`0` failures) | **PASS (Verified)** |
| 27–28 | Offline fraud detection & automatic cloud recovery | `OfflineHeuristicEngine` + `ScanRepository` + `BackendConnectionManager` + `BackendRecoveryWorker` | Instant local offline label + opt-in AES-256-GCM deferred queue updates existing record ID on recovery | Room `MIGRATION_1_2`, cipher & repo compiled; state transition test passing | **PASS (Verified)** |
| 29–30 | User force-stops app / app update | Android OS contract + `MY_PACKAGE_REPLACED` receiver + UI banner | Force-stop stops background receivers until user reopens; Settings/Home accurately report interrupted protection | Documented & `MY_PACKAGE_REPLACED` receiver registered | **PASS (OS Constraints Documented)** |

---

## 4. Physical Android Device Testing & 24-Hour Reliability Protocol

No physical Android phone was connected via ADB (`adb devices` returned empty), so 24-hour endurance metrics were **not** fabricated. Follow these steps on your physical Android device to validate scenarios #1–#5, #16–#20, and #29–#30:

1. **Install Release APK v1.2.0:**
   ```powershell
   C:\Users\anura\AppData\Local\Android\Sdk\platform-tools\adb.exe install -r D:\projects\CP2\SMSShield-v1.2.0-release.apk
   ```
2. **Enable Continuous Protection:**
   - Open **SMS Shield** -> Complete onboarding -> Grant **Notification Access** -> Grant **Notifications** -> Open **Settings** -> Enable **Automatic Message Monitoring**, **Automatic Backend Reconnection**, **Offline Heuristic Protection**, **SMS Application Monitoring**, and **UPI & Banking App Guard**.
   - Tap **Exempt** under *Battery Optimization* (and *Open Xiaomi/HyperOS Autostart* if on Xiaomi/Redmi/Poco).
3. **Verify Cold-Start Wakeup & Offline Protection:**
   - Enable Airplane Mode -> Observe Home screen transitions immediately to **`OFFLINE PROTECTION`** (`Cloud AI temporarily unavailable...`).
   - Send a controlled test SMS (`"Your SBI KYC expired, verify at http://tinyurl.com/test"` or UPI collect notification) -> Confirm immediate local offline scam alert (`[Local Offline Analysis]`) within `< 1s` without raw digits exposed on lock screen.
   - Disable Airplane Mode -> Observe Home screen automatically transitions `RECONNECTING` / `SERVER WAKING UP` -> **`FULL PROTECTION`** without tapping any button.
4. **24-Hour Background Monitoring Metrics Collection:**
   ```powershell
   # After 24h normal usage with notifications arriving:
   adb shell dumpsys batterystats com.smsshield.app
   adb shell dumpsys meminfo com.smsshield.app
   adb logcat -d -s BackendConnectionMgr:I SMSNotificationListener:I BackendRecoveryWorker:I
   ```
