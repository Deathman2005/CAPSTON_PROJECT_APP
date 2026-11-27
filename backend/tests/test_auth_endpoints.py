"""Integration tests for administrator authentication endpoints and JWT validation."""

from datetime import timedelta
import pytest
from starlette.testclient import TestClient

from app.core.config import settings
from app.core.security import create_access_token


def test_admin_login_success(client: TestClient):
    """Verify that valid administrator credentials return a JWT access token."""
    response = client.post(
        "/api/v1/auth/login",
        json={"username": settings.ADMIN_USERNAME, "password": settings.ADMIN_PASSWORD},
    )
    assert response.status_code == 200
    data = response.json()
    assert "access_token" in data
    assert data["token_type"] == "bearer"
    assert data["username"] == settings.ADMIN_USERNAME
    assert data["expires_in_seconds"] > 0


def test_admin_login_invalid_password(client: TestClient):
    """Verify that incorrect password returns HTTP 401 Unauthorized."""
    response = client.post(
        "/api/v1/auth/login",
        json={"username": settings.ADMIN_USERNAME, "password": "WrongPassword!99"},
    )
    assert response.status_code == 401
    assert "Invalid administrator credentials" in response.json()["detail"]


def test_admin_login_invalid_username(client: TestClient):
    """Verify that non-existent username returns HTTP 401 Unauthorized."""
    response = client.post(
        "/api/v1/auth/login",
        json={"username": "unknown_intruder", "password": settings.ADMIN_PASSWORD},
    )
    assert response.status_code == 401


def test_admin_login_validation_failure(client: TestClient):
    """Verify that empty credentials trigger 422 Unprocessable Content."""
    response = client.post(
        "/api/v1/auth/login",
        json={"username": "", "password": ""},
    )
    assert response.status_code == 422


def test_get_me_success(client: TestClient, auth_headers: dict):
    """Verify that /api/v1/auth/me returns current authenticated admin profile."""
    response = client.get("/api/v1/auth/me", headers=auth_headers)
    assert response.status_code == 200
    data = response.json()
    assert data["username"] == settings.ADMIN_USERNAME
    assert data["role"] == "admin"
    assert data["is_active"] is True


def test_get_me_unauthorized(client: TestClient):
    """Verify that /api/v1/auth/me without token returns 401 Unauthorized."""
    response = client.get("/api/v1/auth/me")
    assert response.status_code == 401


def test_get_me_expired_token(client: TestClient):
    """Verify that expired JWT token returns 401 Unauthorized with descriptive detail."""
    # Create an already-expired token
    expired_token = create_access_token(
        subject="admin",
        role="admin",
        expires_delta=timedelta(seconds=-60),
    )
    response = client.get(
        "/api/v1/auth/me",
        headers={"Authorization": f"Bearer {expired_token}"},
    )
    assert response.status_code == 401
    assert "expired" in response.json()["detail"].lower()


def test_get_me_forbidden_for_non_admin_role(client: TestClient):
    """Verify that valid JWT with non-admin role returns 403 Forbidden."""
    user_token = create_access_token(subject="regular_user", role="user")
    response = client.get(
        "/api/v1/auth/me",
        headers={"Authorization": f"Bearer {user_token}"},
    )
    assert response.status_code == 403
    assert "admin" in response.json()["detail"].lower()
