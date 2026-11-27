# Master Capstone Implementation Plan

**Project:** Explainable AI for Real-Time UPI Fraud Detection: A Hybrid Machine Learning Framework  
**Author:** Antigravity Senior Engineering & Research Advisory  
**Target Directory:** `D:\projects\CP2`  
**Baseline Date:** November 28, 2026  
**Execution Strategy:** Phase-by-Phase verification with strict regression testing.

---

## High-Level Execution Roadmap

```mermaid
flowchart TD
    P00[Phase 00: Audit & Baseline Backup] --> P01[Phase 01: Stabilization & Test Isolation]
    P01 --> P02[Phase 02: Security & Privacy Hardening]
    P02 --> P03[Phase 03: Dataset Engineering & Scaling]
    P03 --> P04[Phase 04: ML & XGBoost Development]
    P04 --> P05[Phase 05: Official SHAP & XAI Validation]
    P05 --> P06[Phase 06: UPI Fraud Detection Enhancements]
    P06 --> P07[Phase 07: Backend & Alembic Migrations]
    P07 --> P08[Phase 08: Android Core & Notification Expansion]
    P08 --> P09[Phase 09: Android Compose UI & Accessibility]
    P09 --> P10[Phase 10: Admin Dashboard & Auth Controls]
    P10 --> P11[Phase 11: End-to-End Testing & Latency Benchmarks]
    P11 --> P12[Phase 12: Containerization, CI/CD & Final APK]
    P12 --> P13[Phase 13: Academic Documentation & Research Figures]
    P13 --> P14[Phase 14: Final Completion Matrix & Capstone Delivery]
```

---

## Detailed Phase Breakdown

### Phase 00 — Complete Pre-Implementation Audit and Backup
- **Goal:** Comprehensive repository inspection, baseline test execution, and safe preservation of all working artifacts.
- **Key Tasks:**
  1. Create full backups of active databases, model artifacts, CSV datasets, and APKs in `.backups/baseline_phase00_20261128/`.
  2. Create tracking documents: `PROJECT_COMPLETION_TRACKER.md`, `IMPLEMENTATION_PLAN.md`, `CHANGELOG.md`, `KNOWN_ISSUES.md`.
  3. Run baseline test suites across Android core-domain, Web dashboard, and Backend.
  4. Record actual baseline pass/fail counts and environment constraints.
- **Acceptance Criteria:** Backups verified, Git branch `task/phase-00-audit-and-baseline` active, baseline inventory established.

---

### Phase 01 — Codebase Stabilization and Bug Fixes
- **Goal:** Resolve SQLite database lock contention and establish clean test isolation.
- **Key Tasks:**
  1. Refactor `backend/tests/conftest.py` to use an isolated in-memory SQLite database (`sqlite:///:memory:`) with `StaticPool` and FastAPI `dependency_overrides`.
  2. Fix module-level `TestClient` instantiations in test files.
  3. Safely remove 0-byte orphan databases (`test.db`, root `sms_shield.db`).
  4. Ensure all backend pytest suites execute without deadlocks while the dev server is active.
- **Acceptance Criteria:** `pytest tests` passes 100% without timeouts or database locking.

---

### Phase 02 — Security and Privacy Hardening
- **Goal:** Protect administrative endpoints, enforce rate limiting, and audit privacy bounds.
- **Key Tasks:**
  1. Implement Admin JWT Authentication (`/api/v1/auth/login`) with Argon2id / bcrypt password hashing.
  2. Protect `/api/v1/ml/retrain`, `/api/v1/dashboard/*`, and model management routes.
  3. Integrate `slowapi` rate limiting on `/api/v1/scan/*` (30 req/min) and `/api/v1/auth/*` (5 req/min).
  4. Validate SSRF protection with comprehensive regression tests against IPv6 and DNS rebinding.
  5. Audit sensitive parameter redaction (OTP, PIN, card numbers) before Groq API dispatch.
- **Acceptance Criteria:** Unauthenticated admin requests return 401; flood requests trigger 429; SSRF regression tests pass.

---

