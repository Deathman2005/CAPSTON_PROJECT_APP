# SMS Shield — Privacy Policy & Architectural Constraints

User privacy is the foundational design pillar of SMS Shield. Unlike conventional SMS apps or invasive anti-spam tools, SMS Shield enforces strict limits on data access and data retention.

---

## 1. Non-Negotiable Privacy Rules

1. **No SMS Permissions**: The app does **NOT** request or use `READ_SMS`, `RECEIVE_SMS`, `SEND_SMS`, or `WRITE_SMS`.
2. **Opt-In Notification Monitoring**: Notification access via Android's `NotificationListenerService` is strictly opt-in. Monitoring is disabled by default upon initial launch.
3. **Explicit Source Filtering & UPI Guard**:
   - The app reads messaging notifications ONLY from an approved whitelist of SMS applications (Google Messages, Samsung Messages).
   - Opt-in payment app notification monitoring (Google Pay, PhonePe, Paytm, BHIM, CRED) is independently toggleable in Settings and processes ONLY transaction collect requests to detect fraudulent debit lures. Personal chats, banking alerts, or payment receipts are dropped at the OS listener interface.
4. **Zero Raw SMS or Message Storage**:
   - The backend database never stores full raw SMS or notification content during regular scan operations.
   - Only non-reversible cryptographic hashes (SHA-256), classification category, risk scores, and extracted domain names are persisted.
   - For user feedback submissions (`/api/v1/scan/feedback`), reported text is stored in an isolated quarantine table strictly with explicit user opt-in for model retraining verification.
5. **No Credential Harvesting**: OTPs, passwords, PINs, card numbers, and UPI PINs are scrubbed on-device prior to payload creation.
6. **No Silent Monitoring**: Whenever monitoring is active, the app displays its status transparently on the home dashboard. The user can toggle off monitoring instantly at any time.
7. **Local Data Retention Control**:
   - Scan history on the mobile client is stored in an encrypted local Room database.
   - Users can configure data retention policies (7, 15, 30, 90, 365 days) or purge their history with a single tap.

---

## 2. Google Play Policy Alignment

- **SMS and Call Log Policy**: Because SMS Shield does not request `READ_SMS` or `RECEIVE_SMS`, it does not violate Google Play's SMS permissions restrictions.
- **Notification Listener Verification**: The application implements `NotificationListenerService` strictly for real-time security alerting on incoming messaging notifications, accompanied by prominent disclosure and an explicit user consent screen during onboarding.
- **Manual Scanning Alternative**: Users who do not wish to grant notification access retain 100% access to on-demand manual scanning via copy-paste and Android Sharesheet (`ACTION_SEND`).
