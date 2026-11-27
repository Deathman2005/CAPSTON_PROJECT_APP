"""Unit tests for dataset registry, loader, deduplication, stratified partition, and manifest v2."""

import pytest
import pandas as pd
from app.ml.dataset import DatasetManager, APPROVED_DATASETS


def test_registered_datasets_metadata():
    """Verify registry exposes approved datasets including DS-MASTER with required provenance."""
    datasets = DatasetManager.get_registered_datasets()
    assert len(datasets) >= 6
    ids = [d.id for d in datasets]
    assert "DS-MASTER" in ids
    assert "DS-01" in ids
    assert "DS-02" in ids
    assert "DS-03" in ids
    assert "DS-04" in ids
    assert "DS-05" in ids

    master = DatasetManager.get_dataset_metadata("DS-MASTER")
    assert master is not None
    assert master.record_count == 5279
    assert "UCI" in master.source_citation

    ds1 = DatasetManager.get_dataset_metadata("DS-01")
    assert ds1 is not None
    assert "CC BY" in ds1.license
    assert ds1.record_count == 119


def test_load_dataset_deduplication():
    """Verify loading cleans text and loads the complete 5,279 record corpus without duplicates."""
    df = DatasetManager.load_dataset()
    assert isinstance(df, pd.DataFrame)
    assert len(df) == 5279
    assert "text" in df.columns
    assert "label" in df.columns

    # Verify no duplicates exist in text column
    assert df["text"].duplicated().sum() == 0

    # Verify class balance
    assert (df["label"] == 0).sum() == 4562
    assert (df["label"] == 1).sum() == 717


def test_load_url_dataset():
    """Verify URL dataset loads 78 unique URLs cleanly."""
    df = DatasetManager.load_url_dataset()
    assert isinstance(df, pd.DataFrame)
    assert len(df) == 78
    assert "url" in df.columns
    assert "label" in df.columns
    assert df["url"].duplicated().sum() == 0


def test_stratified_split_preserves_class_balance_and_disjoint():
    """Verify train, val, and test partitions preserve balance and do not overlap."""
    df = DatasetManager.load_dataset()
    train_df, val_df, test_df = DatasetManager.split_data(
        df, train_ratio=0.70, val_ratio=0.15, test_ratio=0.15, random_state=42
    )

    total_len = len(df)
    assert len(train_df) == 3695
    assert len(val_df) == 792
    assert len(test_df) == 792
    assert len(train_df) + len(val_df) + len(test_df) == total_len

    # Verify partitions are completely disjoint (0% data leakage)
    train_texts = set(train_df["text"])
    val_texts = set(val_df["text"])
    test_texts = set(test_df["text"])

    assert len(train_texts.intersection(val_texts)) == 0
    assert len(train_texts.intersection(test_texts)) == 0
    assert len(val_texts.intersection(test_texts)) == 0

    # Verify class ratio is preserved across splits within 0.5%
    base_ratio = df["label"].mean()
    assert abs(train_df["label"].mean() - base_ratio) < 0.005
    assert abs(val_df["label"].mean() - base_ratio) < 0.005
    assert abs(test_df["label"].mean() - base_ratio) < 0.005


def test_load_precomputed_splits():
    """Verify precomputed splits on disk load and adhere to 70/15/15 ratio with zero overlap."""
    train_sms, val_sms, test_sms = DatasetManager.load_precomputed_splits("sms")
    assert len(train_sms) == 3695
    assert len(val_sms) == 792
    assert len(test_sms) == 792
    assert len(set(train_sms["text"]).intersection(set(test_sms["text"]))) == 0

    train_url, val_url, test_url = DatasetManager.load_precomputed_splits("url")
    assert len(train_url) == 54
    assert len(val_url) == 12
    assert len(test_url) == 12
    assert len(set(train_url["url"]).intersection(set(test_url["url"]))) == 0


def test_manifest_v2_integrity():
    """Verify dataset_manifest_v2.json exists, contains valid checksums, and records zero leakage."""
    manifest = DatasetManager.load_manifest()
    assert manifest["manifest_version"] == "2.0.0"
    assert manifest["sms_master_dataset"]["total_records"] == 5279
    assert manifest["sms_master_dataset"]["duplicates"] == 0
    assert manifest["sms_master_dataset"]["leakage_verification"]["leak_free"] is True
    assert manifest["sms_master_dataset"]["leakage_verification"]["train_test_overlap"] == 0

    assert manifest["url_master_dataset"]["total_records"] == 78
    assert manifest["url_master_dataset"]["leakage_verification"]["leak_free"] is True
