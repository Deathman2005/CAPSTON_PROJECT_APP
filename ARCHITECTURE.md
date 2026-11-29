# SMSShield: System Architecture & Design Specification

**Project Title:** Explainable AI for Real-Time UPI Fraud Detection: A Hybrid Machine Learning Framework  
**Application Name:** SMSShield  
**Document Version:** 1.1.0  
**Release Target:** Production / Academic Capstone Delivery  
**Last Updated:** November 2026  

---

## 1. Architectural Overview & Design Philosophy

SMSShield is engineered as a defense-in-depth, privacy-preserving hybrid framework. It decouples real-time on-device client interception, asynchronous threat intelligence aggregation, high-speed statistical NLP classification, lexical URL feature vectorization, NPCI UPI payment intent parsing, and dual-tier Explainable AI (XAI).

```text
+---------------------------------------------------------------------------------------+
|                               Android Client Layer (Kotlin + Compose)                 |
|                                                                                       |
|  [Incoming SMS / App Notification]                 [QR Code / BharatQR Camera Scan]   |
|          │                                                        │                   |
|          ▼                                                        ▼                   |
|  [SupportedPaymentApps Registry]                         [BharatQR TLV Parser]        |
|  (GPay, PhonePe, Paytm, BHIM, CRED)                      (EMVCo Tag 26/27 Decoders)   |
|          │                                                        │                   |
|          ▼                                                        │                   |
|  [NotificationParser & PII Sanitizer]                             │                   |
|  (Zero raw storage, OTP exclusion)                                │                   |
|          │                                                        │                   |
|          ├──[Offline Mode Active]──► [OfflineHeuristicEngine]     │                   |
|          │                           (12 Indian scam patterns)    │                   |
|          │                                                        │                   |
|          ▼                                                        ▼                   |
|  [ScanRepository & Network Gateway (TLS 1.3 + ProGuard Obfuscated Retrofit/OkHttp)]   |
+-------------------------------------------┬-------------------------------------------+
                                            │ HTTPS / REST (Pydantic v2 JSON)
                                            ▼
+---------------------------------------------------------------------------------------+
|                         FastAPI Core Backend Layer (Python 3.12)                      |
|                                                                                       |
|  [Security Gateway & Middleware Pipeline]                                             |
|  - SlowAPI Burst Limiter (5 req/min Auth, 30 req/min Scans)                           |
|  - SSRF & DNS Rebinding Protector (IPv4-mapped IPv6, RFC1918, Disallowed Ports Block)  |
|  - JWT Bearer Authentication & RBAC Gate (HMAC-SHA256)                                |
|          │                                                                            |
|          ├───────────────────────────────┬───────────────────────────────┐            |
|          ▼                               ▼                               ▼            |
|  [Module A: SMS NLP Engine]    [Module B: URL Engine]          [Module C: UPI Engine] |
|  - Masking Preprocessor        - Zero-Probing Lexical Extractor - NPCI URI Parser     |
|  - TF-IDF + 11 Linguistic Feat - Threat Intelligence Aggregator - Collect Lure Detect |
|  - Calibrated Linear SVC (P50: 5.3ms) (URLhaus, GSB, VirusTotal)- Penny-Drop Detector |
|  - Fast Linear Shapley Engine  - Lexical Classifier (RF)        - Impersonation Check |
|          │                               │                               │            |
|          └───────────────────────────────┼───────────────────────────────┘            |
|                                          ▼                                            |
|                             [Multi-Signal Risk Engine]                                |
|                             - Weighted Heuristic Synthesis (0.004 ms)                 |
|                             - Output: SAFE | SUSPICIOUS | MALICIOUS                   |
|                                          │                                            |
|                                          ├───────────────────────────────┐            |
|                                          ▼                               ▼            |
|                          [Dual-Tier Explainable AI (XAI)]     [Persistence Layer]     |
|                          - Tier 1: Deterministic Bilingual     - PostgreSQL 16 /      |
|                            Rule Engine (0.086 ms)               SQLite 3 (ORM 2.0)    |
|                          - Tier 2: Cloud Groq LPU Synthesis    - Alembic Baseline     |
|                            (LLaMA 3.3-70B, JSON schema)          (10 Schema Tables)   |
+------------------------------------------┬--------------------------------------------+
                                           │ Encrypted WebSocket / HTTPS
                                           ▼
+---------------------------------------------------------------------------------------+
|                       Administrator Dashboard Layer (React 18 + Vite)                 |
|  - Live Threat Telemetry & Window Filtering (All Time, 24h, 7d, 30d)                  |
|  - Machine Learning Model Management & Candidate Ablation Matrix                      |
|  - Asynchronous Retraining Pipeline Tracker (Step-by-step progress polling)           |
|  - Chronological Security Audit Trail with CWE-1236 Formula Injection Defense         |
+---------------------------------------------------------------------------------------+
```

