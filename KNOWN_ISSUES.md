# Known Issues & Technical Defect Register

**Project:** Explainable AI for Real-Time UPI Fraud Detection: A Hybrid Machine Learning Framework  
**Baseline Audit Date:** November 28, 2026 (Phase 00 Baseline)  
**Target Directory:** `D:\projects\CP2`  

---

## Issue Summary Matrix

| Issue ID | Affected Subsystem | Severity | Status | Planned Phase |
| :--- | :--- | :--- | :--- | :--- |
| **ISSUE-01** | Backend Testing / Database Isolation | High | **Resolved** | Phase 01 |
| **ISSUE-02** | Backend Security / Authentication | Critical | **Resolved** | Phase 02 |
| **ISSUE-03** | Backend Security / Rate Limiting | High | **Resolved** | Phase 02 |
| **ISSUE-04** | Machine Learning / Corpus & XGBoost | High | **Resolved** | Phase 03 & 04 |
| **ISSUE-05** | Explainable AI / SHAP Integration | Medium | **Resolved** | Phase 05 |
| **ISSUE-06** | UPI Detection / App Boundary | High | **Resolved** | Phase 06 & 08 |
| **ISSUE-07** | Android Client / Offline Fallback | Medium | **Resolved** | Phase 08 |
| **ISSUE-08** | Database / Alembic Migrations | Medium | **Resolved** | Phase 07 |
| **ISSUE-09** | Admin Dashboard / Auth & Control | Medium | **Resolved** | Phase 10 |
| **ISSUE-10** | DevOps & CI/CD Pipeline | Low | Open | Phase 12 |
| **ISSUE-11** | Workspace Hygiene / Redundant Files | Low | **Resolved** | Phase 01 |

---

## Detailed Issue Records

### ISSUE-01: SQLite Database Lock Contention & Test Pollution
- **Affected Subsystem:** Backend Testing (`backend/tests/`)
- **Relevant Files:** `backend/tests/conftest.py`, `backend/tests/test_dashboard_endpoints.py`, `backend/app/core/database.py`
- **Current Behaviour:** Automated test runs attempt to create and drop tables on the file database (`test_sms_shield.db` or shared `engine`). When the development server or another process holds an open connection, tests deadlock or fail with file lock errors. Module-level `TestClient` instances aggravate connection retention.
- **Expected Behaviour:** Tests execute against an isolated in-memory SQLite database (`sqlite:///:memory:`) using `StaticPool` or temporary isolated file fixtures. Tests can run concurrently while the live development server runs without interference.
- **Severity:** High
- **Dependencies:** None
- **Planned Solution:** Refactor `backend/tests/conftest.py` with FastAPI dependency overrides (`app.dependency_overrides[get_db]`), isolated in-memory engine with `StaticPool`, and proper test fixture teardown.
- **Acceptance Criteria:** `pytest` executes end-to-end without timeout or lock errors while the dev server daemon is active.
- **Implementation Status:** Open
- **Verification Evidence:** Pending Phase 01 verification.

---

### ISSUE-02: Absence of Backend Administrator Authentication
- **Affected Subsystem:** Backend API Security
- **Relevant Files:** `backend/app/api/v1/endpoints/ml.py`, `backend/app/api/v1/endpoints/dashboard.py`, `backend/app/core/config.py`
- **Current Behaviour:** Administrative and destructive endpoints such as `/api/v1/ml/retrain` and sensitive telemetry endpoints (`/api/v1/dashboard/*`) are public and unauthenticated.
- **Expected Behaviour:** Admin endpoints require Bearer JWT authentication with Argon2id / bcrypt password verification and secure token expiration. Mobile client scan APIs remain account-free.
- **Severity:** Critical
- **Dependencies:** None
- **Planned Solution:** Implement an admin auth router (`/api/v1/auth/login`), JWT token handler, and FastAPI security dependency (`get_current_admin_user`) protecting admin routes.
- **Acceptance Criteria:** Unauthenticated requests to `/api/v1/ml/retrain` and `/api/v1/dashboard/*` return HTTP 401 Unauthorized.
- **Implementation Status:** Open
- **Verification Evidence:** Pending Phase 02 verification.

