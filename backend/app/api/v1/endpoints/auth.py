"""API endpoints for administrator authentication."""

from fastapi import APIRouter, Depends, HTTPException, Request, status
from sqlalchemy.orm import Session

from app.core.config import settings
from app.core.database import get_db
from app.core.limiter import limiter
from app.core.security import (
    create_access_token,
    verify_admin_credentials,
    get_current_admin,
)
from app.schemas.auth import LoginRequest, TokenResponse, AdminUserResponse
from app.services.audit import record_audit_log

router = APIRouter(prefix="/auth", tags=["Authentication"])


@router.post(
    "/login",
    response_model=TokenResponse,
    summary="Administrator Login",
    description="Authenticates administrator credentials and returns a signed JWT access token.",
)
@limiter.limit(settings.RATE_LIMIT_AUTH_PER_MINUTE)
def login(request: Request, body: LoginRequest, db: Session = Depends(get_db)):
    """Validate credentials and issue JWT bearer access token."""
    client_ip = request.client.host if request.client else "unknown"
    if not verify_admin_credentials(body.username, body.password):
        record_audit_log(
            db,
            actor_username=body.username or "anonymous",
            action="auth_login_failed",
            target_resource="/auth/login",
            ip_address=client_ip,
            status="failed",
            details={"reason": "invalid_credentials"},
        )
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Invalid administrator credentials.",
            headers={"WWW-Authenticate": "Bearer"},
        )

    record_audit_log(
        db,
        actor_username=body.username,
        action="auth_login_success",
        target_resource="/auth/login",
        ip_address=client_ip,
        status="success",
    )
    token = create_access_token(subject=body.username, role="admin")
    return TokenResponse(
        access_token=token,
        token_type="bearer",
        expires_in_seconds=settings.ACCESS_TOKEN_EXPIRE_MINUTES * 60,
        username=body.username,
    )


@router.get(
    "/me",
    response_model=AdminUserResponse,
    summary="Get Authenticated Admin Profile",
    description="Returns profile metadata for the currently authorized administrator.",
)
def get_me(current_admin: str = Depends(get_current_admin)):
    """Retrieve identity of currently authenticated administrator."""
    return AdminUserResponse(
        username=current_admin,
        role="admin",
        is_active=True,
    )
