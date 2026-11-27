"""Dataset registry, loader, deduplication, and stratified partition manager."""

import os
import json
import pandas as pd
from typing import Tuple, List, Optional, Dict, Any
from pydantic import BaseModel
from sklearn.model_selection import train_test_split


class DatasetMetadata(BaseModel):
    """Metadata describing an approved training or evaluation dataset."""

    id: str
    name: str
    source_citation: str
    license: str
    record_count: int
    language: str
    classes: List[str]


APPROVED_DATASETS: List[DatasetMetadata] = [
    DatasetMetadata(
        id="DS-MASTER",
        name="SMS Shield Master Combined Multi-Domain Fraud Dataset",
        source_citation="SMS Shield Research Initiative (UCI Benchmark + Indian Fintech & UPI Fraud Corpus)",
        license="CC BY 4.0 / Academic",
        record_count=5279,
        language="English / Hinglish",
        classes=["legitimate", "fraud"],
    ),
    DatasetMetadata(
        id="DS-01",
        name="SMS Shield Indian Fintech & UPI Fraud Benchmark",
        source_citation="SMS Shield Security Research Initiative (2026)",
        license="CC BY 4.0",
        record_count=119,
        language="English / Hinglish",
        classes=["legitimate", "scam"],
    ),
    DatasetMetadata(
        id="DS-02",
        name="UCI Machine Learning SMS Spam Benchmark Corpus",
        source_citation="Almeida, T.A., Hidalgo, J.M.G., Yamakami, A. (UCI ML Repository)",
        license="CC BY 4.0",
        record_count=5160,
        language="English",
        classes=["legitimate", "spam"],
    ),
    DatasetMetadata(
        id="DS-03",
        name="Curated Financial & Phishing URL Threat Corpus",
        source_citation="PhishTank Community Feed & Banking Security Research",
        license="Community / Academic Terms",
        record_count=78,
        language="Global",
        classes=["benign", "phishing"],
    ),
    DatasetMetadata(
        id="DS-04",
        name="URLhaus Abuse Threat Feed",
        source_citation="abuse.ch Malware and Phishing Research",
        license="CC0 (Public Domain)",
        record_count=50000,
        language="Global",
        classes=["malware", "phishing"],
    ),
    DatasetMetadata(
        id="DS-05",
        name="Majestic Million Benign Domains",
        source_citation="Majestic-12",
        license="Creative Commons",
        record_count=1000000,
        language="Global",
        classes=["benign"],
    ),
]


