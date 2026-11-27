"""Tests for API Rate Limiting using slowapi."""

import pytest
from starlette.testclient import TestClient
from unittest.mock import patch

from app.core.limiter import limiter
from app.services.threat_intelligence.base import ProviderThreatStatus


@pytest.fixture
def enable_rate_limiter():
    """Temporarily enable limiter for specific rate limit tests."""
    limiter.enabled = True
    # Reset storage to clear any previous request counts
    limiter.reset()
    yield
    limiter.reset()
    limiter.enabled = False


def test_auth_login_rate_limiting(client: TestClient, enable_rate_limiter):
    """Verify that exceeding 5 auth requests/minute triggers HTTP 429 Too Many Requests."""
    # First 5 failed login attempts should return 401
    for i in range(5):
        resp = client.post(
            "/api/v1/auth/login",
            json={"username": "admin", "password": f"bad_password_{i}"},
        )
        assert resp.status_code == 401, f"Attempt {i+1} expected 401, got {resp.status_code}"

    # 6th attempt should be blocked with 429 Too Many Requests
    blocked_resp = client.post(
        "/api/v1/auth/login",
        json={"username": "admin", "password": "any_password"},
    )
    assert blocked_resp.status_code == 429, f"Expected 429, got {blocked_resp.status_code}"
    assert "Too Many Requests" in blocked_resp.text or "rate limit exceeded" in blocked_resp.text.lower()


def test_scan_url_rate_limiting(client: TestClient, enable_rate_limiter):
    """Verify that exceeding 30 scan requests/minute triggers HTTP 429 Too Many Requests."""
    with patch("app.api.v1.endpoints.scan_url.validate_url_for_safe_inspection"), \
         patch("app.api.v1.endpoints.scan_url.aggregator.check_url", return_value=(ProviderThreatStatus.CLEAN, {}, [], 0.0)):

        # Send 30 scan requests
        for i in range(30):
            resp = client.post(
                "/api/v1/scan/url",
                json={"url": f"https://example.com/page{i}"},
            )
            assert resp.status_code == 200, f"Request {i+1} failed with {resp.status_code}"

        # 31st request must trigger 429 Too Many Requests
        flood_resp = client.post(
            "/api/v1/scan/url",
            json={"url": "https://example.com/flood"},
        )
        assert flood_resp.status_code == 429, f"Expected 429, got {flood_resp.status_code}"