---

### ISSUE-03: Missing API Rate Limiting & Resource Protection
- **Affected Subsystem:** Backend Infrastructure & API Gateway
- **Relevant Files:** `backend/app/main.py`, `backend/app/api/v1/endpoints/scan_message.py`, `backend/app/api/v1/endpoints/scan_url.py`, `backend/app/api/v1/endpoints/scan_qr.py`
- **Current Behaviour:** Public scan endpoints have no request throttling. A malicious or automated client can flood `/api/v1/scan/message`, exhausting Groq API quota and thread pools.
- **Expected Behaviour:** Configurable rate limits (e.g. 30 requests/minute for scans, 5/minute for retrain) returning HTTP 429 Too Many Requests when exceeded.
- **Severity:** High
- **Dependencies:** None
- **Planned Solution:** Integrate `slowapi` rate limiter on FastAPI with memory/Redis-compatible storage and client IP tracking.
- **Acceptance Criteria:** High-frequency automated requests trigger HTTP 429 with informative Retry-After headers.
- **Implementation Status:** Open
- **Verification Evidence:** Pending Phase 02 verification.

---

### ISSUE-04: Dataset Sample Size Limitation & Algorithmic Discrepancy
- **Affected Subsystem:** Machine Learning (`backend/app/ml/`)
- **Relevant Files:** `backend/app/ml/trainer.py`, `backend/app/ml/url_trainer.py`, `backend/app/ml/artifacts/`, presentation slides
- **Current Behaviour:** Active deployed models are trained on only 119 SMS records (test size: 18) and 78 URL records (test size: 12). Presentation and documentation claim XGBoost is deployed for URL detection, but the active artifact is Logistic Regression. Standalone XGBoost is not evaluated.
- **Expected Behaviour:** Models are trained and evaluated on the master expanded corpus (5,000+ records) with leak-free stratified splits. Real XGBoost (`xgboost.XGBClassifier`) is genuinely trained, evaluated, and compared against Logistic Regression and Random Forest.
- **Severity:** High
- **Dependencies:** Phase 03 dataset preparation
- **Planned Solution:** Clean and partition `datasets/4_Master_Combined_SMS_Fraud_Dataset.csv` and a validated URL dataset. Train and benchmark genuine XGBoost, Random Forest, and calibrated linear baselines.
- **Acceptance Criteria:** Genuine training metrics reported with test set > 500 records; XGBoost actively evaluated and versioned.
- **Implementation Status:** Open
- **Verification Evidence:** Pending Phase 03 & 04 verification.

---

### ISSUE-05: Absence of Official SHAP Integration & Custom Attribution Ambiguity
- **Affected Subsystem:** Explainable AI (`backend/app/ml/attribution.py`)
- **Relevant Files:** `backend/app/ml/attribution.py`, `backend/app/ml/shap_research.py`, `backend/app/services/explanation/prompts.py`, `reports/figures/`
- **Current Behaviour:** Official `shap` package (v0.54.1) is integrated into `backend/requirements.txt`. Empirical research pipeline `shap_research.py` successfully generates publication-ready summary, beeswarm, and waterfall plots. Real-time inference retains ultra-fast (<2ms) token attribution while mathematical equivalence to theoretical Shapley values $\sum \phi_i + b = f(x)$ is verified.
- **Expected Behaviour:** Integrate official `shap` library (LinearExplainer / TreeExplainer) for offline benchmark and research visualization; validate that real-time token attribution mathematically corresponds to linear Shapley values.
- **Severity:** Medium
- **Dependencies:** Phase 04 model artifacts
- **Planned Solution:** Add `shap` to dependencies for research figure generation (summary plots, waterfall plots) while retaining the ultra-fast (<2ms) validated attribution for real-time inference.
- **Acceptance Criteria:** Real SHAP plots generated from evaluation data; clear documentation distinguishing exact linear Shapley attribution from tree path heuristics.
- **Implementation Status:** **Resolved**
- **Verification Evidence:** `shap` 0.54.1 integrated; generated 5 high-resolution figures in `reports/figures/` (`shap_summary_plot_sms.png`, `shap_beeswarm_sms.png`, `shap_waterfall_scam.png`, `shap_waterfall_legit.png`, `shap_summary_plot_url.png`) and `reports/shap_feature_importance.json`; verified additive efficiency and Lundberg TreeSHAP equivalence in `backend/tests/test_xai_shap_equivalence.py` (10/10 passed).

