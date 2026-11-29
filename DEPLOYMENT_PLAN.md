# SMS Shield — Master Production Cloud Deployment Plan

**Project Title:** Explainable AI for Real-Time UPI Fraud Detection: A Hybrid Machine Learning Framework  
**Application Name:** SMSShield  
**Document Version:** 1.0.0  
**Target Architecture:** Multi-Tier Hybrid Cloud (Public Backend API, Global Edge Dashboard, Managed Persistent Database, Release Android APK)  
**Author:** Senior DevOps & Cloud Infrastructure Advisory  
**Date:** November 29, 2026  

---

## 1. Primary Deployment Objectives

1. **Public HTTPS Backend:** Deploy the FastAPI application to a secure, public HTTPS endpoint accessible 24/7 without requiring the developer's laptop to run.
2. **Persistent Cloud Database:** Connect the backend to a managed PostgreSQL database (or persistent volume) so that scan records, admin accounts, audit logs, and retraining jobs survive redeployments and container restarts.
3. **Global Edge Dashboard:** Deploy the React 18 / Vite / Tailwind admin dashboard to a global CDN (e.g., Vercel / Netlify) with custom domain support and HTTPS.
4. **Cloud-Verified Machine Learning & XAI:** Ensure dual ML models (SMS NLP + URL Lexical), Fast Linear Shapley attribution, and bilingual Groq LLM explanations function seamlessly in the cloud runtime.
5. **Production Android APK:** Update the native Android mobile app to connect by default to the deployed HTTPS backend, compile a release demonstration APK (`SMSShield-v1.1.0-release.apk`), and verify end-to-end device functionality.
6. **Cost Optimization:** Prioritize **free-tier, zero-cost, or extremely affordable** cloud hosting suitable for a final-year academic capstone demonstration.

---

## 2. Multi-Tier Target Cloud Architecture

```mermaid
flowchart TD
    subgraph Client Tier
        APK["Android Mobile App (v1.1.0 APK)<br/>Physical Device / Emulator"]
        Browser["Admin Web Browser<br/>(Desktop / Mobile)"]
    end

    subgraph Edge & Frontend Tier
        Vercel["Vercel Global Edge Network<br/>(React 18 / Vite / Tailwind Dashboard)<br/>HTTPS: https://smsshield-dashboard.vercel.app"]
    end

    subgraph Application & Compute Tier
        CloudBackend["FastAPI Container Runtime<br/>(Render / Cloud Run / Railway)<br/>HTTPS: https://smsshield-api.onrender.com<br/>• Dual ML Inference (SMS & URL)<br/>• Fast Linear Shapley XAI<br/>• SlowAPI Rate Limiting<br/>• JWT Authentication & RBAC"]
    end

    subgraph External & Managed Services Tier
        CloudDB[("Managed Cloud PostgreSQL<br/>(Supabase / Neon / Render Postgres)<br/>10 Relational Tables & Alembic Migrations")]
        GroqAPI["Groq Cloud LLM API<br/>(Qwen 2.5 32B / Llama 3.3 70B)<br/>Bilingual Reasoning (EN + HI)"]
        ThreatIntel["Threat Intelligence Feeds<br/>(URLhaus, Google Safe Browsing, VirusTotal)"]
    end

    APK -->|"HTTPS REST API (/api/v1/scan/*)"| CloudBackend
    Browser -->|"HTTPS Static Web"| Vercel
    Vercel -->|"HTTPS REST API with CORS"| CloudBackend
    CloudBackend -->|"TLS Connection Pool"| CloudDB
    CloudBackend -->|"HTTPS Async Client"| GroqAPI
    CloudBackend -->|"HTTPS Threat Feeds"| ThreatIntel
```

---

## 3. Phase-by-Phase Deployment Roadmap

```mermaid
flowchart LR
    P01[Phase 01: Pre-Deployment Audit] --> P02[Phase 02: Hosting Selection]
    P02 --> P03[Phase 03: GitHub Prep]
    P03 --> P04[Phase 04: Backend Prep]
    P04 --> P05[Phase 05: Database Deploy]
    P05 --> P06[Phase 06: ML & XAI Cloud]
    P06 --> P07[Phase 07: Env & Secrets]
    P07 --> P08[Phase 08: Backend Deploy]
    P08 --> P09[Phase 09: Dashboard Deploy]
    P09 --> P10[Phase 10: Android Config]
    P10 --> P11[Phase 11: Final APK]
    P11 --> P12[Phase 12: CI/CD Pipeline]
    P12 --> P13[Phase 13: Security & Perf]
    P13 --> P14[Phase 14: E2E Cloud Test]
    P14 --> P15[Phase 15: Final Docs]
```

### Phase Details

1. **Phase 01 — Pre-Deployment Audit:**
   - Audit codebase, configurations, dependencies, artifact sizes, and empirical memory.
   - Run multi-tier automated test regression.
   - Establish baseline documentation (`DEPLOYMENT_PLAN.md`, `DEPLOYMENT_TRACKER.md`, `DEPLOYMENT_CHECKLIST.md`).

2. **Phase 02 — Cloud Hosting Selection:**
   - Evaluate Render, Railway, Google Cloud Run, Vercel, Supabase, Neon.
   - Measure memory requirements (155 MB baseline RSS, 512 MB tier compatibility).
   - Formulate hosting comparison table and recommendations for user approval.

3. **Phase 03 — GitHub Repository Preparation:**
   - Audit `.gitignore` for secrets, keystores, and credentials.
   - Confirm model artifacts (`.joblib`) are within GitHub limits (< 1 MB total).
   - Prepare `.env.example` with complete variable descriptions.

