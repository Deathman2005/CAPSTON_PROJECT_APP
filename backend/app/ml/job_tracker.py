"""Asynchronous Background Retraining Job Manager and Tracker."""

import uuid
import json
import logging
from datetime import datetime, timezone
from typing import Dict, Any, List, Optional
import threading

from app.ml.trainer import SmsModelTrainer
from app.ml.url_trainer import UrlModelTrainer
from app.ml.service import SmsClassifierService
from app.ml.url_service import UrlClassifierService
from app.core.database import SessionLocal
from app.models.admin import RetrainJobRecord

logger = logging.getLogger("smsshield.ml.job_tracker")


class RetrainJobTracker:
    """
    Thread-safe tracker managing background model retraining jobs,
    reporting real-time progress percentages, and persisting job audit records.
    """

    _instance: Optional["RetrainJobTracker"] = None
    _lock = threading.Lock()

    def __init__(self):
        self._jobs: Dict[str, Dict[str, Any]] = {}

    @classmethod
    def get_instance(cls) -> "RetrainJobTracker":
        with cls._lock:
            if cls._instance is None:
                cls._instance = cls()
            return cls._instance

    def create_job(self, triggered_by: str = "admin") -> str:
        """Initializes a new retraining job and records it in memory and DB."""
        job_id = str(uuid.uuid4())
        now = datetime.now(timezone.utc)
        job_data = {
            "job_id": job_id,
            "status": "pending",
            "progress_pct": 0,
            "current_step": "job_registered",
            "result": None,
            "error_message": None,
            "triggered_by": triggered_by,
            "started_at": now,
            "completed_at": None,
        }

        with self._lock:
            self._jobs[job_id] = job_data

        # Persist to database if available
        try:
            with SessionLocal() as db:
                record = RetrainJobRecord(
                    id=uuid.UUID(job_id),
                    job_id=job_id,
                    status="pending",
                    progress_pct=0,
                    current_step="job_registered",
                    triggered_by=triggered_by,
                    started_at=now,
                )
                db.add(record)
                db.commit()
        except Exception as e:
            logger.warning(f"Could not persist initial retrain job to DB: {e}")

        return job_id

    def update_job(
        self,
        job_id: str,
        status: str,
        progress_pct: int,
        current_step: str,
        result: Optional[Dict[str, Any]] = None,
        error_message: Optional[str] = None,
    ):
        """Updates job progress and status in memory and database."""
        now = datetime.now(timezone.utc)
        with self._lock:
            if job_id in self._jobs:
                self._jobs[job_id]["status"] = status
                self._jobs[job_id]["progress_pct"] = progress_pct
                self._jobs[job_id]["current_step"] = current_step
                if result:
                    self._jobs[job_id]["result"] = result
                if error_message:
                    self._jobs[job_id]["error_message"] = error_message
                if status in ("completed", "failed"):
                    self._jobs[job_id]["completed_at"] = now

        try:
            with SessionLocal() as db:
                record = db.query(RetrainJobRecord).filter_by(job_id=job_id).first()
                if record:
                    record.status = status
                    record.progress_pct = progress_pct
                    record.current_step = current_step
                    if result:
                        record.result_json = json.dumps(result)
                    if error_message:
                        record.error_message = error_message
                    if status in ("completed", "failed"):
                        record.completed_at = now
                    db.commit()
        except Exception as e:
            logger.warning(f"Could not update retrain job in DB: {e}")

    def get_job(self, job_id: str) -> Optional[Dict[str, Any]]:
        """Retrieves job state from memory or database fallback."""
        with self._lock:
            if job_id in self._jobs:
                return dict(self._jobs[job_id])

        # DB fallback
        try:
            with SessionLocal() as db:
                record = db.query(RetrainJobRecord).filter_by(job_id=job_id).first()
                if record:
                    return {
                        "job_id": record.job_id,
                        "status": record.status,
                        "progress_pct": record.progress_pct,
                        "current_step": record.current_step,
                        "result": json.loads(record.result_json) if record.result_json else None,
                        "error_message": record.error_message,
                        "triggered_by": record.triggered_by,
                        "started_at": record.started_at,
                        "completed_at": record.completed_at,
                    }
        except Exception as e:
            logger.warning(f"Could not fetch retrain job from DB: {e}")

        return None

    def list_jobs(self, limit: int = 20) -> List[Dict[str, Any]]:
        """Returns recent retraining jobs."""
        with self._lock:
            mem_jobs = list(self._jobs.values())
        if mem_jobs:
            return sorted(mem_jobs, key=lambda j: j["started_at"], reverse=True)[:limit]

        try:
            with SessionLocal() as db:
                records = db.query(RetrainJobRecord).order_by(RetrainJobRecord.started_at.desc()).limit(limit).all()
                return [
                    {
                        "job_id": r.job_id,
                        "status": r.status,
                        "progress_pct": r.progress_pct,
                        "current_step": r.current_step,
                        "result": json.loads(r.result_json) if r.result_json else None,
                        "error_message": r.error_message,
                        "triggered_by": r.triggered_by,
                        "started_at": r.started_at,
                        "completed_at": r.completed_at,
                    }
                    for r in records
                ]
        except Exception:
            return []

    def execute_retrain_task(self, job_id: str):
        """
        Executes the multi-model retraining pipeline sequentially as a background job,
        updating progress percentages and persisting newly trained model artifacts.
        """
        logger.info(f"Starting background retraining job {job_id}...")
        try:
            # Step 1: Initializing environment
            self.update_job(job_id, "in_progress", 10, "initializing_datasets_and_splits")

            # Step 2: Training SMS candidates
            self.update_job(job_id, "in_progress", 30, "training_sms_candidate_classifiers")
            sms_trainer = SmsModelTrainer()
            sms_results = sms_trainer.train_and_evaluate()

            # Step 3: Training URL candidates
            self.update_job(job_id, "in_progress", 60, "training_url_lexical_classifiers")
            url_trainer = UrlModelTrainer()
            url_results = url_trainer.train_and_evaluate()

            # Step 4: Refreshing runtime inference instances
            self.update_job(job_id, "in_progress", 85, "reloading_production_model_artifacts")
            SmsClassifierService.get_instance()._load_artifacts()
            UrlClassifierService.get_instance()._load_artifacts()

            # Step 5: Completed successfully
            combined_result = {
                "status": "success",
                "selected_model": f"sms:{sms_results['algorithm']}|url:{url_results['algorithm']}",
                "sms": {
                    "version_id": sms_results["version_id"],
                    "algorithm": sms_results["algorithm"],
                    "test_pr_auc": sms_results["metrics"]["pr_auc"],
                    "test_f1": sms_results["metrics"]["f1_score"],
                    "test_accuracy": sms_results["metrics"]["accuracy"],
                },
                "url": {
                    "version_id": url_results["version_id"],
                    "algorithm": url_results["algorithm"],
                    "test_pr_auc": url_results["metrics"]["pr_auc"],
                    "test_f1": url_results["metrics"]["f1_score"],
                },
            }
            self.update_job(
                job_id,
                "completed",
                100,
                "retraining_completed_successfully",
                result=combined_result,
            )
            logger.info(f"Background retraining job {job_id} completed successfully.")

        except Exception as e:
            logger.error(f"Background retraining job {job_id} failed: {e}", exc_info=True)
            self.update_job(
                job_id,
                "failed",
                0,
                "retraining_failed",
                error_message=str(e),
            )
