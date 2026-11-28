# SMSShield: Deployment, DevOps and Operations Guide

**Project Title:** Explainable AI for Real-Time UPI Fraud Detection: A Hybrid Machine Learning Framework  
**Application Name:** SMSShield  
**Evaluation Phase:** Phase 12 — Deployment, DevOps and Final APK  
**Target Release:** v1.1.0  
**Date:** November 2026  

---

## 1. Overview and Architecture

SMSShield is packaged across three coordinated deployment targets:
1. **Containerized Production Backend (FastAPI + Machine Learning Engine):** Powered by Python 3.12, Uvicorn/Gunicorn multi-worker ASGI processes, PostgreSQL 16 database, and Groq LPUs.
2. **Containerized Administrator Dashboard (React + Nginx):** Built with Node 20 and Vite, served via non-root unprivileged Nginx (`nginxinc/nginx-unprivileged:alpine`).
3. **Android Client Application (Kotlin + Jetpack Compose):** Shipped as optimized versioned standalone APKs (`SMSShield-v1.1.0-release.apk` and `SMSShield-v1.1.0-debug.apk`) supporting on-device offline heuristic inference and backend sync.

---

## 2. Security Hardening & Non-Root Execution

In compliance with the **CIS Docker Benchmark** and cloud security best practices, no container service in SMSShield executes as the root superuser.

### 2.1 Backend Non-Root User Specification
- **Base Image:** `python:3.12-slim`
- **User / Group:** `smsshield:smsshield`
- **UID / GID:** `10001:10001`
- **Shell:** `/sbin/nologin` (login disabled for reduced attack surface)
- **Directory Permissions:** `/app` ownership recursively assigned to `10001:10001`.
- **Healthcheck:** Standard non-root `curl` probe to `http://localhost:8000/api/v1/health`.

### 2.2 Dashboard Non-Root User Specification
- **Base Image:** `nginxinc/nginx-unprivileged:alpine`
- **User / Group:** `nginx:nginx`
- **UID / GID:** `101:101`
- **Listening Port:** `8080` (unprivileged high-order port avoiding root socket binds)
- **Host Port Forwarding:** Forwarded to host port `5173` via `docker-compose.yml`.

### 2.3 PostgreSQL Database Hardening
- **Base Image:** `postgres:16-alpine`
- **Persistence:** Dedicated Docker volume `postgres_data`.
- **Healthcheck:** `pg_isready -U ${POSTGRES_USER} -d ${POSTGRES_DB}`.

---

## 3. Docker Compose Orchestration

The complete server stack can be launched via a single command:

```bash
docker compose up -d --build
```

### Service Map
| Service Name | Container Name | Image / Context | Internal Port | Exposed Host Port | Non-Root User |
| :--- | :--- | :--- | :---: | :---: | :---: |
| `postgres` | `smsshield_postgres` | `postgres:16-alpine` | `5432` | `5432` | `postgres` (UID 70) |
| `backend` | `smsshield_backend` | `./backend` | `8000` | `8000` | `smsshield` (UID 10001) |
| `dashboard` | `smsshield_dashboard` | `./dashboard` | `8080` | `5173` | `nginx` (UID 101) |

### Environment Variables
Configure `.env` in the project root:
```ini
# PostgreSQL Settings
POSTGRES_USER=smsshield
POSTGRES_PASSWORD=smsshield_secure_production_password_2026
POSTGRES_DB=smsshield
POSTGRES_PORT=5432

# Backend Security
SECRET_KEY=production_jwt_signing_secret_minimum_32_characters_long
ADMIN_USERNAME=admin
ADMIN_PASSWORD=AdminSecurePassword2026!
ENVIRONMENT=production
DEBUG=false

# Cloud Explainable AI
GROQ_API_KEY=gsk_your_groq_production_api_key
GROQ_MODEL=llama-3.3-70b-versatile
GROQ_FALLBACK_MODEL=llama-3.1-8b-instant

# Threat Intelligence (Optional)
VIRUSTOTAL_API_KEY=
URLHAUS_API_KEY=
GOOGLE_SAFE_BROWSING_API_KEY=
```

---

## 4. Database Migrations (Alembic)

When bringing up a fresh PostgreSQL database, initialize schemas via Alembic:

```bash
# Enter backend directory or container
cd backend

# Run migrations to head
alembic upgrade head
```

The migration revision `891f7f97f5df_initial_schema_baseline.py` automatically provisions all 10 application tables:
- `scan_records`
- `url_scan_results`
- `threat_provider_results`
- `model_versions`
- `dataset_registry`
- `user_settings`
- `user_feedback`
- `admin_users`
- `audit_logs`
- `retrain_jobs`

---

## 5. Continuous Integration & DevOps Pipeline (GitHub Actions)

SMSShield incorporates a comprehensive multi-tier CI/CD workflow defined in `.github/workflows/ci.yml`.

### Workflow Stages:
1. **`backend-ci` (Python 3.12):**
   - Installs dependencies from `requirements.txt` and `requirements-dev.txt`.
   - Executes the complete 192-test `pytest` suite with `pytest-cov`.
   - Generates and uploads `reports/coverage.xml` ensuring > 85% coverage.
2. **`dashboard-ci` (Node 20):**
   - Executes `npm ci` cleanly.
   - Runs 12 `vitest` unit tests covering JWT auth and CWE-1236 CSV security.
   - Compiles production TypeScript bundle via `npm run build` and uploads artifacts.
3. **`android-ci` (JDK 17 & Android SDK):**
   - Runs 72 JUnit unit tests across `:core-domain` and `:app`.
   - Assembles `SMSShield-v1.1.0-release.apk` and `SMSShield-v1.1.0-debug.apk`.
   - Uploads compiled APKs as release artifacts.
4. **`docker-validation`:**
   - Validates `docker-compose.yml` syntax and service graph integrity.

---

## 6. Android Mobile Application Deployment

### 6.1 Versioned Release Artifacts
Compiled and available in the project root:
- **`SMSShield-v1.1.0-release.apk`** (~11.1 MB): Optimized production release APK with dead-code stripping, resource shrinking, and debug signing.
- **`SMSShield-v1.1.0-debug.apk`** (~16.9 MB): Debuggable build with detailed logcat logging for testing on emulators and physical devices.

### 6.2 Installation via Android Debug Bridge (ADB)
```bash
# Connect Android device via USB with Developer Mode & USB Debugging enabled
adb devices

# Install release APK
adb install -r SMSShield-v1.1.0-release.apk

# Grant Notification Listener permission for real-time background protection
# Settings -> Apps -> Special App Access -> Notification Access -> SMSShield (Allow)
```

---

## 7. Live Smoke Test and Verification

To verify a fresh deployment end-to-end, execute the included smoke test script:

```bash
python scripts/smoke_test.py
```

### Verified Smoke Test Gates:
1. **Health Probe:** Confirms ASGI application loop and live SELECT 1 database ping.
2. **Admin Authentication & RBAC:** Verifies credential verification, JWT issuance, and access to `/api/v1/dashboard/stats`.
3. **SMS Scam Inference Pipeline:** Evaluates electricity bill disconnection scam; validates statistical ML classification, probability, and XAI reasoning.
4. **URL Phishing Pipeline:** Evaluates URL lexical indicators, SSRF checks, and threat scoring.
5. **QR Code / UPI Pipeline:** Analyzes UPI intent QR code, validates payee VPA extraction and deception heuristics.
6. **Android APK Artifact Integrity:** Validates that `SMSShield-v1.1.0-release.apk` and `SMSShield-v1.1.0-debug.apk` exist with expected binary sizes.
