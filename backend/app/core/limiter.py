"""Rate limiting module using slowapi."""

from slowapi import Limiter
from slowapi.util import get_remote_address

from app.core.config import settings

# Initialize centralized Limiter
# In testing mode, limiter can be conditionally disabled or tested explicitly
limiter = Limiter(
    key_func=get_remote_address,
    enabled=settings.RATE_LIMITING_ENABLED and settings.ENVIRONMENT != "testing",
    default_limits=["120/minute"],
)