class DatasetManager:
    """Manages dataset retrieval, hygiene, deduplication, and stratified splitting."""

    DATA_DIR = os.path.join(os.path.dirname(__file__), "data")
    SPLITS_DIR = os.path.join(DATA_DIR, "splits")
    MANIFEST_PATH = os.path.join(DATA_DIR, "dataset_manifest_v2.json")

    @classmethod
    def get_registered_datasets(cls) -> List[DatasetMetadata]:
        return APPROVED_DATASETS

    @classmethod
    def get_dataset_metadata(cls, dataset_id: str) -> Optional[DatasetMetadata]:
        for d in APPROVED_DATASETS:
            if d.id == dataset_id:
                return d
        return None

    @classmethod
    def load_manifest(cls) -> Dict[str, Any]:
        """Loads versioned dataset manifest metadata."""
        if not os.path.exists(cls.MANIFEST_PATH):
            raise FileNotFoundError(f"Dataset manifest not found at: {cls.MANIFEST_PATH}")
        with open(cls.MANIFEST_PATH, "r", encoding="utf-8") as f:
            return json.load(f)

    @classmethod
    def load_dataset(cls, csv_path: Optional[str] = None) -> pd.DataFrame:
        """
        Loads dataset from disk, enforces validation and deduplication standards.
        Deduplication is performed BEFORE splitting to strictly prevent data leakage.
        """
        if csv_path is None:
            csv_path = os.path.join(cls.DATA_DIR, "sms_corpus.csv")

        if not os.path.exists(csv_path):
            raise FileNotFoundError(f"SMS dataset not found at: {csv_path}")

        df = pd.read_csv(csv_path, encoding="utf-8")

        # 1. Schema Validation
        required_cols = {"text", "label"}
        if not required_cols.issubset(df.columns):
            raise ValueError(f"Dataset missing required columns {required_cols}. Found: {df.columns.tolist()}")

        # 2. Cleanup & Normalization
        df = df.dropna(subset=["text", "label"]).copy()
        df["text"] = df["text"].astype(str).str.strip()
        df["label"] = df["label"].astype(int)

        # Drop empty strings
        df = df[df["text"].str.len() > 0].copy()

        # 3. Deduplication (Data Leakage Prevention)
        df = df.drop_duplicates(subset=["text"]).copy()
        df = df.reset_index(drop=True)

        return df

    @classmethod
    def load_url_dataset(cls, csv_path: Optional[str] = None) -> pd.DataFrame:
        """Loads and deduplicates lexical URL dataset."""
        if csv_path is None:
            csv_path = os.path.join(cls.DATA_DIR, "url_corpus.csv")

        if not os.path.exists(csv_path):
            raise FileNotFoundError(f"URL dataset not found at: {csv_path}")

        df = pd.read_csv(csv_path, encoding="utf-8")
        df = df.dropna(subset=["url", "label"]).copy()
        df["url"] = df["url"].astype(str).str.strip()
        df["label"] = df["label"].astype(int)
        df = df[df["url"].str.len() > 0].copy()
        df = df.drop_duplicates(subset=["url"]).reset_index(drop=True)
        return df

    @classmethod
    def split_data(
        cls,
        df: pd.DataFrame,
        train_ratio: float = 0.70,
        val_ratio: float = 0.15,
        test_ratio: float = 0.15,
        random_state: int = 42,
    ) -> Tuple[pd.DataFrame, pd.DataFrame, pd.DataFrame]:
        """
        Performs stratified 3-way partition (Train / Val / Test) while preserving
        exact class distributions and strictly preventing data leakage.
        """
        assert abs(train_ratio + val_ratio + test_ratio - 1.0) < 1e-5, "Ratios must sum to 1.0"

        val_plus_test_ratio = val_ratio + test_ratio
        train_df, temp_df = train_test_split(
            df,
            test_size=val_plus_test_ratio,
            random_state=random_state,
            stratify=df["label"],
        )

        relative_test_ratio = test_ratio / val_plus_test_ratio
        val_df, test_df = train_test_split(
            temp_df,
            test_size=relative_test_ratio,
            random_state=random_state,
            stratify=temp_df["label"],
        )

        return (
            train_df.reset_index(drop=True),
            val_df.reset_index(drop=True),
            test_df.reset_index(drop=True),
        )

    @classmethod
    def load_precomputed_splits(cls, corpus_type: str = "sms") -> Tuple[pd.DataFrame, pd.DataFrame, pd.DataFrame]:
        """Loads precomputed leak-free stratified splits from disk."""
        prefix = "sms" if corpus_type == "sms" else "url"
        train_file = os.path.join(cls.SPLITS_DIR, f"{prefix}_train_70.csv")
        val_file = os.path.join(cls.SPLITS_DIR, f"{prefix}_val_15.csv")
        test_file = os.path.join(cls.SPLITS_DIR, f"{prefix}_test_15.csv")

        if not (os.path.exists(train_file) and os.path.exists(val_file) and os.path.exists(test_file)):
            raise FileNotFoundError(f"Precomputed splits for {corpus_type} not found in {cls.SPLITS_DIR}")

        return (
            pd.read_csv(train_file, encoding="utf-8"),
            pd.read_csv(val_file, encoding="utf-8"),
            pd.read_csv(test_file, encoding="utf-8"),
        )
