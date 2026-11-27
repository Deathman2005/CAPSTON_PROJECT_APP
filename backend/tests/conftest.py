"""Pytest configuration and shared fixtures for backend testing."""

import os
import pytest
from sqlalchemy import create_engine
from sqlalchemy.orm import sessionmaker
from sqlalchemy.pool import StaticPool
from starlette.testclient import TestClient

# Set testing environment variables before importing app
os.environ["ENVIRONMENT"] = "testing"
os.environ["DATABASE_URL"] = "sqlite:///:memory:"

from app.core.database import get_db
import app.core.database as db_module
from app.main import app
from app.models.base import Base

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