### Phase 03 — Dataset Engineering and Data Quality
- **Goal:** Clean, deduplicate, and expand training corpora to support genuine generalization.
- **Key Tasks:**
  1. Audit `datasets/1_SMS_Shield_Indian_Fintech_Corpus.csv` (119 records) and `datasets/4_Master_Combined_SMS_Fraud_Dataset.csv` (5,279 records).
  2. Partition into stratified Train (70%), Validation (15%), and Test (15%) splits with zero template leakage.
  3. Generate versioned dataset manifests (`dataset_manifest_v2.json`) with class distributions and checksums.
  4. Document distinct datasets for SMS text vs. URL lexical classification.
- **Acceptance Criteria:** Cleaned, leak-free datasets partitioned and versioned with documented provenance.

---

### Phase 04 — Complete Machine Learning Development
- **Goal:** Train, tune, and evaluate candidate models on expanded data; resolve XGBoost discrepancy.
- **Key Tasks:**
  1. Module A (SMS Text): Evaluate Complement Naive Bayes, Calibrated Logistic Regression, Linear SVC, Random Forest, and LightGBM/XGBoost text baselines.
  2. Module B (URL Lexical): Train and benchmark genuine `xgboost.XGBClassifier`, `RandomForestClassifier`, and `LogisticRegression` on 18 lexical features.
  3. Calculate comprehensive metrics: Accuracy, Precision, Recall, F1, ROC-AUC, PR-AUC, Confusion Matrix, and Brier Score.
  4. Implement model versioning and controlled artifact serialization (preventing immediate unverified overwrite).
- **Acceptance Criteria:** Genuine XGBoost model trained and compared; independent test set metrics reported; winner versioned.

---

### Phase 05 — Complete Explainable AI (XAI) Development
- **Goal:** Integrate official `shap` library for research benchmarking and validate real-time token attribution.
- **Key Tasks:**
  1. Integrate official `shap` (LinearExplainer and TreeExplainer) for offline evaluation.
  2. Generate actual SHAP summary plots, beeswarm plots, and waterfall plots for the research report.
  3. Mathematically validate that real-time token attribution $w_i \cdot x_i$ faithfully represents linear Shapley values.
  4. Validate Groq LLM bilingual generation (`qwen/qwen3.8-27b`) with prompt injection defense and deterministic fallback.
- **Acceptance Criteria:** Real SHAP visualization figures generated; token attribution offsets verified in Android preview; deterministic fallback operational.

---

### Phase 06 — Complete UPI Fraud Detection
- **Goal:** Enhance UPI deep-link risk analysis and expand scam pattern detection.
- **Key Tasks:**
  1. Expand `UpiIntentParser` to validate all NPCI URI parameters (`pa`, `pn`, `mc`, `tr`, `tn`, `am`, `cu`, `mode`).
  2. Enhance `UpiRiskAnalyzer` with collect-request detection ("requested money from you") and debit-credit lure rules.
  3. Add standalone UPI VPA regex extractor for plain SMS and shared text.
  4. Add user feedback endpoint (`/api/v1/scan/feedback`) with quarantine for false positives/negatives.
- **Acceptance Criteria:** Malicious UPI QR and collect-request samples correctly flagged with actionable warnings.

---

### Phase 07 — Complete Backend and Database Development
- **Goal:** Initialize Alembic migrations, complete API schemas, and optimize concurrency.
- **Key Tasks:**
  1. Initialize Alembic migration environment (`backend/alembic/`) with baseline schema.
  2. Add database models for Admin Users, Audit Logs, and User Feedback.
  3. Implement asynchronous background task tracking for model retraining.
  4. Document all endpoints in accordance with OpenAPI 3.1 specifications.
- **Acceptance Criteria:** `alembic upgrade head` executes cleanly; async training jobs report status; admin audit logging verified.

---

### Phase 08 — Complete Android Application Development
- **Goal:** Expand notification monitoring to UPI apps and implement offline protection heuristics.
- **Key Tasks:**
  1. Add opt-in payment application monitoring (`Google Pay`, `PhonePe`, `Paytm`) in `SupportedPaymentApps.kt`.
  2. Implement `OfflineHeuristicEngine` in `android/core-domain` for network-disconnected scam detection.
  3. Improve `SMSNotificationListener` service lifecycle, battery optimization, and error recovery.
  4. Ensure Scan Before Pay user workflow displays clear risk indicators before opening UPI apps.
