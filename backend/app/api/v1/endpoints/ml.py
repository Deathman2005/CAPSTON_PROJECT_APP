"""API endpoints for Machine Learning model inspection, dataset registry, and training."""

import os
import json
from typing import List, Optional
from fastapi import APIRouter, Depends, HTTPException, Query, BackgroundTasks, status
from sqlalchemy.orm import Session

from app.core.database import get_db
from app.core.security import get_current_admin
from app.services.audit import record_audit_log
from app.ml.dataset import DatasetManager
from app.ml.trainer import SmsModelTrainer
from app.ml.service import SmsClassifierService, ARTIFACTS_DIR, METRICS_PATH
from app.ml.url_trainer import UrlModelTrainer
from app.ml.url_service import UrlClassifierService
from app.ml.job_tracker import RetrainJobTracker
from app.schemas.ml import (
    ModelVersionSchema,
    DatasetEntrySchema,
    RetrainResponseSchema,
    RetrainJobStatusSchema,
)

router = APIRouter(prefix="/ml", tags=["machine-learning"])
URL_METRICS_PATH = os.path.join(ARTIFACTS_DIR, "url_model_metrics.json")
job_tracker = RetrainJobTracker.get_instance()


@router.get(
    "/models",
    response_model=List[ModelVersionSchema],
    summary="Get Deployed Machine Learning Models",
    description="Returns active model versions with verified, un-fabricated evaluation metrics.",
)
def get_models():
    """Retrieve deployed model versions (both SMS NLP and URL Lexical classifiers)."""
    models = []

    if os.path.exists(METRICS_PATH):
        try:
            with open(METRICS_PATH, "r", encoding="utf-8") as f:
                models.append(ModelVersionSchema(**json.load(f)))
        except Exception:
            pass

    if os.path.exists(URL_METRICS_PATH):
        try:
            with open(URL_METRICS_PATH, "r", encoding="utf-8") as f:
                models.append(ModelVersionSchema(**json.load(f)))
        except Exception:
            pass

    if not models:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail="No deployed model metrics found on disk. Run training first.",
        )

    return models


@router.get(
    "/datasets",
    response_model=List[DatasetEntrySchema],
    summary="List Registered Datasets",
    description="Returns all registered datasets with source provenance, licensing, and record counts.",
)
def get_datasets():
    """List approved training and benchmark datasets."""
    datasets = DatasetManager.get_registered_datasets()
    return [
        DatasetEntrySchema(
            id=d.id,
            name=d.name,
            source_citation=d.source_citation,
            license=d.license,
            record_count=d.record_count,
            language=d.language,
            classes=d.classes,
        )
        for d in datasets
    ]


@router.post(
    "/retrain",
    response_model=RetrainResponseSchema,
    summary="Trigger Model Retraining",
    description="Executes training pipeline across model candidates synchronously or in background, deploying winning models.",
)
def retrain_models(
    background_tasks: BackgroundTasks,
    async_mode: bool = Query(default=False, description="Execute retraining asynchronously in background"),
    db: Session = Depends(get_db),
    current_admin: str = Depends(get_current_admin),
):
    """Retrain and evaluate both SMS and URL classification algorithms."""
    if async_mode:
        job_id = job_tracker.create_job(triggered_by=current_admin)
        record_audit_log(
            db=db,
            actor_username=current_admin,
            action="ml_retrain",
            target_resource="models",
            status="scheduled",
            details={"async_mode": True, "job_id": job_id},
        )
        background_tasks.add_task(job_tracker.execute_retrain_task, job_id)
        return RetrainResponseSchema(
            status="in_progress",
            selected_model="background_task_scheduled",
            version_id="pending",
            test_pr_auc=0.0,
            test_f1_score=0.0,
            job_id=job_id,
        )

    # Synchronous execution
    job_id = job_tracker.create_job(triggered_by=current_admin)
    job_tracker.update_job(job_id, "in_progress", 20, "training_synchronously")

    # Retrain SMS model
    sms_trainer = SmsModelTrainer()
    sms_results = sms_trainer.train_and_evaluate()
    SmsClassifierService.get_instance()._load_artifacts()

    # Retrain URL model
    url_trainer = UrlModelTrainer()
    url_results = url_trainer.train_and_evaluate()
    UrlClassifierService.get_instance()._load_artifacts()

    avg_pr_auc = round((sms_results["metrics"]["pr_auc"] + url_results["metrics"]["pr_auc"]) / 2, 4)
    avg_f1 = round((sms_results["metrics"]["f1_score"] + url_results["metrics"]["f1_score"]) / 2, 4)

    job_tracker.update_job(
        job_id,
        "completed",
        100,
        "retraining_completed_successfully",
        result={
            "selected_model": f"sms:{sms_results['algorithm']}|url:{url_results['algorithm']}",
            "version_id": f"{sms_results['version_id']}|{url_results['version_id']}",
            "test_pr_auc": avg_pr_auc,
            "test_f1_score": avg_f1,
        },
    )

    record_audit_log(
        db=db,
        actor_username=current_admin,
        action="ml_retrain",
        target_resource="models",
        status="completed",
        details={
            "async_mode": False,
            "job_id": job_id,
            "selected_model": f"sms:{sms_results['algorithm']}|url:{url_results['algorithm']}",
            "avg_pr_auc": avg_pr_auc,
        },
    )

    return RetrainResponseSchema(
        status="success",
        selected_model=f"sms:{sms_results['algorithm']}|url:{url_results['algorithm']}",
        version_id=f"{sms_results['version_id']}|{url_results['version_id']}",
        test_pr_auc=avg_pr_auc,
        test_f1_score=avg_f1,
        job_id=job_id,
    )


@router.get(
    "/retrain/status/{job_id}",
    response_model=RetrainJobStatusSchema,
    summary="Get Retraining Job Status",
    description="Returns real-time progress percentage, current training step, and results for a background retraining job.",
)
def get_retrain_status(
    job_id: str,
    current_admin: str = Depends(get_current_admin),
):
    """Inspect background model retraining status."""
    job_info = job_tracker.get_job(job_id)
    if not job_info:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail=f"Retrain job '{job_id}' not found.",
        )
    return RetrainJobStatusSchema(**job_info)


@router.get(
    "/retrain/jobs",
    response_model=List[RetrainJobStatusSchema],
    summary="List Recent Retraining Jobs",
    description="Lists history of background model retraining jobs with statuses and performance summaries.",
)
def list_retrain_jobs(
    limit: int = Query(default=10, ge=1, le=100),
    current_admin: str = Depends(get_current_admin),
):
    """Retrieve history of recent model retraining jobs."""
    jobs = job_tracker.list_jobs(limit=limit)
    return [RetrainJobStatusSchema(**j) for j in jobs]
