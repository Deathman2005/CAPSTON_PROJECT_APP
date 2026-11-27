"""API endpoints for administrator authentication."""

from fastapi import APIRouter, Depends, HTTPException, Request, status

from app.core.config import settings
from app.core.limiter import limiter
from app.core.security import (
    create_access_token,
    verify_admin_credentials,
    get_current_admin,
)
from app.schemas.auth import LoginRequest, TokenResponse, AdminUserResponse

router = APIRouter(prefix="/auth", tags=["Authentication"])


@router.post(
    "/login",
    response_model=TokenResponse,
    summary="Administrator Login",
    description="Authenticates administrator credentials and returns a signed JWT access token.",
)
@limiter.limit(settings.RATE_LIMIT_AUTH_PER_MINUTE)
def login(request: Request, body: LoginRequest):
    """Validate credentials and issue JWT bearer access token."""
    if not verify_admin_credentials(body.username, body.password):
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Invalid administrator credentials.",
            headers={"WWW-Authenticate": "Bearer"},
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
