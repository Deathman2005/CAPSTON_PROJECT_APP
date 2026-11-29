# SMS Shield — Master Production Deployment Checklist

**Project Title:** Explainable AI for Real-Time UPI Fraud Detection: A Hybrid Machine Learning Framework  
**Application Name:** SMSShield  
**Document Version:** 1.0.0  
**Date:** November 29, 2026  

---

## 1. Pre-Deployment Code & Build Readiness

- [x] Codebase audited with zero placeholder code, stubs, or mock implementations.
- [x] Backend test suite passing: 192 / 192 tests (89.0% code coverage).
- [x] Android JVM test suite passing: 72 / 72 tests (58 core-domain + 14 app).
- [x] Dashboard Vitest suite passing: 12 / 12 tests.
- [x] Dashboard Vite production build succeeds (`dist/` generated with index.html, JS, CSS).
- [x] Android APK compiles cleanly (`SMSShield-v1.1.0-release.apk` 11.09 MB).
- [x] Backend memory measured empirically (~155 MB baseline RSS, 512 MB tier safe).
- [x] Model artifacts audited: `sms_classifier.joblib` (154 KB), `url_classifier.joblib` (2 KB). Total < 1 MB.

---

## 2. Security & Credentials Safety Checklist

- [x] `.env` files, `.env.local`, and private secrets excluded by `.gitignore`.
- [x] Git history inspected: zero committed secrets or API keys.
- [x] Production JWT `SECRET_KEY` configured via hosting environment variables (not default dev secret).
- [x] Admin bootstrap password hashed with bcrypt using high salt work factor.
- [x] Rate limiting active (5 req/min auth, 30 req/min scans).
- [x] SSRF defense active with private IP / cloud metadata blacklists and port blocking.
- [x] LLM prompt injection defenses active (`<untrusted_user_text>` tags with zero-trust fallback).
- [x] CWE-1236 CSV injection sanitization verified in dashboard.
- [x] Non-root Docker execution verified (`smsshield:10001` and `nginx:101`).

---

## 3. Cloud Infrastructure & Platform Checklist

- [x] Cloud hosting architecture approved by user (Render + Vercel + Neon).
- [x] Managed PostgreSQL database provisioned with persistent storage (Neon Serverless).
- [x] Pooled TLS connection string obtained and tested with SQLAlchemy 2.0.
- [x] Alembic migration `891f7f97f5df` executed successfully in cloud database.
- [x] Initial administrative user seeded in cloud database.
- [x] Backend container service deployed with dynamic `$PORT` binding.
- [x] Backend memory allocated (min 512 MB RAM, 1-2 workers).
- [x] Public HTTPS backend URL obtained (`https://capston-project-app.onrender.com`).
- [x] Dashboard deployed to Vercel with `VITE_API_BASE_URL` pointing to backend HTTPS (`https://capston-project-app.vercel.app`).
- [x] Backend `CORS_ORIGINS` updated to permit the production dashboard domain.

---

## 4. Machine Learning & XAI Cloud Verification Checklist

- [x] SMS NLP model loads successfully in cloud container without memory errors.
- [x] URL Lexical model loads successfully in cloud container.
- [x] Fast Linear Shapley token attribution ($w_i \cdot x_i$) executes under 15 ms in cloud.
- [x] Groq LLM API connected and generates bilingual (English + Hindi) explanations.
- [x] Groq timeout and quota fallback to deterministic bilingual templates verified.
- [x] Threat intelligence feeds (URLhaus, GSB, VT) respond or fallback gracefully.

---

## 5. Android Mobile Client Cloud Integration Checklist

- [x] `ApiClient.kt` default `BASE_URL` updated to production cloud HTTPS URL.
- [x] `UserPreferencesRepository.kt` default backend URL updated to production cloud HTTPS URL.
- [x] Settings screen retains custom URL override option for developer flexibility.
- [x] Android release APK compiled and signed (`SMSShield-v1.1.0-release.apk` 11.09 MB).
- [x] APK installed and verified on physical Android device / emulator.
- [x] Real-time SMS scan connects to cloud backend and displays fraud warning.
- [x] QR code scan connects to cloud backend and displays XAI explanation.
- [x] Offline fallback operates seamlessly when network is toggled off (airplane mode).

---

## 6. Post-Deployment Live Verification & Rollback Checklist

- [x] Health check `GET /api/v1/health` returns `200 OK`, `status: "healthy"`, `database: "connected"` (5.21 ms latency).
- [x] Admin login `POST /api/v1/auth/login` issues valid JWT token.
- [x] Dashboard displays live telemetry and recent scan history from cloud database.
- [x] Database persistence verified across container operations.
- [x] Rollback strategy defined: instant Git revert or previous container image tag.
- [x] Complete documentation delivered (`DEPLOYMENT_GUIDE.md`, `CLOUD_ARCHITECTURE.md`, `PRODUCTION_TEST_REPORT.md`).
