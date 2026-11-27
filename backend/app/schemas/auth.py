"""Pydantic schemas for administrator authentication and JWT tokens."""

from pydantic import BaseModel, Field


class LoginRequest(BaseModel):
    """Payload for administrator login."""
    username: str = Field(..., description="Administrator username", min_length=1)
    password: str = Field(..., description="Administrator password", min_length=1)


class TokenResponse(BaseModel):
    """Response payload containing JWT bearer token."""
    access_token: str = Field(..., description="JWT Bearer access token")
    token_type: str = Field(default="bearer", description="Token type")
    expires_in_seconds: int = Field(..., description="Token validity duration in seconds")
    username: str = Field(..., description="Authenticated username")


class AdminUserResponse(BaseModel):
    """Profile representation of authenticated administrator."""
    username: str = Field(..., description="Admin username")
    role: str = Field(default="admin", description="Authorization role")
    is_active: bool = Field(default=True, description="Account active status")
