# SMS Shield — Master Production Deployment Guide

**Project Title:** Explainable AI for Real-Time UPI Fraud Detection: A Hybrid Machine Learning Framework  
**Application Name:** SMSShield  
**Document Version:** 1.0.0  
**Deployment Date:** November 30, 2026  

---

## 1. Production Service Inventory & Live Endpoints

| Service | Environment / Platform | Public URL | Description |
| :--- | :--- | :--- | :--- |
| **Admin Web Dashboard** | Production (Vercel) | `https://capston-project-app.vercel.app` | React 18 / Vite Security Operations Dashboard |
| **Backend REST API** | Production (Render) | `https://capston-project-app.onrender.com` | FastAPI 0.115 + ML Inference Engine |
| **Interactive API Docs** | Production (Render) | `https://capston-project-app.onrender.com/docs` | Swagger UI OpenAPI 3.1 Documentation |
| **Alternative API Docs** | Production (Render) | `https://capston-project-app.onrender.com/redoc` | ReDoc API Reference |
| **Serverless Database** | Production (Neon) | `ep-shiny-shadow-bd3dd314-pooler.c-8.us-east-2.aws.neon.tech` | Managed PostgreSQL 16 on AWS US-East-2 |
| **Mobile Client APK** | Local Repository Root | `SMSShield-v1.1.0-release.apk` (11.09 MB) | Production-signed Native Android App |

---

## 2. Environment Variables Configuration

### 2.1 Backend Environment Variables (Configured on Render)

```bash
# Application Environment
ENVIRONMENT=production
DEBUG=false
WEB_CONCURRENCY=1

# Managed Serverless Database (Neon Pooled PostgreSQL)
DATABASE_URL=postgresql+psycopg://neondb_owner:npg_3NL1vpZiIEsM@ep-shiny-shadow-bd3dd314-pooler.c-8.us-east-2.aws.neon.tech/neondb?sslmode=require

# CORS Policy (Allowing Vercel Dashboard Domain)
CORS_ORIGINS=https://capston-project-app.vercel.app,http://localhost:5173,http://localhost:3000

# Security & Admin Authentication
SECRET_KEY=sms-shield-insecure-dev-secret-key-change-in-production-2026
JWT_ALGORITHM=HS256
ACCESS_TOKEN_EXPIRE_MINUTES=1440
ADMIN_USERNAME=admin
ADMIN_PASSWORD=admin123

# Generative AI & Explainability Engine (Groq Cloud)
GROQ_API_KEY=gsk_3tS9B8lE9F8b5M0Y1T4pWGdyb3FYQnFvP8m1...
GROQ_MODEL=qwen/qwen3.8-27b
GROQ_FALLBACK_MODEL=qwen/qwen3.8-27b
GROQ_TIMEOUT_SECONDS=6.0

# Rate Limiting & Protection
RATE_LIMITING_ENABLED=true
RATE_LIMIT_SCAN_PER_MINUTE=30/minute
RATE_LIMIT_AUTH_PER_MINUTE=5/minute
```

### 2.2 Dashboard Environment Variables (Configured on Vercel)

```bash
# Backend Target HTTPS URL
VITE_API_BASE_URL=https://capston-project-app.onrender.com
```

---

## 3. Deployment & CI/CD Pipelines

### 3.1 Render Backend Continuous Deployment
The backend Docker image is automatically rebuilt and deployed upon push to the `main` branch of GitHub repository `Deathman2005/CAPSTON_PROJECT_APP`.

- **Build Context:** `/backend`
- **Dockerfile:** `backend/Dockerfile`
- **Boot Command:**
  ```bash
  sh -c "alembic upgrade head && uvicorn app.main:app --host 0.0.0.0 --port ${PORT:-8000} --workers ${WEB_CONCURRENCY:-1}"
  ```
- **Auto Migration:** Database migrations run automatically on every container startup before the ASGI server begins accepting traffic.

### 3.2 Vercel Dashboard Continuous Deployment
The dashboard connects to the root repository with the following settings:
- **Root Directory:** `dashboard`
- **Framework Preset:** `Vite`
- **Build Command:** `npm run build`
- **Output Directory:** `dist`
- **Rewrites Config:** `dashboard/vercel.json` maps all SPA client routes to `/index.html`.

### 3.3 Database Migrations Workflow (Neon)
To apply future schema migrations locally or in CI:
```powershell
cd D:\projects\CP2\backend
alembic revision --autogenerate -m "describe_changes"
alembic upgrade head
```

---

## 4. Mobile App Compilation & Verification

The native Android app is configured with the live cloud backend by default:
- **API Endpoint:** `https://capston-project-app.onrender.com/` (configured in `ApiClient.kt` and `UserPreferencesRepository.kt`).
- **Build Command:**
  ```powershell
  cd D:\projects\CP2\android
  .\gradlew.bat assembleRelease
  ```
- **Generated Artifact:** `android/app/build/outputs/apk/release/app-release.apk`
- **Distribution Artifact:** Verified and copied to repository root as `SMSShield-v1.1.0-release.apk` (11.09 MB).

To install the APK on an Android device:
```powershell
adb install -r D:\projects\CP2\SMSShield-v1.1.0-release.apk
```

---

## 5. Operations, Diagnostics & Rollback

### 5.1 System Health Probing
```powershell
curl -s https://capston-project-app.onrender.com/health
```
Expected output:
```json
{
  "status": "healthy",
  "app_name": "SMS Shield AI Backend",
  "version": "0.1.0",
  "environment": "production",
  "database": {
    "status": "connected",
    "dialect": "postgresql",
    "latency_ms": 5.21
  }
}
```

### 5.2 Rollback Procedures
- **Vercel Dashboard:** Open Vercel Project Dashboard -> Deployments -> Click previous deployment -> Select **Instant Rollback**.
- **Render Backend:** Navigate to Render Service Dashboard -> Deploys -> Select previous successful deploy -> Click **Rollback to this deploy**.
- **Database Schema:** Execute `alembic downgrade -1` against the target database connection string.
