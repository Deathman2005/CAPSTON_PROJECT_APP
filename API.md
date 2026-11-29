# SMSShield: REST API Specification

**Project Title:** Explainable AI for Real-Time UPI Fraud Detection: A Hybrid Machine Learning Framework  
**Application Name:** SMSShield  
**Document Version:** 1.1.0  
**Base URL:** `/api/v1`  
**API Standard:** OpenAPI 3.1.0 / REST  
**Security:** JWT Bearer (RFC 7519) + SlowAPI Rate Limiting  

---

## 1. Authentication & Security Endpoints (`/api/v1/auth`)

### 1.1 Administrator Login
- **Endpoint:** `POST /api/v1/auth/login`
- **Rate Limit:** 5 requests / minute
- **Summary:** Authenticates administrative credentials and issues an HMAC-SHA256 JWT access token.
- **Request Body:**
  ```json
  {
    "username": "admin",
    "password": "AdminSecurePassword2026!"
  }
  ```
- **Response `200 OK`:**
  ```json
  {
    "access_token": "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9...",
    "token_type": "bearer",
    "expires_in_seconds": 28800,
    "username": "admin"
  }
  ```

### 1.2 Current Administrator Profile
- **Endpoint:** `GET /api/v1/auth/me`
- **Security:** Requires `Authorization: Bearer <token>`
- **Response `200 OK`:**
  ```json
  {
    "id": "e4b1c2a0-1234-4567-89ab-cdef01234567",
    "username": "admin",
    "role": "admin",
    "is_active": true
  }
  ```

---

## 2. Threat Scanning & Inference Endpoints (`/api/v1/scan`)

### 2.1 Scan SMS Message
- **Endpoint:** `POST /api/v1/scan/message`
- **Rate Limit:** 30 requests / minute
- **Summary:** Performs statistical NLP classification, lexical URL extraction, UPI collect request analysis, and dual-tier Explainable AI reasoning.
- **Request Body:**
  ```json
  {
    "message_text": "Dear customer, your electricity power will be disconnected tonight at 9:30 PM due to unpaid bill. Call officer at 9876543210.",
    "sender": "VM-POWERC",
    "source_category": "notification_auto"
  }
  ```
- **Response `200 OK`:**
  ```json
  {
    "scan_id": "9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d",
    "classification": "MALICIOUS",
    "risk_score": 99.9,
    "confidence": 1.0,
    "reasons": [
      "High urgency cues or threats of account suspension detected",
      "Utility or electricity bill disconnection scare tactic detected"
    ],
    "recommendation": "FRAUDULENT MESSAGE: High likelihood of social engineering scam.",
    "explanation": {
      "summary_title": "Malicious Electricity Disconnection Scam",
      "fraud_type": "electricity_disconnection_scam",
      "why_flagged": "The message creates false urgency by threatening power disconnection tonight.",
      "recommended_actions": [
        "Do not call the unverified phone number provided.",
        "Verify your electricity bill status exclusively through the official state electricity portal."
      ],
      "token_attributions": [
        {"token": "disconnected", "start": 39, "end": 51, "weight": 0.85},
        {"token": "tonight", "start": 52, "end": 59, "weight": 0.42}
      ],
      "hindi": {
        "summary_title": "बिजली बिल डिस्कनेक्शन धोखाधड़ी",
        "why_flagged": "यह संदेश तुरंत बिजली काटने की झूठी धमकी देकर घबराहट पैदा कर रहा है।",
        "recommended_actions": ["संदेश में दिए गए मोबाइल नंबर पर कॉल न करें।"]
      },
      "model_used": "llama-3.3-70b-versatile",
      "is_ai_generated": true
    }
  }
  ```

### 2.2 Scan URL
- **Endpoint:** `POST /api/v1/scan/url`
- **Rate Limit:** 30 requests / minute
- **Summary:** Evaluates target URL using 18 lexical ML features, SSRF protection gates, and threat intelligence aggregator.
- **Request Body:**
  ```json
  {
    "url": "https://example.com/account-verification-login"
  }
  ```

### 2.3 Scan QR Code or UPI Intent
- **Endpoint:** `POST /api/v1/scan/qr`
- **Rate Limit:** 30 requests / minute
- **Summary:** Decodes QR content (UPI URI, BharatQR EMVCo TLV, or embedded URL) and runs financial threat analysis.
- **Request Body:**
  ```json
  {
    "qr_content": "upi://pay?pa=cashback-lottery@okaxis&pn=GooglePayRewards&am=2500&tn=Collect+Cashback+Prize"
  }
  ```

### 2.4 User Scan Feedback & Quarantine
- **Endpoint:** `POST /api/v1/scan/feedback`
- **Summary:** Records false-positive/false-negative user feedback for model retraining dataset governance.

---

## 3. Administrative Dashboard & Telemetry (`/api/v1/dashboard`)

### 3.1 Dashboard Aggregates & Statistics
- **Endpoint:** `GET /api/v1/dashboard/stats`
- **Security:** Requires `Authorization: Bearer <token>`
- **Summary:** Returns aggregated scan counts, threat distribution, and privacy-preserving metrics.

### 3.2 Recent Scans Feed
- **Endpoint:** `GET /api/v1/dashboard/recent-scans?limit=50&time_window=7d`
- **Security:** Requires `Authorization: Bearer <token>`
- **Summary:** Returns recent scan events with zero raw text exposure.

### 3.3 Security Audit Logs
- **Endpoint:** `GET /api/v1/dashboard/audit-logs?limit=50&action=auth_login_success`
- **Security:** Requires `Authorization: Bearer <token>`
- **Summary:** Returns chronological administrative actions and retraining events.

---

## 4. Machine Learning & Retraining Management (`/api/v1/ml`)

### 4.1 Trigger Model Retraining
- **Endpoint:** `POST /api/v1/ml/retrain?async_mode=true`
- **Security:** Requires `Authorization: Bearer <token>` (Admin role only)
- **Summary:** Initiates background retraining job across candidate algorithms. Returns `job_id`.

### 4.2 Retraining Job Status
- **Endpoint:** `GET /api/v1/ml/retrain/status/{job_id}`
- **Security:** Requires `Authorization: Bearer <token>`
- **Summary:** Returns real-time progress percentage (0-100%), current step, and evaluation results.

### 4.3 Retraining Jobs List
- **Endpoint:** `GET /api/v1/ml/retrain/jobs?limit=20`
- **Security:** Requires `Authorization: Bearer <token>`
- **Summary:** Lists recent retraining jobs and their terminal statuses (`completed`, `failed`).

### 4.4 Model Version Registry
- **Endpoint:** `GET /api/v1/ml/models`
- **Summary:** Lists active production model metadata, candidate ablation comparisons, and test metrics.

---

## 5. Health & Diagnostics Endpoints

- `GET /health`: Root service and database connection probe.
- `GET /api/v1/health`: API v1 health probe.
- `GET /api/v1/health/providers`: Threat intelligence provider adapter latency and quota status.
