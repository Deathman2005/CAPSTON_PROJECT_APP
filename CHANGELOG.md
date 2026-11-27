# Changelog

All notable changes to the **SMS Shield: Explainable AI for Real-Time UPI Fraud Detection** project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

---

## [0.1.0-baseline] - 2026-11-28

### Phase 01: Codebase Stabilization & Bug Fixes

#### Fixed
- **Pytest Concurrency Deadlock & SQLite File Locking:** Rewrote `backend/tests/conftest.py` using in-memory SQLite (`sqlite:///:memory:`) with `StaticPool` and `connect_args={"check_same_thread": False}`. Replaced table dropping with transactional row deletion between test runs.
- **Module-Level TestClient Leaks:** Refactored `backend/tests/test_dashboard_endpoints.py` to use dependency injection `client: TestClient` fixture instead of global client instances.
- **Dashboard API Endpoint Discrepancy:** Fixed `/api/v1/dashboard/recent` call to match declared `/api/v1/dashboard/recent-scans`.
- **Gradle Daemon Incompatibility:** Restored `android/gradle/wrapper/gradle-wrapper.properties` to `gradle-8.4-bin.zip` ensuring AGP 8.4 compatibility.

#### Removed
- Orphan zero-byte root databases: `test.db`, `sms_shield.db`, `test_sms_shield.db`.
- Obsolete duplicate APK `SMSShield-v1.0.0.apk`.

#### Changed
- Added `.backups/` directory exclusion to root `.gitignore`.
- Verified 100% test pass rate across all three subsystems: Backend (115/115), Android core-domain (39/39), Dashboard (1/1).

---

### Phase 00: Initial Repository Audit & Safety Baseline

#### Added
- Pre-implementation repository inventory and automated test baseline evaluation.
- Safety backup of active databases, ML joblib artifacts, datasets, and compiled APKs in `.backups/baseline_phase00_20261128/`.
- Tracking documents: `PROJECT_COMPLETION_TRACKER.md`, `IMPLEMENTATION_PLAN.md`, `KNOWN_ISSUES.md`, and updated `CHANGELOG.md`.
- Dedicated Git feature branch: `task/phase-00-audit-and-baseline`.

#### Verified Existing Features
- **Android App:** Jetpack Compose UI (Home, Permission, Scanner, Settings), Portrait-locked ZXing 220dp viewfinder (`PortraitCaptureActivity.kt`), and SMS Notification Listener (`SMSNotificationListener.kt`).
- **Android Core-Domain:** 39 isolated JVM unit tests passing (100%) across AlertDecisionEngine, DuplicateDetector, OtpDetector, SupportedSmsApps, and UrlExtractorPhase2.
- **Backend (FastAPI):** In-memory inference using `sms_classifier.joblib` and `url_classifier.joblib`, SSRF protection on IP ranges, and Groq Cloud XAI integration (`qwen/qwen3.8-27b`) with deterministic Hindi/English templates.
- **Admin Dashboard:** React 18 / Vite / Tailwind / Recharts telemetry overview with Vitest test suite passing.

#### Identified Gaps & Scheduled Fixes
- Database test isolation deadlock during full pytest execution with active daemon.
- Unauthenticated administrative routes (`/api/v1/ml/retrain`, `/api/v1/dashboard/*`).
- Lack of backend rate limiting on public scan endpoints.
- Active ML models trained on small sample size (119 records) vs. 5,279 master records available.
- Presentation claim of XGBoost vs. implemented Logistic Regression.
- Missing push notification monitoring for popular UPI apps (Google Pay, PhonePe, Paytm).
- Lack of offline heuristic protection in Android core-domain.
