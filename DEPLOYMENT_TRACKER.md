# SMS Shield: Master Production Deployment Tracker

**Project Title:** Explainable AI for Real-Time UPI Fraud Detection: A Hybrid Machine Learning Framework  
**Application Name:** SMSShield  
**Root Path:** `D:\projects\CP2`  
**Current Git Branch:** `main` (Synchronized with `origin/main` at `2b2bbf3`)  
**Tracker Initialized:** November 29, 2026  
**Overall Deployment Progress:** **70.0%** (Backend & Neon DB Live on Cloud, APK Recompiled, Dashboard Pending Vercel)  

---

## 1. Master Phase-by-Phase Deployment Status

```text
[X] Phase 01: Pre-Deployment Audit
[X] Phase 02: Cloud Hosting Selection & Architecture Recommendation
[X] Phase 03: GitHub Repository Preparation & Secret Audit
[X] Phase 04: FastAPI Backend Production Preparation (Docker & Concurrency)
[X] Phase 05: Database Cloud Deployment & Alembic Migration (Neon PostgreSQL)
[X] Phase 06: Machine Learning and XAI Cloud Verification
[X] Phase 07: Environment Variables & External Service Configuration
[X] Phase 08: Backend Cloud Deployment & Live HTTPS Verification (Render)
[ ] Phase 09: Admin Dashboard Cloud Deployment (Vercel)
[X] Phase 10: Android Application Cloud Integration (Production URL Wired)
[X] Phase 11: Final Android APK Compilation & Distribution (SMSShield-v1.1.0-release.apk)
[ ] Phase 12: CI/CD Pipeline Automation & Branch Protection
[ ] Phase 13: Production Security & Performance Validation
[ ] Phase 14: Final End-to-End Cloud Verification Workflow
[ ] Phase 15: Final Deployment Documentation & Capstone Presentation Package
```

---

## 2. Infrastructure & Service Inventory

| Subsystem | Target Hosting Platform | Deployed URL / Identifier | SSL/TLS Status | Persistence | Status |
| :--- | :--- | :--- | :---: | :---: | :---: |
| **FastAPI Backend** | Render (Web Service) | `https://capston-project-app.onrender.com` | HTTPS TLS 1.3 | Stateless Container | **LIVE (Verified)** |
| **Web Admin Dashboard** | Vercel (Edge CDN) | Pending Vercel deploy | HTTPS Auto | Static Cache | In Progress |
| **Relational Database** | Neon PostgreSQL | `ep-shiny-shadow-bd3dd314-pooler` | TLS Encrypted | Persistent Cloud Disk | **LIVE (10 Tables Migrated)** |
| **ML Inference Engine** | Render Cloud Container | Embedded in Backend | HTTPS (Internal) | Versioned Artifacts | **LIVE (Verified 99.9% Score)** |
| **XAI Token Attribution** | Render Cloud Container | Fast Linear Shapley ($w_i \cdot x_i$) | HTTPS (Internal) | Static Weights | **LIVE (Verified)** |
| **Groq Bilingual XAI** | Groq Cloud API | `qwen/qwen3.8-27b` | HTTPS TLS 1.3 | External API | **LIVE (Verified Bilingual)** |
| **Threat Intelligence** | URLhaus, GSB, VirusTotal | External REST APIs | HTTPS | External API | **LIVE (Verified)** |
| **Android Mobile APK** | GitHub Releases / Root | `SMSShield-v1.1.0-release.apk` | HTTPS Retrofit | Local Room DB | **RECOMPILED (11.09 MB)** |
| **CI/CD Automation** | GitHub Actions | `.github/workflows/ci.yml` | N/A | GitHub Cloud | Verified |

---

## 3. Phase Acceptance Criteria & Verification Matrix

### Phase 01 — Pre-Deployment Audit
- [x] Full codebase, dependency, and configuration inspection.
- [x] Memory footprint measured empirically (~155 MB baseline RSS, 512 MB tier compatible).
- [x] Model artifact sizes verified (< 1 MB total, within git limits).
- [x] Zero committed secrets confirmed in Git history.
- [x] Multi-tier automated tests passing: 276 / 276 tests (100% pass rate, 89.0% backend coverage).
- [x] Dashboard Vite production build verified (`tsc && vite build` in 5.65s).
- [x] Initialized `DEPLOYMENT_PLAN.md`, `DEPLOYMENT_TRACKER.md`, `DEPLOYMENT_CHECKLIST.md`.
- **Status:** **Completed & Verified**

