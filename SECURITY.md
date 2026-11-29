# SMS Shield — Security Architecture & Threat Mitigation

SMS Shield handles untrusted and potentially hostile inputs, including malicious links, phishing messages, and adversary-crafted payloads. The following controls are enforced across the system.

---

## 1. Safe URL Inspection & SSRF Mitigation

To evaluate URLs without exposing the backend infrastructure to Server-Side Request Forgery (SSRF) or remote code execution:

1. **Deny Localhost & Private Networks**:
   Before initiating any outbound network probes (e.g. following redirects or resolving DNS), the destination host is validated against a blacklist of non-routable IP blocks:
   - `127.0.0.0/8` (Loopback)
   - `10.0.0.0/8`, `172.16.0.0/12`, `192.168.0.0/16` (Private RFC 1918)
   - `169.254.0.0/16` (Link-local & AWS/GCP cloud metadata services)
   - `::1` and IPv6 unique local / site-local addresses.
2. **DNS Rebinding Prevention**:
   DNS queries are resolved before connection, and the socket is pinned to the verified IP address, preventing DNS rebinding attacks between inspection and request.
3. **Execution Prohibition**:
   The URL inspector never evaluates JavaScript, executes downloaded binaries, or loads media assets. It examines HTTP headers, status codes, and final redirected domains only.
4. **Enforced Timeouts & Size Caps**:
   - Outbound probe timeouts capped at 3.0 seconds.
   - Maximum redirect depth capped at 5 hops.
   - Maximum response body size capped at 64 KB.

---

## 2. Admin Authentication & Role-Based Access Control (RBAC)

1. **Cryptographic Password Hashing**: Passwords for administrative personnel are hashed using salted bcrypt / Argon2id with constant-time verification, mitigating CWE-307 (credential enumeration and brute-force).
2. **Stateless JWT Tokens**:
   - Cryptographically signed with HMAC-SHA256 (`HS256`) using a cryptographically secure 256-bit secret.
   - Enforces claims validation: `sub` (username), `role` (strictly `admin`), `iat` (issued at), and `exp` (12-hour expiration).
   - Insecure algorithms such as `"none"` and unverified tokens are strictly rejected (HTTP 401 Unauthorized), mitigating CWE-287 and CWE-306.
3. **Protected Endpoints**:
   - All administrative routes (`/api/v1/auth/me`, `/api/v1/ml/retrain`, `/api/v1/dashboard/*`) require verified `admin` JWT bearer tokens.

---

## 3. Rate Limiting & Denial of Service Defense

1. **SlowAPI Integration**: Built on token-bucket algorithms backed by client IP resolution.
2. **Granular Tier Limits**:
   - Authentication endpoints (`/api/v1/auth/login`): Capped at **5 requests / minute** to defend against automated credential stuffing.
   - Scan endpoints (`/api/v1/scan/message`, `/scan/url`, `/scan/qr`): Capped at **30 requests / minute** to protect against automated inference abuse and API flooding.
3. **Standard Responses**: Rate-limited requests receive standardized HTTP 429 Too Many Requests responses with `Retry-After` headers.

---

## 4. LLM Prompt Injection & Content Boundary Defenses

1. **Boundary Isolation**: Untrusted user text (SMS or URL strings) passed to Cloud XAI (Groq LLM) is strictly encapsulated within `<untrusted_user_text>` tags with explicit defensive system prompts prohibiting instruction hijacking, mitigating CWE-79 / CWE-89 / CWE-116.
2. **Defensive Sanitization**: HTML tags, `<script>` tags, and database escape sequences are stripped or neutralized before LLM prompt assembly.
3. **Deterministic Zero-Trust Fallback**: If the external LLM encounters rate limits (HTTP 429), timeouts, malformed JSON, or suspected prompt injection, the engine gracefully falls back to deterministic domain-expert rules with 0ms added latency, ensuring uninterrupted protection.

---

## 5. CSV Injection Mitigation (CWE-1236)

To defend administrative auditors exporting scan or audit logs to Microsoft Excel, LibreOffice Calc, or Google Sheets:
- Cell values starting with formula trigger characters (`=`, `+`, `-`, `@`, `\t`, `\r`) are sanitized by prepending a single quote (`'`), ensuring spreadsheet applications treat all cell data strictly as literal strings.

---

## 6. Container Hardening & Non-Root Execution

1. **Backend Non-Root Execution**:
   - Runs under dedicated service user `smsshield` (UID `10001`, GID `10001`) with `/sbin/nologin` shell.
   - Root privilege escalation is prohibited.
2. **Dashboard Non-Root Execution**:
   - Runs using `nginxinc/nginx-unprivileged:alpine` under user `nginx` (UID `101`).
   - Serves traffic on unprivileged port `8080`, forwarded to host `5173`.
3. **Network Isolation**:
   - Backend, PostgreSQL database, and dashboard services communicate over a dedicated internal Docker network bridge (`sms_shield_net`). Database ports are isolated and not exposed publicly.

---

## 7. API & Secret Security

- **Server-Side API Keys**: API keys for external threat intelligence services (Google Safe Browsing, VirusTotal) reside strictly in server-side environment variables. No client APK or web frontend bundle ever contains upstream API secrets.
- **Input Validation**: All incoming requests are strictly validated using Pydantic v2 schemas. Payloads exceeding maximum size limits (e.g. > 10,000 characters) are rejected with `413 Payload Too Large`.
- **CORS Protection**: The FastAPI backend restricts Cross-Origin Resource Sharing (CORS) to designated dashboard origins.
