"""Security audit trail logging helper for administrative actions and security events."""

import json
import logging
from typing import Optional, Dict, Any
from sqlalchemy.orm import Session
from app.models.admin import AuditLog

logger = logging.getLogger("smsshield.audit")


def record_audit_log(
    db: Session,
    actor_username: str,
    action: str,
    target_resource: Optional[str] = None,
    ip_address: Optional[str] = None,
    status: str = "success",
    details: Optional[Dict[str, Any]] = None,
) -> Optional[AuditLog]:
    """Records an immutable security audit trail event in the database."""
    try:
        log_entry = AuditLog(
            actor_username=actor_username,
            action=action,
            target_resource=target_resource,
            ip_address=ip_address,
            status=status,
            details=json.dumps(details) if details else None,
        )
        db.add(log_entry)
        db.commit()
        return log_entry
    except Exception as e:
        logger.warning(f"Failed to record audit log: {e}")
        db.rollback()
        return None
