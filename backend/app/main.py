"""SMS Shield FastAPI Application Entrypoint."""

import logging
from contextlib import asynccontextmanager
from fastapi import FastAPI, Request, Response
from fastapi.middleware.cors import CORSMiddleware
from slowapi import _rate_limit_exceeded_handler
from slowapi.errors import RateLimitExceeded

from app.core.config import settings
from app.core.database import check_database_health, engine
from app.core.limiter import limiter
from app.api.router import api_router
from app.api.v1.endpoints.health import get_health, get_liveness, get_readiness

logging.basicConfig(
    level=logging.DEBUG if settings.DEBUG else logging.INFO,
    format="%(asctime)s [%(levelname)s] %(name)s: %(message)s",
)
logger = logging.getLogger("smsshield.api")


@asynccontextmanager
async def lifespan(app: FastAPI):
    """Lifespan context manager for startup and shutdown procedures."""
    logger.info(f"Starting {settings.PROJECT_NAME} v{settings.VERSION} [{settings.ENVIRONMENT}]")
    db_status = check_database_health()
    if db_status["status"] == "connected":
        logger.info(f"Database connection verified: {db_status['dialect']} (ping: {db_status['latency_ms']}ms)")
    else:
        logger.warning(f"Database connection degraded at startup: {db_status.get('error')}")

    yield

    logger.info("Shutting down SMS Shield AI Backend...")
    engine.dispose()
    logger.info("Database connection engine disposed.")


app = FastAPI(
    title=settings.PROJECT_NAME,
    version=settings.VERSION,
    description="Privacy-preserving AI backend for SMS scam detection and malicious URL inspection.",
    openapi_url=f"{settings.API_V1_STR}/openapi.json",
    docs_url="/docs",
    redoc_url="/redoc",
    lifespan=lifespan,
)

# Attach slowapi rate limiter state and exception handler
app.state.limiter = limiter
app.add_exception_handler(RateLimitExceeded, _rate_limit_exceeded_handler)

# Configure CORS
app.add_middleware(
    CORSMiddleware,
    allow_origins=settings.CORS_ORIGINS,
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)


@app.middleware("http")
async def add_security_headers(request: Request, call_next):
    """Adds defensive HTTP security headers to all outbound responses."""
    response: Response = await call_next(request)
    response.headers["X-Content-Type-Options"] = "nosniff"
    response.headers["X-Frame-Options"] = "DENY"
    response.headers["X-XSS-Protection"] = "1; mode=block"
    if settings.ENVIRONMENT == "production":
        response.headers["Strict-Transport-Security"] = "max-age=31536000; includeSubDomains; preload"
    return response


# Root-level health, liveness & readiness endpoints (direct for container orchestration)
app.add_api_route("/health", get_health, methods=["GET"], tags=["health"])
app.add_api_route("/health/live", get_liveness, methods=["GET"], tags=["health"])
app.add_api_route("/health/ready", get_readiness, methods=["GET"], tags=["health"])

# Include versioned API router
app.include_router(api_router)


@app.get("/", tags=["root"])
def root():
    """Welcome endpoint returning API service identification."""
    return {
        "service": settings.PROJECT_NAME,
        "version": settings.VERSION,
        "environment": settings.ENVIRONMENT,
        "docs_url": "/docs",
        "health_url": "/health",
    }
