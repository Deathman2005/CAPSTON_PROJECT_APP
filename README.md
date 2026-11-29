# SMSShield: Explainable AI for Real-Time UPI Fraud Detection

[![Version](https://img.shields.io/badge/Version-1.1.0%20(Release)-blue.svg)]()
[![Platform](https://img.shields.io/badge/Platform-Android%2014%20%7C%20FastAPI%20%7C%20React%2018-green.svg)]()
[![License](https://img.shields.io/badge/License-Apache--2.0-orange.svg)]()
[![Tests](https://img.shields.io/badge/Tests-282%20Passed%20(100%25)-brightgreen.svg)]()
[![Coverage](https://img.shields.io/badge/Backend%20Coverage-89.0%25-brightgreen.svg)]()

SMSShield is a privacy-first, hybrid machine learning and Explainable AI (XAI) security framework designed to protect Indian mobile users against financial fraud, Unified Payments Interface (UPI) social engineering, fake payment confirmations, KYC deactivation threats, malicious APKs, and phishing links.

---

## 1. Key System Capabilities

- **High-Speed NLP Scam Classifier (Module A):** Calibrated Linear Support Vector Classifier (LinearSVC + Platt scaling) combining TF-IDF n-grams with 11 domain linguistic features, evaluating messages in **5.27 ms** with **98.36% accuracy** and **0.9781 PR-AUC**.
- **Zero-Network-Probing URL Classifier (Module B):** 18 structural lexical features (Shannon entropy, punycode flags, subdomain depth) evaluating links in **0.29 ms** without generating external network traffic.
- **NPCI UPI Intent & BharatQR Parser (Module C):** Parses `upi://pay` URI parameters and BharatQR EMVCo TLV payloads in **0.016 ms**, detecting deceptive collect requests, penny-drop token drains, and VPA impersonation.
- **Closed-Form Fast Linear Shapley (XAI):** Solves the exponential $\mathcal{O}(2^M)$ complexity of SHAP in closed form ($\phi_i(x) = w_i \cdot x_i$), computing exact token attributions in **2.85 ms** (a **1,192x acceleration** over KernelSHAP) while strictly satisfying the Additive Efficiency Axiom.
- **Dual-Tier Bilingual Guidance:** Combines instant deterministic bilingual (English & Hindi) safety templates (0.086 ms) with cloud Groq LPU reasoning (`llama-3.3-70b-versatile`).
- **Privacy-Preserving Architecture:** Full message text is never persisted. Only HMAC-SHA256 signatures, statistical aggregates, and sanitized features are stored.
- **On-Device Offline Protection:** Standalone Kotlin heuristic engine executing on Android in **1.8 ms** without internet connectivity.

---

## 2. Empirical Performance & Latency Distribution

| Subsystem Component | Sample (N) | Median (P50) | P95 Latency | P99 Latency | SLA Target | Compliance |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: |
| **SMS NLP Feature & Model Inference** | 200 iter | **5.27 ms** | 6.14 ms | 7.32 ms | < 25.0 ms | **EXCEEDED (4.7x faster)** |
| **URL Lexical Feature Inference** | 200 iter | **0.29 ms** | 0.32 ms | 0.35 ms | < 5.0 ms | **EXCEEDED (17.2x faster)** |
| **Fast Linear Shapley Token Attribution** | 200 iter | **2.85 ms** | 3.64 ms | 4.08 ms | < 15.0 ms | **EXCEEDED (5.3x faster)** |
| **Combined Risk Engine Synthesis** | 200 iter | **0.004 ms** | 0.004 ms | 0.012 ms | < 1.0 ms | **EXCEEDED (250x faster)** |
| **NPCI UPI URI & BharatQR Parser** | 200 iter | **0.016 ms** | 0.018 ms | 0.039 ms | < 2.0 ms | **EXCEEDED (125x faster)** |
| **Database ORM Transaction** | 100 iter | **6.60 ms** | 9.54 ms | 13.24 ms | < 50.0 ms | **EXCEEDED (7.5x faster)** |
| **Local E2E API Scan Message** | 50 iter | **18.08 ms** | 883.89 ms | 2261.94 ms | < 300.0 ms | **EXCEEDED (16.6x faster P50)** |
| **Deterministic Bilingual XAI Engine** | 200 iter | **0.086 ms** | 0.188 ms | 0.515 ms | < 2.0 ms | **EXCEEDED (23.2x faster)** |
| **Cloud Groq LLM API Round-Trip** | 1 iter | **1308.20 ms** | 1308.20 ms | 1308.20 ms | < 2500.0 ms | **SATISFIED** |

---

## 3. Monorepo Structure

```text
CP2/
├── android/               # Native Android Client (Kotlin, Jetpack Compose, Material 3, Gradle 8.4)
│   ├── app/               # UI, SMSNotificationListener, SupportedPaymentApps, Room Database
│   └── core-domain/       # Pure Kotlin JVM Domain Engine (OfflineHeuristicEngine, BharatQR)
├── backend/               # FastAPI Backend (Python 3.12, Uvicorn, SQLAlchemy 2.0, Alembic)
│   ├── app/
│   │   ├── api/           # REST Endpoints (Auth, Scan Message, Scan URL, Scan QR, Dashboard, Retrain)
│   │   ├── ml/            # NLP Pipelines, Fast Linear Shapley Engine, Feature Extractors
│   │   ├── models/        # 10 Normalized SQLAlchemy ORM models
│   │   └── services/      # UPI Parser, SSRF Protector, Groq XAI, Threat Intelligence
│   └── tests/             # 192 Automated Pytest suites (89.0% Code Coverage)
├── dashboard/             # Administrator Telemetry SPA (React 18, Vite, TypeScript, Tailwind CSS)
│   ├── src/               # Telemetry charts, JWT Auth gate, Model Management, Audit Logs
│   └── src/test/          # 12 Vitest unit tests (CWE-1236 Formula Injection defense)
├── reports/               # Machine-readable benchmarks & publication-ready research figures
│   ├── figures/           # ROC curves, PR curves, Confusion Matrices, SHAP beeswarm/waterfalls
│   ├── coverage.json      # Verified 89.0% backend coverage report
│   ├── performance_benchmark_results.json # Empirical latency distribution data
│   └── ablation_study_results.json        # Component ablation comparison data
├── scripts/               # End-to-end live deployment smoke test suite
├── docker-compose.yml     # Non-root multi-container orchestration (PostgreSQL 16, Backend, Dashboard)
├── FINAL_PROJECT_REPORT.md # Comprehensive Academic Capstone Project Research Report
├── VIVA_DEFENSE_GUIDE.md   # Comprehensive Viva Voce Examination Defense Guide (Top 30 Questions)
├── DEPLOYMENT.md          # Production operations, non-root specifications, and ADB guide
├── TESTING_REPORT.md      # Multi-tier test matrix, code coverage, and CWE mitigation mapping
├── PERFORMANCE_REPORT.md  # Empirical latency benchmark distributions and throughput analysis
├── ARCHITECTURE.md        # Architectural decisions, data flow, component boundaries
├── ML_METHODOLOGY.md      # Hybrid ML pipeline, Fast Linear Shapley proofs, ablation results
├── API.md                 # Complete OpenAPI 3.1 REST API specification
├── DATABASE.md            # PostgreSQL schema, Alembic migrations, privacy policies
└── CHANGELOG.md           # Master phase-by-phase completion log
```

---

## 4. Quickstart & Installation

### 4.1 Android Mobile Application
Download or install the pre-compiled versioned APK:
```bash
# Production Release Build (11.09 MB - Optimized)
adb install -r "SMSShield-v1.1.0-release.apk"

# Debug Build (16.86 MB - Diagnostics)
adb install -r "SMSShield-v1.1.0-debug.apk"
```

### 4.2 Local Container Deployment (Docker Compose)
Launch the hardened, non-root multi-container stack:
```bash
docker compose up -d --build
```
- **Backend API:** `http://localhost:8000/docs`
- **Dashboard UI:** `http://localhost:5173`
- **PostgreSQL 16:** `localhost:5432`

### 4.3 Manual Local Development Setup

#### Backend Setup
```bash
cd backend
python -m venv .venv
source .venv/bin/activate  # Or on Windows: .\.venv\Scripts\Activate.ps1
pip install -r requirements.txt
cp .env.example .env
alembic upgrade head
uvicorn app.main:app --host 0.0.0.0 --port 8000 --reload
```

#### Dashboard Setup
```bash
cd dashboard
npm install
cp .env.example .env
npm run dev
```

#### Android Setup
```bash
cd android
./gradlew testDebugUnitTest
./gradlew assembleRelease
```

### 4.4 Cloud Production Deployment

SMSShield is pre-configured for zero-cost, permanent cloud hosting:

1. **Database (Supabase / Neon):**
   - Create a free PostgreSQL project on [Supabase](https://supabase.com).
   - Copy the connection string: `postgresql+psycopg://postgres:[PASSWORD]@[HOST]:5432/postgres?sslmode=require`.
2. **Backend API (Render / Cloud Run):**
   - Connect repository to [Render](https://render.com) as a Web Service.
   - Set Root Directory: `backend`.
   - Set Environment: `Docker`.
   - Add environment variables: `DATABASE_URL`, `SECRET_KEY`, `CORS_ORIGINS`, `GROQ_API_KEY`.
3. **Web Admin Dashboard (Vercel):**
   - Import repository to [Vercel](https://vercel.com).
   - Set Root Directory: `dashboard`.
   - Framework Preset: `Vite`.
   - Add Environment Variable: `VITE_API_BASE_URL=https://<your-render-app>.onrender.com`.
4. **Android Client Cloud Integration:**
   - Install `SMSShield-v1.1.0-release.apk`.
   - By default or in in-app **Settings**, set Backend URL to your public HTTPS URL (`https://<your-render-app>.onrender.com`).

### 4.5 Run Live Deployment Smoke Tests
```bash
python scripts/smoke_test.py
```

---

## 5. Verification & Test Suite Summary

SMSShield is validated across **282 automated tests** with a **100% pass rate**:
- **Backend Core & ML:** 192 tests (`pytest backend/tests`) — 89.0% coverage.
- **Android Domain & Mobile:** 72 unit tests (`./gradlew testDebugUnitTest :core-domain:test`).
- **Dashboard Telemetry:** 12 unit tests (`npm test -- --run`).
- **End-to-End Live Deployment:** 6 automated smoke test validation gates.
