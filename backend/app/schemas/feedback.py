"""Pydantic schemas for user fraud feedback and false positive/negative quarantine reports."""

import uuid
from datetime import datetime, timezone
from typing import Optional
from pydantic import BaseModel, Field


class FeedbackSubmissionRequest(BaseModel):
    """Payload for submitting false positive or false negative fraud reports."""

    scan_id: Optional[uuid.UUID] = Field(
        None,
        description="Associated scan inquiry UUID if feedback relates to a previous scan",
    )
    content_type: str = Field(
        ...,
        pattern="^(sms|url|qr|upi)$",
        description="Type of content reported: 'sms', 'url', 'qr', or 'upi'",
        examples=["sms"],
    )
    reported_text: Optional[str] = Field(
        None,
        max_length=4096,
        description="Optional payload snippet or indicator reported by user",
    )
    reported_verdict: str = Field(
        ...,
        pattern="^(legitimate|scam)$",
        description="User assessment: 'legitimate' (false positive report) or 'scam' (false negative report)",
        examples=["scam"],
    )
    system_verdict: Optional[str] = Field(
        None,
        description="System verdict originally assigned: 'SAFE', 'SUSPICIOUS', or 'MALICIOUS'",
    )
    comments: Optional[str] = Field(
        None,
        max_length=1000,
        description="Optional additional context or explanation from the user",
    )


class FeedbackSubmissionResponse(BaseModel):
    """Confirmation response for a quarantined feedback submission."""

    feedback_id: uuid.UUID = Field(default_factory=uuid.uuid4)
    status: str = Field("quarantined", description="'quarantined' awaiting retraining audit")
    content_type: str
    reported_verdict: str
    message: str = Field(
        "Feedback successfully received and placed in security quarantine for validation.",
        description="Acknowledgement message",
    )
    timestamp: datetime = Field(default_factory=lambda: datetime.now(timezone.utc))