---

## 2. Multi-Tier Subsystem Specifications

### 2.1 Android Mobile Application Layer
- **Architecture:** MVVM Clean Architecture decoupled across `:app` and `:core-domain`.
- **Interception:** `SMSNotificationListener` and `SmsReceiver` intercept background notifications.
- **Privacy Filtering:** On-device redaction of sensitive entity patterns (credit card numbers, bank OTPs, account digits) before network transmission.
- **Offline Heuristic Rule Engine:** Standalone Kotlin rule engine providing sub-2ms on-device scanning for 12 recognized Indian financial fraud scenarios when cellular data is unavailable.
- **Supported Payment Applications:** Dedicated parser for Google Pay, PhonePe, Paytm, BHIM UPI, and CRED collect notifications.
- **User Interface:** Jetpack Compose with Dark Cyber aesthetic, 5 distinct protection states (`FULLY_PROTECTED`, `LIMITED_PROTECTION`, `PERMISSION_REQUIRED`, `BACKEND_UNAVAILABLE`, `MONITORING_PAUSED`), high-contrast typographic indicators, and TalkBack accessibility descriptors.

### 2.2 FastAPI Backend & Microservice Layer
- **Framework:** FastAPI with Python 3.12, Uvicorn ASGI workers, and Pydantic v2 data models.
- **Non-Root Hardening:** Runs under dedicated system UID `10001` (`smsshield`), minimizing container breakout risks.
- **SSRF & DNS Rebinding Defenses:** Validates all destination URLs, blocks IPv4-mapped IPv6 obfuscation (`::ffff:127.0.0.1`), RFC1918 private subnets, cloud metadata (`169.254.169.254`), and disallowed service ports (`DISALLOWED_PORTS`).
- **Rate Limiting:** SlowAPI IP-based rate limiting (5 req/min on `/api/v1/auth/login`, 30 req/min on `/api/v1/scan/*`).

### 2.3 Machine Learning & Explainable AI Engine
- **SMS Classification Pipeline:** TF-IDF n-gram vectorizer combined with 11 domain linguistic features (urgency, monetary amounts, verification tokens, contact cues) driving a Calibrated Linear SVC (Platt scaling).
- **URL Lexical Analysis:** 18 structural features (Shannon entropy, punycode flags, subdomain depth, keyword triggers) evaluated without network probing.
- **Explainable AI (XAI):**
  - **Closed-Form Fast Linear Shapley:** Exact token attribution computed via $\phi_i = w_i \cdot x_i$ in **2.85 ms** (P50), satisfying the local accuracy and additive efficiency axioms ($\sum \phi_i = f(x) - \phi_0$).
  - **Dual-Tier Resilience:** Instant deterministic bilingual Hindi and English templates (0.086 ms) provide zero-downtime fallback when Groq cloud API rate limits or network disconnections occur.

### 2.4 Database & Persistence Layer
- **Engine:** PostgreSQL 16 (production container) and SQLite 3 (testing/local fallback) managed through SQLAlchemy 2.0 ORM.
- **Migrations:** Alembic version-controlled baseline migration (`891f7f97f5df_initial_schema_baseline.py`).
- **Zero Raw Text Policy:** Full SMS messages are never stored in plain text. Only an HMAC-SHA256 signature, high-level tokens, and statistical aggregates are retained.

### 2.5 Administrator Dashboard
- **Stack:** React 18, Vite, TypeScript, Tailwind CSS, Lucide icons, and Vitest.
- **Security:** Non-root unprivileged Nginx container (`UID 101`), JWT bearer token authentication, automatic session invalidation, and CWE-1236 CSV Formula Injection sanitization (`sanitizeCsvCell`).
