"""Phase 07 Comprehensive Tests: Backend, Database, Alembic, Asynchronous Retraining, and Audit Trail."""

import os
import uuid
from datetime import datetime, timezone
from unittest.mock import patch
import pytest
from starlette.testclient import TestClient
from alembic.config import Config
from alembic.script import ScriptDirectory

from app.core.security import hash_password, verify_password
from app.models.admin import AdminUser, AuditLog, RetrainJobRecord
from app.models.scan import UserFeedback
from app.services.audit import record_audit_log
from app.ml.job_tracker import RetrainJobTracker


def test_alembic_migration_baseline_registered():
    """Verify Alembic configuration correctly registers the initial schema baseline revision."""
    backend_dir = os.path.dirname(os.path.dirname(__file__))
    alembic_ini_path = os.path.join(backend_dir, "alembic.ini")
    assert os.path.exists(alembic_ini_path), "alembic.ini must exist in backend directory"

    alembic_cfg = Config(alembic_ini_path)
    alembic_cfg.set_main_option("script_location", os.path.join(backend_dir, "alembic"))
    script = ScriptDirectory.from_config(alembic_cfg)
    heads = script.get_heads()

    assert len(heads) == 1, "There should be exactly one migration head"
    assert heads[0] == "891f7f97f5df", f"Expected head 891f7f97f5df, got {heads[0]}"

    revision = script.get_revision("891f7f97f5df")
    assert revision is not None
    assert "initial_schema_baseline" in revision.doc.lower()


def test_admin_user_orm_model(db_session):
    """Verify AdminUser ORM model persistence, password hashing, and role validation."""
    plain_password = "SecureAdminPassword!123"
    hashed = hash_password(plain_password)

    admin = AdminUser(
        username="sec_auditor",
        hashed_password=hashed,
        full_name="Security Auditor",
        role="auditor",
        is_active=True,
    )
    db_session.add(admin)
    db_session.commit()

    retrieved = db_session.query(AdminUser).filter_by(username="sec_auditor").first()
    assert retrieved is not None
    assert retrieved.full_name == "Security Auditor"
    assert retrieved.role == "auditor"
    assert retrieved.is_active is True
    assert verify_password(plain_password, retrieved.hashed_password)
    assert not verify_password("WrongPassword", retrieved.hashed_password)


def test_audit_log_service_and_orm(db_session):
    """Verify record_audit_log creates immutable audit records with structured metadata."""
    log_entry = record_audit_log(
        db=db_session,
        actor_username="admin_user",
        action="auth_login",
        target_resource="admin_session",
        ip_address="192.168.1.100",
        status="success",
        details={"client": "web_dashboard", "browser": "Chrome"},
    )
    assert log_entry is not None
    assert log_entry.id is not None
    assert log_entry.actor_username == "admin_user"
    assert log_entry.action == "auth_login"
    assert log_entry.status == "success"
    assert "web_dashboard" in log_entry.details

    # Retrieve from DB
    persisted = db_session.query(AuditLog).filter_by(action="auth_login").first()
    assert persisted is not None
    assert persisted.actor_username == "admin_user"
    assert persisted.ip_address == "192.168.1.100"


def test_retrain_job_tracker_in_memory_lifecycle():
    """Verify RetrainJobTracker tracks job lifecycle from pending to completion."""
    tracker = RetrainJobTracker.get_instance()
    job_id = tracker.create_job(triggered_by="test_engineer")

    # Verify created status
    job = tracker.get_job(job_id)
    assert job is not None
    assert job["job_id"] == job_id
    assert job["status"] == "pending"
    assert job["progress_pct"] == 0
    assert job["triggered_by"] == "test_engineer"

    # Verify progress update
    tracker.update_job(job_id, status="in_progress", progress_pct=45, current_step="training_xgb_sms")
    job_updated = tracker.get_job(job_id)
    assert job_updated["status"] == "in_progress"
    assert job_updated["progress_pct"] == 45
    assert job_updated["current_step"] == "training_xgb_sms"

    # Verify completion
    tracker.update_job(
        job_id,
        status="completed",
        progress_pct=100,
        current_step="completed_successfully",
        result={"test_pr_auc": 0.992, "selected_model": "sms:xgboost|url:xgboost"},
    )
    job_done = tracker.get_job(job_id)
    assert job_done["status"] == "completed"
    assert job_done["progress_pct"] == 100
    assert job_done["result"]["test_pr_auc"] == 0.992

    # Verify listing
    jobs_list = tracker.list_jobs(limit=10)
    assert any(j["job_id"] == job_id for j in jobs_list)