4. **Phase 04 — FastAPI Backend Production Preparation:**
   - Add dynamic `$PORT` binding in Dockerfile / startup entrypoint.
   - Tune worker concurrency (`WEB_CONCURRENCY=1` or `2`) for 512 MB memory envelopes.
   - Configure automatic migration execution (`alembic upgrade head`) on container boot.
   - Enforce trusted proxy headers, rate limiting, and defensive security headers.

5. **Phase 05 — Database Deployment:**
   - Provision free managed PostgreSQL instance (Supabase or Neon).
   - Configure SSL/TLS pooled connection string.
   - Run Alembic baseline migration `891f7f97f5df` creating all 10 schema tables.
   - Seed initial administrator credentials with bcrypt hashing.

6. **Phase 06 — Machine Learning and XAI Cloud Verification:**
   - Verify cloud environment loads `sms_classifier.joblib` (154 KB) and `url_classifier.joblib` (2 KB).
   - Verify Fast Linear Shapley attribution ($w_i \cdot x_i$) on Linux container runtime.
   - Test bilingual fallback templates and verify feature extraction pipelines.

7. **Phase 07 — Environment Variables and External Services:**
   - Compile comprehensive list of required cloud environment variables.
   - Verify Groq API connectivity and threat intelligence feed fallbacks.
   - Configure secure production secrets (JWT `SECRET_KEY`, admin credentials).

8. **Phase 08 — Backend Cloud Deployment:**
   - Deploy Dockerized FastAPI backend to chosen provider (e.g. Render / Cloud Run).
   - Verify live HTTPS health endpoint (`/health` and `/api/v1/health`).
   - Validate live REST endpoints with synthetic test payloads.

9. **Phase 09 — Admin Dashboard Deployment:**
   - Deploy React/Vite dashboard to Vercel with SPA routing rules.
   - Set `VITE_API_BASE_URL` to the public backend HTTPS URL.
   - Update backend `CORS_ORIGINS` to permit the dashboard origin.
   - Verify login, telemetry, model management, and audit log CSV export.

10. **Phase 10 — Android Application Cloud Integration:**
    - Update `ApiClient.kt` and `UserPreferencesRepository.kt` default backend URL to production HTTPS.
    - Verify Android network security configuration for HTTPS certificate validation.
    - Validate offline detection and graceful backend-unavailable indicators.

11. **Phase 11 — Final Android APK Generation:**
    - Bump version code if required and compile production release APK.
    - Verify release APK size (~11 MB) and test installation on Android device/emulator.
    - Verify live end-to-end scanning against the deployed cloud backend.

12. **Phase 12 — CI/CD and Automated Deployment:**
    - Review `.github/workflows/ci.yml` for automated testing and build checks.
    - Configure automated deploy triggers upon push to `main` branch.

13. **Phase 13 — Production Security and Performance Validation:**
    - Audit OWASP API Top 10, CWE-287/306, CWE-918 (SSRF), CWE-79/89/116 (Prompt Injection), CWE-1236.
    - Measure live cloud latency percentiles (P50, P95, cold start).
    - Document free-tier sleep / wake behavior.

14. **Phase 14 — Final End-to-End Cloud Testing:**
    - Execute 20-step complete end-to-end operational workflow.
    - Verify independent operation without development laptop running.

15. **Phase 15 — Final Deployment Documentation:**
    - Create comprehensive operational guides, cloud architecture diagrams, backup/restore instructions, and presentation defense cheat sheet.

---

## 4. Key Configuration Changes Required

| Component | File | Current Value | Production Value | Purpose |
| :--- | :--- | :--- | :--- | :--- |
| **Backend Dockerfile** | `backend/Dockerfile` | `uvicorn ... --port 8000 --workers 4` | `sh -c "alembic upgrade head && uvicorn app.main:app --host 0.0.0.0 --port ${PORT:-8000} --workers ${WEB_CONCURRENCY:-1}"` | Dynamic port binding, auto-migration, memory safety (< 512 MB) |
| **Backend Settings** | `backend/app/core/config.py` | `DATABASE_URL` (SQLite) | `DATABASE_URL` (Cloud Postgres via env) | Permanent cross-restart persistence |
| **Backend Settings** | `backend/app/core/config.py` | `CORS_ORIGINS` (localhost) | `CORS_ORIGINS` (Vercel dashboard domain via env) | Cross-origin dashboard access |
| **Dashboard API** | `dashboard/.env` | `http://localhost:8000` | `https://<deployed-backend-url>` | Cloud backend routing |
| **Android Client** | `android/.../ApiClient.kt` | `http://10.0.2.2:8000/` | `https://<deployed-backend-url>/` | Default cloud connectivity |
| **Android Prefs** | `android/.../UserPreferencesRepository.kt` | `http://10.0.2.2:8000` | `https://<deployed-backend-url>` | Default cloud connectivity |

---

## 5. Security & Privacy Constraints

1. **Zero Secret Leakage:** No API keys, database passwords, or JWT secrets will be committed to Git. All secrets are configured strictly through hosting provider dashboard environment variables.
2. **Authentication Enforced:** Admin authentication, bcrypt hashing, and JWT validation remain active in cloud environments.
3. **SSRF Defense Active:** Outbound network probes remain locked to private/metadata IP blacklists and restricted ports.
4. **Privacy Enforced:** Zero SMS permissions (`READ_SMS`), opt-in notification monitoring, and zero raw SMS text storage in the cloud database (cryptographic SHA-256 hashes only).