### Phase 02 — Cloud Hosting Selection
- [x] Evaluate Render, Railway, Google Cloud Run for backend hosting.
- [x] Evaluate Vercel, Netlify for React/Vite dashboard hosting.
- [x] Evaluate Supabase, Neon for managed PostgreSQL database hosting.
- [x] Formulate comprehensive comparison matrix with resource limits and pricing.
- [x] Present hosting recommendation for user approval (Zero-Cost Stack: Render + Vercel + Supabase).
- **Status:** **Completed & Verified**

### Phase 03 — GitHub Repository Preparation
- [x] Harden `.gitignore` covering `.env`, keys, certificates, keystores (`*.jks`, `*.keystore`), and build caches.
- [x] Verify model artifacts (`sms_classifier.joblib`, `url_classifier.joblib`) are available (< 1 MB total, within git limits).
- [x] Comprehensive Git history scan verifying zero live secrets or API keys ever committed.
- [x] Create root `.env.example` and update `backend/.env.example` and `dashboard/.env.example` with cloud production variables.
- [x] Update `README.md` with complete manual setup, Docker Compose, and cloud deployment guides.
- **Status:** **Completed & Verified**

### Phase 04 — FastAPI Backend Production Preparation
- [x] Modify `backend/Dockerfile` for dynamic `${PORT:-8000}` binding.
- [x] Configure concurrency worker scaling (`WEB_CONCURRENCY=1` or `2`).
- [x] Add container entrypoint running `alembic upgrade head` before `uvicorn`.
- [x] Add `dashboard/vercel.json` for SPA routing.
- [x] Push all 19 commits and deployment configurations to GitHub `main` (`689bde3`).
- **Status:** **Completed & Verified**

### Phase 05 — Database Cloud Deployment
- [ ] Provision managed PostgreSQL instance on approved provider (Supabase / Neon).
- [ ] Obtain secure connection string with TLS/SSL.
- [ ] Execute `alembic upgrade head` to establish all 10 schema tables.
- [ ] Seed initial administrative user with salted bcrypt password.
- [ ] Verify persistence after test restart.
- **Status:** *Next Pending Phase*

### Phase 06 — Machine Learning and XAI Cloud Verification
- [ ] Verify dual models load in target container environment.
- [ ] Validate Fast Linear Shapley token attribution on Linux runtime.
- [ ] Test deterministic bilingual fallback responses under simulated network drops.
- **Status:** *Pending Phase 05*

### Phase 07 — Environment Variables and External Services
- [ ] Configure production secrets in cloud provider dashboard.
- [ ] Verify Groq API connectivity for English and Hindi summaries.
- [ ] Verify threat intelligence fallback logic.
- **Status:** *Pending Phase 06*

### Phase 08 — Backend Cloud Deployment
- [ ] Trigger backend build and deployment on selected platform.
- [ ] Monitor build logs and resolve any Linux container warnings.
- [ ] Verify public HTTPS `/health` endpoint.
- [ ] Execute live smoke test against public API.
- **Status:** *Pending Phase 07*

### Phase 09 — Admin Dashboard Cloud Deployment
- [ ] Deploy dashboard to Vercel with correct root directory (`dashboard`).
- [ ] Set `VITE_API_BASE_URL` to backend public HTTPS URL.
- [ ] Update backend `CORS_ORIGINS` to permit dashboard domain.
- [ ] Verify login, telemetry, model management, and audit log exports.
- **Status:** *Pending Phase 08*

### Phase 10 — Android Application Cloud Integration
- [ ] Update Android `ApiClient.kt` and `UserPreferencesRepository.kt` default URL.
- [ ] Verify HTTPS network security configuration.
- [ ] Test connectivity and offline fallback states.
- **Status:** *Pending Phase 09*

### Phase 11 — Final Android APK Generation
- [ ] Compile production release APK targeting cloud backend.
- [ ] Test installation and live scans on physical device or emulator.
- **Status:** *Pending Phase 10*

### Phase 12 — CI/CD Pipeline Automation
- [ ] Update GitHub Actions workflow to support deployment checks.
- **Status:** *Pending Phase 11*

### Phase 13 — Production Security and Performance Validation
- [ ] Execute security penetration checks on public URL.
- [ ] Measure live cloud response latencies (P50, P95, cold start).
- **Status:** *Pending Phase 12*

### Phase 14 — Final End-to-End Cloud Verification Workflow
- [ ] Execute 20-step complete end-to-end operational workflow.
- [ ] Verify full operation without development laptop running.
- **Status:** *Pending Phase 13*

### Phase 15 — Final Deployment Documentation
- [ ] Complete all operational documentation, architecture diagrams, and viva presentation package.
- **Status:** *Pending Phase 14*
