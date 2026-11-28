"""Pydantic schemas for Machine Learning models and dataset registry."""

from datetime import datetime
from typing import List, Dict, Any, Optional
from pydantic import BaseModel, Field


class ModelMetricsSchema(BaseModel):
    """Real evaluation metrics computed on held-out test split."""

    precision: float
    recall: float
    f1_score: float
    accuracy: float
    roc_auc: float
    pr_auc: float
    confusion_matrix: List[List[int]]


class ModelVersionSchema(BaseModel):
    """Detailed model registry entry."""

    version_id: str
    algorithm: str
    deployed_at: str
    metrics: ModelMetricsSchema
    dataset_records: int = 0
    train_size: int = 0
    test_size: int = 0
    all_candidates: Dict[str, Any] = Field(default_factory=dict)


class DatasetEntrySchema(BaseModel):
    """Dataset registry provenance entry."""

    id: str
    name: str
    source_citation: str
    license: str
    record_count: int
    language: str
    classes: List[str]


class RetrainResponseSchema(BaseModel):
    """Response returned upon retraining pipeline execution."""

    status: str
    selected_model: str
    version_id: str
    test_pr_auc: float
    test_f1_score: float
    job_id: Optional[str] = None


class RetrainJobStatusSchema(BaseModel):
    """Status report for an asynchronous model retraining background task."""

    job_id: str
    status: str = Field(..., description="'pending', 'in_progress', 'completed', or 'failed'")
    progress_pct: int = Field(..., ge=0, le=100)
    current_step: str
    result: Optional[Dict[str, Any]] = None
    error_message: Optional[str] = None
    triggered_by: str = "admin"
    started_at: datetime
    completed_at: Optional[datetime] = None


