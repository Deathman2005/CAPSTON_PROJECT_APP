"""Tests for backend dashboard endpoints (stats, recent scans, threat distribution)."""

import uuid
from datetime import datetime, timezone
import pytest
from starlette.testclient import TestClient

from app.models.scan import ScanRecord


def test_dashboard_endpoints_require_authentication(client: TestClient):
    """Verify that all dashboard endpoints reject unauthenticated access with 401 Unauthorized."""
    endpoints = [
        "/api/v1/dashboard/stats",
        "/api/v1/dashboard/recent-scans",
        "/api/v1/dashboard/threat-distribution",
    ]
    for ep in endpoints:
        resp = client.get(ep)
        assert resp.status_code == 401, f"Expected 401 for unauthenticated {ep}, got {resp.status_code}"
        assert "detail" in resp.json()

    # Test with invalid token
    bad_resp = client.get("/api/v1/dashboard/stats", headers={"Authorization": "Bearer invalid.token.value"})
    assert bad_resp.status_code == 401


def test_get_dashboard_stats_empty(client: TestClient, db_session, auth_headers: dict):
    response = client.get("/api/v1/dashboard/stats", headers=auth_headers)
    assert response.status_code == 200
    data = response.json()
    assert "total_scans" in data
    assert "safe_scans" in data
    assert "suspicious_scans" in data
    assert "malicious_scans" in data
    assert "unknown_scans" in data
    assert "total_urls_scanned" in data
    assert "avg_risk_score" in data


def test_get_dashboard_stats_populated(client: TestClient, db_session, auth_headers: dict):
    # Insert dummy scan records
    rec1 = ScanRecord(
        id=uuid.uuid4(),
        timestamp=datetime.now(timezone.utc),
        source_category="manual_paste",
        classification="MALICIOUS",
        risk_score=95.0,
        confidence=0.95,
        url_count=1,
        sms_model_version="test_v1",
        message_hash="hash1",
        detection_reasons="Phishing link",
        recommendation="Do not click",
    )
    rec2 = ScanRecord(
        id=uuid.uuid4(),
        timestamp=datetime.now(timezone.utc),
        source_category="notification_auto",
        classification="SAFE",
        risk_score=10.0,
        confidence=0.90,
        url_count=0,
        sms_model_version="test_v1",
        message_hash="hash2",
        detection_reasons="None",
        recommendation="Safe to proceed",
    )
    db_session.add_all([rec1, rec2])
    db_session.commit()

    response = client.get("/api/v1/dashboard/stats", headers=auth_headers)
    assert response.status_code == 200
    data = response.json()
    assert data["total_scans"] == 2
    assert data["malicious_scans"] == 1
    assert data["safe_scans"] == 1
    assert data["total_urls_scanned"] >= 1


def test_get_recent_scans_zero_raw_text_leak(client: TestClient, db_session, auth_headers: dict):
    sensitive_word = "SUPER_SECRET_OTP_9981"
    rec = ScanRecord(
        id=uuid.uuid4(),
        timestamp=datetime.now(timezone.utc),
        source_category="notification_auto",
        classification="MALICIOUS",
        risk_score=99.0,
        confidence=0.99,
        url_count=1,
        sms_model_version="test_v1",
        message_hash="some_sha256_hash",
        detection_reasons=f"Suspicious OTP mention: {sensitive_word}",
        recommendation="Block sender",
    )
    db_session.add(rec)
    db_session.commit()

    response = client.get("/api/v1/dashboard/recent-scans?limit=10", headers=auth_headers)
    assert response.status_code == 200
    data = response.json()
    assert "items" in data
    assert len(data["items"]) >= 1

    first_item = data["items"][0]
    assert "scan_id" in first_item
    assert "classification" in first_item
    assert "risk_score" in first_item
    assert "detection_reasons" in first_item
    # Verification of Zero Raw Text Leak:
    assert "raw_text" not in first_item
    assert "message_text" not in first_item


def test_get_threat_distribution(client: TestClient, db_session, auth_headers: dict):
    response = client.get("/api/v1/dashboard/threat-distribution", headers=auth_headers)
    assert response.status_code == 200
    data = response.json()
    assert "classifications" in data
    assert "sources" in data

    names = [c["name"] for c in data["classifications"]]
    assert "SAFE" in names
    assert "MALICIOUS" in names
    assert "SUSPICIOUS" in names
    assert "UNKNOWN" in names