---

### ISSUE-06: Notification Interception Limited to SMS Apps Only
- **Affected Subsystem:** Android Application & UPI Detection
- **Relevant Files:** `android/core-domain/.../SupportedSmsApps.kt`, `android/app/.../SMSNotificationListener.kt`
- **Current Behaviour:** `SupportedSmsApps.kt` strictly drops notifications from non-SMS applications. Legitimate push notifications from UPI apps (Google Pay, PhonePe, Paytm) containing collect requests ("XYZ requested Rs 2,000") are dropped at the listener boundary.
- **Expected Behaviour:** Opt-in support for popular UPI payment application package names (`com.google.android.apps.nbu.paisa.user`, `com.phonepe.app`, `net.one97.paytm`) to parse and alert on deceptive collect requests.
- **Severity:** High
- **Dependencies:** Phase 08
- **Planned Solution:** Add dedicated `SupportedPaymentApps` registry and collect-request regex parser while respecting user opt-in preferences.
- **Acceptance Criteria:** Unit tests verify collect request notifications from PhonePe/GPay are detected and flagged.
- **Implementation Status:** **Resolved**
- **Verification Evidence:** Created `SupportedPaymentApps` registry and collect request extractor in `core-domain`; added user opt-in toggle `KEY_PAYMENT_APP_MONITORING_ENABLED` in `UserPreferences` and `SMSNotificationListener`; verified notification detection and details extraction in `SupportedPaymentAppsTest` (6/6 passed) and `SMSNotificationListener` integration.

---

### ISSUE-07: Android Client Lacks Offline Heuristic Protection
- **Affected Subsystem:** Android Client & Core Domain
- **Relevant Files:** `android/core-domain/src/main/kotlin/...`, `android/app/.../ScannerViewModel.kt`
- **Current Behaviour:** When network connectivity is unavailable, Android client falls back to local heuristic analysis in `core-domain`, providing immediate limited-protection warnings with deterministic explanations.
- **Expected Behaviour:** When network connectivity is unavailable, Android client falls back to local heuristic analysis in `core-domain`, providing immediate limited-protection warnings with deterministic explanations.
- **Severity:** Medium
- **Dependencies:** Phase 08
- **Planned Solution:** Implement `OfflineHeuristicEngine` in `core-domain` matching high-risk regexes (KYC update links, PIN entry for credit lures).
- **Acceptance Criteria:** Scanning a scam message in airplane mode returns an offline risk verdict without network errors.
- **Implementation Status:** **Resolved**
- **Verification Evidence:** Implemented `OfflineHeuristicEngine` in `android/core-domain` covering 12 Indian scam scenarios (electricity disconnection, bank KYC, reward collect requests, micro-probes, OTP harvesting, fake jobs, malicious APKs, clean transactions, and conversational texts); integrated into `ScanRepository` offline fallback; verified with 13 tests in `OfflineHeuristicEngineTest` (13/13 passed).

---

### ISSUE-08: Absence of Database Schema Migrations (Alembic)
- **Affected Subsystem:** Database Layer
- **Relevant Files:** `backend/app/models/`, `backend/app/core/database.py`
- **Current Behaviour:** Alembic migration environment is initialized in `backend/alembic/` with baseline migration `891f7f97f5df_initial_schema_baseline.py` covering all 10 application tables. Database schema versions are tracked deterministically via `alembic_version`.
- **Expected Behaviour:** Alembic migrations are initialized and version-controlled with reproducible upgrade/downgrade scripts.
- **Severity:** Medium
- **Dependencies:** Phase 07
- **Planned Solution:** Initialize Alembic in `backend/alembic/` and generate baseline migration script.
- **Acceptance Criteria:** `alembic upgrade head` runs cleanly on fresh and existing databases.
- **Implementation Status:** **Resolved**
- **Verification Evidence:** Autogenerated `891f7f97f5df_initial_schema_baseline.py`; executed `alembic upgrade head`; verified schema baseline and migration script registration in `backend/tests/test_backend_database_phase07.py` (10/10 passed).

