"""SMSShield End-to-End Deployment and Smoke Test Verification Script.

Executes live validation of:
1. Application initialization and ASGI lifecycle.
2. System health probe (/api/v1/health).
3. Admin JWT authentication and RBAC session (/api/v1/auth/login, /api/v1/dashboard/stats).
4. Full inference pipeline: SMS scam detection + XAI attribution.
5. Full inference pipeline: URL phishing lexical inspection.
6. Full inference pipeline: UPI payment intent QR analysis.
7. Verification of compiled Android APK release artifacts.
"""

import sys
import os
from pathlib import Path
from starlette.testclient import TestClient

# Ensure backend is on sys.path
BASE_DIR = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(BASE_DIR / "backend"))

from app.main import app
from app.core.config import settings


def run_smoke_tests():
    print("=" * 80)
    print("SMSShield: End-to-End Live Deployment Smoke Tests")
    print("=" * 80)

    client = TestClient(app)

    # 1. Health Probe
    print("\n[1/6] Testing System Health Endpoint (/api/v1/health)...")
    resp = client.get("/api/v1/health")
    assert resp.status_code == 200, f"Health check failed: {resp.status_code} {resp.text}"
    health_data = resp.json()
    print(f"      Status: {health_data.get('status')}")
    print(f"      Database: {health_data.get('database')}")
    print(f"      SMS Classifier Model: {health_data.get('sms_classifier')}")
    print(f"      URL Classifier Model: {health_data.get('url_classifier')}")
    assert health_data["status"] == "healthy"
    assert health_data["database"]["status"] == "connected"
    print("      -> Health Check: PASSED")

    # 2. Administrator Authentication & Protected Dashboard
    print("\n[2/6] Testing Admin Authentication & RBAC (/api/v1/auth/login)...")
    login_resp = client.post(
        "/api/v1/auth/login",
        json={"username": settings.ADMIN_USERNAME, "password": settings.ADMIN_PASSWORD},
    )
    assert login_resp.status_code == 200, f"Login failed: {login_resp.status_code} {login_resp.text}"
    auth_data = login_resp.json()
    token = auth_data["access_token"]
    assert token, "Missing access_token in response"
    headers = {"Authorization": f"Bearer {token}"}

    stats_resp = client.get("/api/v1/dashboard/stats", headers=headers)
    assert stats_resp.status_code == 200, f"Dashboard stats failed: {stats_resp.status_code}"
    print(f"      Admin Authenticated. Total Scans Recorded: {stats_resp.json().get('total_scans')}")
    print("      -> Auth & RBAC Check: PASSED")

    # 3. Live SMS Scam Detection Pipeline
    print("\n[3/6] Testing SMS Scam Detection Pipeline (/api/v1/scan/message)...")
    sample_scam = (
        "Dear customer, your electricity power will be disconnected tonight at 9:30 PM "
        "due to previous month unpaid bill. Contact electricity officer immediately at 9876543210."
    )
    sms_resp = client.post(
        "/api/v1/scan/message",
        json={"message_text": sample_scam, "sender": "VM-POWERC"},
    )
    assert sms_resp.status_code == 200, f"SMS scan failed: {sms_resp.status_code} {sms_resp.text}"
    sms_data = sms_resp.json()
    print(f"      Classification: {sms_data.get('classification')}")
    print(f"      Risk Score: {sms_data.get('risk_score')}/100")
    print(f"      Fraud Type: {sms_data.get('explanation', {}).get('fraud_type')}")
    print(f"      Summary: {sms_data.get('explanation', {}).get('summary_title')}")
    assert sms_data["classification"] in ("SUSPICIOUS", "MALICIOUS")
    assert sms_data["risk_score"] >= 60.0
    print("      -> SMS Detection Pipeline: PASSED")

    # 4. Live URL Phishing Detection Pipeline
    print("\n[4/6] Testing URL Phishing Detection Pipeline (/api/v1/scan/url)...")
    sample_url = "https://example.com/account-verification-login"
    url_resp = client.post(
        "/api/v1/scan/url",
        json={"url": sample_url},
    )
    assert url_resp.status_code == 200, f"URL scan failed: {url_resp.status_code} {url_resp.text}"
    url_data = url_resp.json()
    print(f"      Normalized URL: {url_data.get('normalized_url')}")
    print(f"      Classification: {url_data.get('final_url_classification')}")
    print(f"      Risk Score: {url_data.get('risk_score')}/100")
    print("      -> URL Detection Pipeline: PASSED")

    # 5. Live QR Code & UPI Intent Inspection Pipeline
    print("\n[5/6] Testing QR Code / UPI Intent Pipeline (/api/v1/scan/qr)...")
    sample_qr = "upi://pay?pa=cashback-lottery@okaxis&pn=GooglePayRewards&am=2500&tn=Collect+Cashback+Prize"
    qr_resp = client.post(
        "/api/v1/scan/qr",
        json={"qr_content": sample_qr},
    )
    assert qr_resp.status_code == 200, f"QR scan failed: {qr_resp.status_code} {qr_resp.text}"
    qr_data = qr_resp.json()
    print(f"      Payload Type: {qr_data.get('payload_type')}")
    print(f"      Payee VPA: {qr_data.get('parsed_upi', {}).get('pa')}")
    print(f"      Classification: {qr_data.get('classification')}")
    print(f"      Risk Score: {qr_data.get('risk_score')}/100")
    assert qr_data["classification"] in ("SUSPICIOUS", "MALICIOUS")
    print("      -> QR / UPI Pipeline: PASSED")

    # 6. Android Versioned APK Artifacts Verification
    print("\n[6/6] Verifying Android Versioned Build Artifacts...")
    release_apk = BASE_DIR / "SMSShield-v1.1.0-release.apk"
    debug_apk = BASE_DIR / "SMSShield-v1.1.0-debug.apk"

    assert release_apk.exists(), f"Missing {release_apk}"
    assert debug_apk.exists(), f"Missing {debug_apk}"

    rel_size_mb = release_apk.stat().st_size / (1024 * 1024)
    deb_size_mb = debug_apk.stat().st_size / (1024 * 1024)

    print(f"      Release APK: {release_apk.name} ({rel_size_mb:.2f} MB)")
    print(f"      Debug APK:   {debug_apk.name} ({deb_size_mb:.2f} MB)")
    assert rel_size_mb > 10.0, "Release APK unexpectedly small"
    assert deb_size_mb > 15.0, "Debug APK unexpectedly small"
    print("      -> Android APK Artifacts: PASSED")

    print("\n" + "=" * 80)
    print("ALL 6 SMOKE TEST VALIDATION GATES COMPLETED SUCCESSFULLY (100% PASS)")
    print("=" * 80)


if __name__ == "__main__":
    run_smoke_tests()
