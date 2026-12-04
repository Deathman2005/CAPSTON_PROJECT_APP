"""Pytest configuration and shared fixtures for backend testing."""

import os
import pytest
from sqlalchemy import create_engine
from sqlalchemy.orm import sessionmaker
from sqlalchemy.pool import StaticPool
from starlette.testclient import TestClient

# Set testing environment variables before importing app so tests are strictly
# isolated from production .env secrets, external LLMs, and cloud databases.
os.environ["ENVIRONMENT"] = "testing"
os.environ["DATABASE_URL"] = "sqlite:///:memory:"
os.environ["GROQ_API_KEY"] = ""
os.environ["GOOGLE_SAFE_BROWSING_API_KEY"] = ""
os.environ["VIRUSTOTAL_API_KEY"] = ""

from app.core.database import get_db
import app.core.database as db_module
from app.main import app
from app.models.base import Base
from app.core.security import create_access_token
from app.core.limiter import limiter

# Create a shared in-memory SQLite engine with StaticPool
TEST_DATABASE_URL = "sqlite:///:memory:"
test_engine = create_engine(
    TEST_DATABASE_URL,
    connect_args={"check_same_thread": False},
    poolclass=StaticPool,
)
TestingSessionLocal = sessionmaker(
    bind=test_engine,
    autocommit=False,
    autoflush=False,
    expire_on_commit=False,
)

# Patch the engine and SessionLocal in app.core.database so health checks and direct SessionLocal calls use test_engine
db_module.engine = test_engine
db_module.SessionLocal = TestingSessionLocal


def override_get_db():
    """Yield a test session bound to the in-memory engine."""
    db = TestingSessionLocal()
    try:
        yield db
    finally:
        db.close()


app.dependency_overrides[get_db] = override_get_db


@pytest.fixture(scope="session", autouse=True)
def setup_test_database():
    """Create all tables in memory once for the test session."""
    Base.metadata.create_all(bind=test_engine)
    yield
    Base.metadata.drop_all(bind=test_engine)


@pytest.fixture(autouse=True)
def reset_limiter_for_tests():
    """Ensure limiter is disabled by default for unit tests to prevent cross-test rate limit bleed."""
    was_enabled = limiter.enabled
    limiter.enabled = False
    yield
    limiter.enabled = was_enabled


@pytest.fixture
def db_session():
    """Yield a clean database session for a test, with cleanup."""
    db = TestingSessionLocal()
    try:
        yield db
    finally:
        db.close()
        # Clean table data between test functions without dropping schema
        with test_engine.begin() as conn:
            for table in reversed(Base.metadata.sorted_tables):
                conn.execute(table.delete())


@pytest.fixture
def client():
    """Yield a TestClient for testing FastAPI endpoints."""
    with TestClient(app) as test_client:
        yield test_client


@pytest.fixture
def admin_token() -> str:
    """Yield a valid JWT access token for admin endpoints."""
    return create_access_token(subject="admin", role="admin")


@pytest.fixture
def auth_headers(admin_token: str) -> dict:
    """Yield Authorization headers with valid admin Bearer token."""
    return {"Authorization": f"Bearer {admin_token}"}