---

### ISSUE-09: Unauthenticated Admin Dashboard & Lack of Retrain Controls
- **Affected Subsystem:** Web Admin Telemetry (`dashboard/`)
- **Relevant Files:** `dashboard/src/App.tsx`, `dashboard/src/components/Navbar.tsx`, `dashboard/src/pages/Login.tsx`, `dashboard/src/pages/ModelManagement.tsx`, `dashboard/src/pages/AuditLogs.tsx`, `dashboard/src/services/auth.ts`, `dashboard/src/services/api.ts`
- **Current Behaviour:** The React dashboard enforces JWT authentication with a cyber-styled administrative login gate (`Login.tsx`). Dedicated Model Management page provides real-time model telemetry, empirical candidate comparison table (XGBoost vs Random Forest vs Logistic Regression), and asynchronous retraining trigger with polling progress bar. Audit Logs tab provides security audit logs with action filters and secure CSV export featuring formula injection defense (CWE-1236). Overview tab provides time-range filtering (`All Time`, `24 Hours`, `7 Days`, `30 Days`) and secure scan export.
- **Expected Behaviour:** Login gate protecting dashboard views, with dedicated screens for threat analytics, model comparison, and controlled retrain triggers.
- **Severity:** Medium
- **Dependencies:** Phase 02 (Auth APIs) & Phase 10
- **Planned Solution:** Add login view, JWT state management in React, and model management tab.
- **Acceptance Criteria:** Unauthenticated users see login screen; authenticated admins can trigger model retrain.
- **Implementation Status:** **Resolved**
- **Verification Evidence:** Implemented `Login.tsx`, `auth.ts`, `ModelManagement.tsx`, `AuditLogs.tsx`, and time-range filtering + CSV export in `Overview.tsx`; all 12 Vitest unit tests pass (`App.test.tsx`, `CsvExport.test.tsx`); production bundle builds cleanly with zero TypeScript errors (`tsc && vite build`).

---

### ISSUE-10: Incomplete CI/CD and Multi-Stage Containerization
- **Affected Subsystem:** DevOps & Deployment
- **Relevant Files:** `docker-compose.yml`, `.github/workflows/`
- **Current Behaviour:** No automated GitHub Actions workflow to validate Android JVM tests, backend pytest, and Vite build on push.
- **Expected Behaviour:** Reproducible CI workflow testing all subsystems and validating Docker build.
- **Severity:** Low
- **Dependencies:** Phase 12
- **Planned Solution:** Create `.github/workflows/ci.yml` and optimize Dockerfile for non-root production deployment.
- **Acceptance Criteria:** CI script executes lint, test, and build steps cleanly.
- **Implementation Status:** Open
- **Verification Evidence:** Pending Phase 12 verification.

---

### ISSUE-11: Root Directory Clutter & Stale Database Files
- **Affected Subsystem:** Repository Hygiene
- **Relevant Files:** Root workspace `D:\projects\CP2`
- **Current Behaviour:** Stale 0-byte `.db` files (`test.db`, `sms_shield.db`) and duplicate APK (`SMSShield-v1.0.0.apk`) exist at the root.
- **Expected Behaviour:** Root contains only canonical documentation, configuration, and latest build artifact; stale files removed after backup.
- **Severity:** Low
- **Dependencies:** Phase 00 Backup
- **Planned Solution:** Safely clean stale files in Phase 01 after confirming backups exist in `.backups/`.
- **Acceptance Criteria:** Workspace root is organized with no orphan zero-byte databases.
- **Implementation Status:** Open
- **Verification Evidence:** Pending Phase 01 cleanup.