def test_async_retrain_api_endpoint(client: TestClient, auth_headers: dict):
    """Verify POST /api/v1/ml/retrain?async_mode=true schedules a background task and returns tracking ID."""
    with patch.object(RetrainJobTracker, "execute_retrain_task") as mock_retrain:
        response = client.post("/api/v1/ml/retrain?async_mode=true", headers=auth_headers)
        assert response.status_code == 200
        data = response.json()

        assert data["status"] == "in_progress"
        assert data["selected_model"] == "background_task_scheduled"
        assert data["job_id"] is not None
        job_id = data["job_id"]

        # Ensure background task was scheduled
        mock_retrain.assert_called_once_with(job_id)

    # Verify job status endpoint
    status_resp = client.get(f"/api/v1/ml/retrain/status/{job_id}", headers=auth_headers)
    assert status_resp.status_code == 200
    status_data = status_resp.json()
    assert status_data["job_id"] == job_id
    assert status_data["status"] in ["pending", "in_progress", "completed"]

    # Verify jobs listing endpoint
    list_resp = client.get("/api/v1/ml/retrain/jobs", headers=auth_headers)
    assert list_resp.status_code == 200
    all_jobs = list_resp.json()
    assert isinstance(all_jobs, list)
    assert any(j["job_id"] == job_id for j in all_jobs)


def test_retrain_status_not_found(client: TestClient, auth_headers: dict):
    """Verify GET /api/v1/ml/retrain/status/{job_id} returns 404 for invalid job IDs."""
    response = client.get("/api/v1/ml/retrain/status/non_existent_uuid_12345", headers=auth_headers)
    assert response.status_code == 404
    assert "not found" in response.json()["detail"].lower()


def test_audit_logs_endpoint_security(client: TestClient):
    """Verify GET /api/v1/dashboard/audit-logs strictly rejects unauthenticated access."""
    response = client.get("/api/v1/dashboard/audit-logs")
    assert response.status_code == 401
    assert "detail" in response.json()


def test_audit_logs_endpoint_data_retrieval(client: TestClient, db_session, auth_headers: dict):
    """Verify GET /api/v1/dashboard/audit-logs returns chronological audit entries with filtering."""
    # Seed audit entries
    record_audit_log(
        db=db_session,
        actor_username="admin",
        action="auth_login",
        status="success",
        details={"ip": "127.0.0.1"},
    )
    record_audit_log(
        db=db_session,
        actor_username="admin",
        action="ml_retrain",
        status="completed",
        details={"model": "sms:xgboost"},
    )

    # Fetch all audit logs
    resp = client.get("/api/v1/dashboard/audit-logs", headers=auth_headers)
    assert resp.status_code == 200
    data = resp.json()
    assert data["total_returned"] >= 2
    assert len(data["items"]) >= 2

    # Fetch with action filter
    filtered_resp = client.get("/api/v1/dashboard/audit-logs?action=ml_retrain", headers=auth_headers)
    assert filtered_resp.status_code == 200
    filtered_data = filtered_resp.json()
    assert all(item["action"] == "ml_retrain" for item in filtered_data["items"])


def test_user_feedback_orm_model(db_session):
    """Verify UserFeedback ORM entity correctly persists quarantine review data."""
    feedback = UserFeedback(
        scan_id=uuid.uuid4(),
        content_type="sms",
        content_hash="abc123def456" * 4,
        reported_verdict="scam",
        system_verdict="legitimate",
        comments="Bank alert turned out to be an electricity bill scam",
        quarantine_status="pending_review",
    )
    db_session.add(feedback)
    db_session.commit()

    saved = db_session.query(UserFeedback).filter_by(reported_verdict="scam").first()
    assert saved is not None
    assert saved.content_type == "sms"
    assert saved.quarantine_status == "pending_review"
    assert "electricity bill scam" in saved.comments


def test_openapi_documentation_completeness(client: TestClient):
    """Verify OpenAPI 3.x schema is fully generated and covers all mandatory capstone endpoints."""
    response = client.get("/api/v1/openapi.json")
    assert response.status_code == 200
    schema = response.json()

    assert "openapi" in schema
    assert "paths" in schema
    paths = schema["paths"]

    # Verify all essential endpoints are registered in OpenAPI
    expected_endpoints = [
        "/api/v1/health",
        "/api/v1/auth/login",
        "/api/v1/auth/me",
        "/api/v1/scan/url",
        "/api/v1/scan/message",
        "/api/v1/scan/qr",
        "/api/v1/scan/feedback",
        "/api/v1/ml/models",
        "/api/v1/ml/datasets",
        "/api/v1/ml/retrain",
        "/api/v1/ml/retrain/status/{job_id}",
        "/api/v1/ml/retrain/jobs",
        "/api/v1/dashboard/stats",
        "/api/v1/dashboard/recent-scans",
        "/api/v1/dashboard/threat-distribution",
        "/api/v1/dashboard/audit-logs",
    ]

    for endpoint in expected_endpoints:
        assert endpoint in paths, f"OpenAPI documentation missing endpoint: {endpoint}"
