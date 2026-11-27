"""API endpoint for submitting user false positive/negative fraud reports to security quarantine."""

import uuid
import hashlib
from datetime import datetime, timezone
from fastapi import APIRouter, Depends, HTTPException, Request, status
from sqlalchemy.orm import Session

from app.core.config import settings
from app.core.database import get_db
from app.core.limiter import limiter
from app.models.scan import UserFeedback
from app.schemas.feedback import FeedbackSubmissionRequest, FeedbackSubmissionResponse

router = APIRouter(prefix="/scan", tags=["feedback"])


@router.post(
    "/feedback",
    response_model=FeedbackSubmissionResponse,
    status_code=status.HTTP_201_CREATED,
    summary="Submit Detection Feedback for Quarantine Review",
    description="Allows users or automated clients to report false positives or false negatives into a quarantined queue for model retraining and audit.",
)
@limiter.limit(settings.RATE_LIMIT_SCAN_PER_MINUTE)
async def submit_scan_feedback(
    request: Request,
    payload: FeedbackSubmissionRequest,
    db: Session = Depends(get_db),
):
    """Stores user detection feedback in the quarantine database."""
    content_raw = (payload.reported_text or "").strip()
    content_hash = hashlib.sha256(content_raw.encode("utf-8")).hexdigest() if content_raw else "0" * 64
    feedback_id = uuid.uuid4()

    feedback_record = UserFeedback(
        id=feedback_id,
        scan_id=payload.scan_id,
        content_type=payload.content_type,
        content_hash=content_hash,
        reported_verdict=payload.reported_verdict,
        system_verdict=payload.system_verdict,
        comments=payload.comments,
        quarantine_status="pending_review",
        submitted_at=datetime.now(timezone.utc),
    )

    try:
        db.add(feedback_record)
        db.commit()
    except Exception as e:
        db.rollback()
        raise HTTPException(
            status_code=status.HTTP_500_INTERNAL_SERVER_ERROR,
            detail=f"Failed to record feedback: {str(e)}",
        )

    return FeedbackSubmissionResponse(
        feedback_id=feedback_id,
        status="quarantined",
        content_type=payload.content_type,
        reported_verdict=payload.reported_verdict,
        message="Feedback successfully received and placed in security quarantine for model validation.",
        timestamp=datetime.now(timezone.utc),
    )