- **Acceptance Criteria:** Android unit tests pass; offline mode returns heuristic warnings; payment app notification parsing verified.

---

### Phase 09 — Complete Android Frontend and UI/UX
- **Goal:** Enhance Jetpack Compose screens, add accessibility descriptors, and improve state indicators.
- **Key Tasks:**
  1. Implement distinct protection states (Fully Protected, Limited/Offline, Permission Required, Backend Unavailable).
  2. Add TalkBack accessibility descriptions and high-contrast indicators on `ExplainableAiView.kt`.
  3. Implement History Screen search, filtering, and single-item deletion.
  4. Wire up all Settings Screen toggles to AndroidX DataStore preferences.
- **Acceptance Criteria:** All Compose screens functional with zero placeholder buttons; accessibility audit clean.

---

### Phase 10 — Complete Admin Dashboard
- **Goal:** Implement secure authentication and administrative controls in the React dashboard.
- **Key Tasks:**
  1. Create Login page and JWT session management in React/Vite dashboard.
  2. Implement Model Management tab displaying versioned models, candidate comparisons, and retrain triggers.
  3. Implement Threat Analytics charts with time-range filtering.
  4. Implement secure CSV export with formula injection prevention (`=` prefix sanitization).
- **Acceptance Criteria:** Dashboard requires login; retraining can be monitored; telemetry charts display live SQLite data.

---

### Phase 11 — Complete Testing, Validation and Performance
- **Goal:** Comprehensive end-to-end testing, security penetration tests, and latency benchmarking.
- **Key Tasks:**
  1. Execute complete test suite targeting > 85% backend coverage.
  2. Benchmark inference latencies (NLP model, URL model, Token attribution, Groq LLM, Threat feeds).
  3. Run security tests: auth bypass attempts, rate-limit triggers, SSRF attacks, and prompt injection inputs.
  4. Compile `TESTING_REPORT.md` and `PERFORMANCE_REPORT.md`.
- **Acceptance Criteria:** All automated tests pass; benchmarks confirm sub-50ms local inference; security checks pass.

---

### Phase 12 — Deployment, DevOps and Final APK
- **Goal:** Reproducible multi-stage Docker deployment, GitHub Actions CI, and clean production APK.
- **Key Tasks:**
  1. Optimize `Dockerfile` and `docker-compose.yml` for non-root execution.
  2. Create GitHub Actions CI workflow (`.github/workflows/ci.yml`) validating Backend, Android JVM, and Dashboard builds.
  3. Compile final versioned Android APK (`SMSShield-v1.1.0-release.apk` / `debug.apk`).
- **Acceptance Criteria:** Docker container boots and passes `/health`; CI workflow valid; Android APK builds and installs cleanly.

---

### Phase 13 — Academic Research and Documentation
- **Goal:** Update all documentation, generate empirical research figures, and align presentation claims.
- **Key Tasks:**
  1. Generate genuine empirical research plots (ROC curves, PR curves, Confusion Matrices, SHAP beeswarm).
  2. Conduct component ablation study (SMS only vs. URL only vs. Threat intel vs. Hybrid).
  3. Update `ARCHITECTURE.md`, `ML_METHODOLOGY.md`, `SECURITY.md`, `PRIVACY.md`, `API.md`.
  4. Compile `FINAL_PROJECT_REPORT.md` and presentation defense cheat sheet.
- **Acceptance Criteria:** All academic claims match codebase implementation; research plots generated from real evaluation data.

---

### Phase 14 — Final Project Completion Audit
- **Goal:** Comprehensive final audit, completion matrix verification, and sign-off.
- **Key Tasks:**
  1. Execute final end-to-end repository audit.
  2. Generate final completion matrix covering all subsystems.
  3. Verify that all mandatory acceptance criteria are satisfied without placeholders.
- **Acceptance Criteria:** 100% verified completion matrix; project ready for final capstone viva/demonstration.
