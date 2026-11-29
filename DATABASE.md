# SMSShield: Database Architecture & Schema Specification

**Project Title:** Explainable AI for Real-Time UPI Fraud Detection: A Hybrid Machine Learning Framework  
**Application Name:** SMSShield  
**Database Engines:** PostgreSQL 16 (Production) / SQLite 3 (Testing & Local Development)  
**ORM Framework:** SQLAlchemy 2.0 (Mapped Annotations)  
**Migration Manager:** Alembic  
**Baseline Revision:** `891f7f97f5df_initial_schema_baseline.py`  

---

## 1. Privacy-Preserving Architecture & Zero Raw Text Policy

SMSShield is engineered with strict cryptographic and privacy guarantees:
1. **Zero Raw SMS Storage:** Full message text is never persisted to database tables. Only an HMAC-SHA256 signature (`message_hash`) is stored to detect duplicates and cache threat verdicts.
2. **URL Parameter Redaction:** Authentication tokens, session IDs, and tracking query parameters (`token=`, `auth=`, `otp=`) are stripped before database insertion.
3. **Data Minimization:** Scan records retain only statistical classification results, risk scores (0-100), detected reasons, and high-level timestamps.
4. **Data Retention Management:** Configurable data retention policy allows automated purging of records older than 7, 15, 30, 90, or 365 days.

---

## 2. Relational Schema & Table Specifications (10 Tables)

```text
+-------------------+       +-----------------------+       +----------------------------+
|   scan_records    |1     *|   url_scan_results    |1     *|  threat_provider_results   |
|-------------------|-------|-----------------------|-------|----------------------------|
| id (PK, UUID)     |       | id (PK, UUID)         |       | id (PK, UUID)              |
| message_hash (IX) |       | scan_id (FK, UUID)    |       | url_scan_id (FK, UUID)     |
| classification(IX)|       | normalized_url        |       | provider_name              |
| risk_score        |       | domain (IX)           |       | threat_status              |
| timestamp (IX)    |       | risk_score            |       | latency_ms                 |
+-------------------+       +-----------------------+       +----------------------------+
         |
         |1
         |*
+-------------------+       +-----------------------+       +----------------------------+
|   user_feedback   |       |    model_versions     |       |      dataset_registry      |
|-------------------|       |-----------------------|       |----------------------------|
| id (PK, UUID)     |       | id (PK, UUID)         |       | id (PK, UUID)              |
| scan_id (FK, UUID)|       | version_id (UQ, IX)   |       | dataset_name (IX)          |
| feedback_type     |       | model_type            |       | row_count                  |
| is_quarantined    |       | test_f1_score         |       | split_type                 |
| created_at        |       | is_active (IX)        |       | sha256_checksum            |
+-------------------+       +-----------------------+       +----------------------------+

+-------------------+       +-----------------------+       +----------------------------+
|    admin_users    |       |      audit_logs       |       |        retrain_jobs        |
|-------------------|       |-----------------------|       |----------------------------|
| id (PK, UUID)     |       | id (PK, UUID)         |       | id (PK, UUID)              |
| username (UQ, IX) |       | actor_username (IX)   |       | job_id (UQ, IX)            |
| hashed_password   |       | action (IX)           |       | status (IX)                |
| role              |       | timestamp (IX)        |       | progress_pct               |
| is_active         |       | status                |       | current_step               |
+-------------------+       +-----------------------+       +----------------------------+
                                                            |       user_settings        |
                                                            |----------------------------|
                                                            | id (PK, UUID)              |
                                                            | retention_days             |
                                                            +----------------------------+
```

---

## 3. Table Catalog

### 3.1 `scan_records`
Stores aggregated metadata for each evaluated SMS inquiry.
- `id` (UUID, Primary Key)
- `timestamp` (DateTime UTC, Indexed)
- `source_category` (String: `notification_auto`, `manual_paste`, `manual_share`)
- `source_package` (String, Optional)
- `classification` (String: `SAFE`, `SUSPICIOUS`, `MALICIOUS`, `UNKNOWN`, Indexed)
- `risk_score` (Float: 0.0 to 100.0)
- `confidence` (Float: 0.0 to 1.0)
- `url_count` (Integer)
- `sms_model_version` (String)
- `message_hash` (String, SHA-256 for duplicate cache lookups, Indexed)
- `detection_reasons` (Text, pipe-delimited)
- `recommendation` (Text)

### 3.2 `url_scan_results`
Stores detailed inspection records for URLs associated with message scans.
- `id` (UUID, Primary Key)
- `scan_id` (UUID, Foreign Key -> `scan_records.id` ON DELETE CASCADE)
- `normalized_url` (Text)
- `domain` (String, Indexed)
- `is_ip_address`, `is_shortened`, `is_punycode` (Boolean)
- `lexical_risk_score`, `final_risk_score` (Float)
- `final_classification` (String)

### 3.3 `threat_provider_results`
Stores individual third-party threat intelligence responses.
- `id` (UUID, Primary Key)
- `url_scan_id` (UUID, Foreign Key -> `url_scan_results.id` ON DELETE CASCADE)
- `provider_name` (`google_safe_browsing`, `urlhaus`, `virustotal`)
- `threat_status` (`CLEAN`, `SUSPICIOUS`, `MALICIOUS`, `UNKNOWN`)
- `latency_ms` (Integer)

### 3.4 `admin_users`
Stores authenticated administrative accounts with bcrypt-hashed credentials.
- `id` (UUID, Primary Key)
- `username` (String, Unique, Indexed)
- `hashed_password` (String)
- `role` (String: `admin`, `analyst`, `viewer`)
- `is_active` (Boolean)

### 3.5 `audit_logs`
Stores immutable security audit events for regulatory compliance.
- `id` (UUID, Primary Key)
- `actor_username` (String, Indexed)
- `action` (String: `auth_login_success`, `auth_login_failed`, `ml_retrain`, Indexed)
- `target_resource` (String)
- `ip_address` (String)
- `status` (String: `success`, `failure`)
- `timestamp` (DateTime UTC, Indexed)

### 3.6 `retrain_jobs`
Tracks asynchronous machine learning retraining lifecycle and step progression.
- `id` (UUID, Primary Key)
- `job_id` (String, Unique, Indexed)
- `status` (String: `pending`, `in_progress`, `completed`, `failed`, Indexed)
- `progress_pct` (Integer: 0 to 100)
- `current_step` (String)
- `result_json` (Text)
- `error_message` (Text)
- `triggered_by` (String)
- `started_at`, `completed_at` (DateTime UTC)

### 3.7 `user_feedback`
Stores user confirmations or false-positive reports for dataset quarantine.
- `id` (UUID, Primary Key)
- `scan_id` (UUID, Foreign Key -> `scan_records.id`)
- `feedback_type` (String: `false_positive`, `false_negative`, `confirmed_scam`)
- `is_quarantined` (Boolean)

### 3.8 `model_versions`, `dataset_registry`, `user_settings`
Manages model lineage, dataset manifest integrity verification (SHA-256), and user privacy retention thresholds.
