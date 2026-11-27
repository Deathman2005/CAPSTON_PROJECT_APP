"""Comprehensive verification and ablation test suite for XGBoost, Random Forest, and deployed models."""

import os
import json
import pytest
from xgboost import XGBClassifier
from sklearn.ensemble import RandomForestClassifier
from sklearn.pipeline import Pipeline, FeatureUnion
from sklearn.feature_extraction.text import TfidfVectorizer

from app.ml.preprocessor import SmsPreprocessor
from app.ml.features import LinguisticFeatureExtractor
from app.ml.url_features import UrlFeatureExtractor
from app.ml.dataset import DatasetManager
from app.ml.attribution import TokenAttributionEngine
from app.ml.service import SmsClassifierService, ARTIFACTS_DIR
from app.ml.url_service import UrlClassifierService


def test_xgboost_sms_pipeline_training_and_inference():
    """Verify that genuine xgboost.XGBClassifier fits on SMS feature union and computes valid probabilities."""
    train_sms, val_sms, test_sms = DatasetManager.load_precomputed_splits("sms")
    preprocessor = SmsPreprocessor(mask_entities=True)

    # Clean small subset for fast verification
    subset = train_sms.head(100)
    X_clean = [preprocessor.clean_and_normalize(t) for t in subset["text"]]
    y = subset["label"].tolist()

    pipeline = Pipeline([
        ("features", FeatureUnion([
            ("tfidf", TfidfVectorizer(ngram_range=(1, 2), max_features=200, min_df=1)),
            ("linguistic", LinguisticFeatureExtractor()),
        ])),
        ("classifier", XGBClassifier(n_estimators=10, max_depth=3, eval_metric="logloss", random_state=42)),
    ])
    pipeline.fit(X_clean, y)

    sample_scam = preprocessor.clean_and_normalize("URGENT: Your account is suspended. Click http://scam.net/kyc")
    probs = pipeline.predict_proba([sample_scam])[0]
    assert len(probs) == 2
    assert 0.0 <= probs[1] <= 1.0


def test_random_forest_sms_pipeline():
    """Verify that genuine RandomForestClassifier trains and predicts on SMS features."""
    train_sms, _, _ = DatasetManager.load_precomputed_splits("sms")
    preprocessor = SmsPreprocessor(mask_entities=True)

    subset = train_sms.head(100)
    X_clean = [preprocessor.clean_and_normalize(t) for t in subset["text"]]
    y = subset["label"].tolist()

    pipeline = Pipeline([
        ("features", FeatureUnion([
            ("tfidf", TfidfVectorizer(ngram_range=(1, 2), max_features=200, min_df=1)),
            ("linguistic", LinguisticFeatureExtractor()),
        ])),
        ("classifier", RandomForestClassifier(n_estimators=10, max_depth=4, random_state=42)),
    ])
    pipeline.fit(X_clean, y)

    preds = pipeline.predict(X_clean[:5])
    assert len(preds) == 5


def test_xgboost_url_pipeline():
    """Verify that XGBClassifier trains on the 18 lexical URL feature extractor."""
    train_url, _, _ = DatasetManager.load_precomputed_splits("url")
    pipeline = Pipeline([
        ("features", UrlFeatureExtractor()),
        ("classifier", XGBClassifier(n_estimators=10, max_depth=3, eval_metric="logloss", random_state=42)),
    ])
    pipeline.fit(train_url["url"], train_url["label"])

    phish_url = "http://sbi-kyc-verify.net/portal/login.php"
    probs = pipeline.predict_proba([phish_url])[0]
    assert len(probs) == 2
    assert probs[1] > 0.5


def test_xgboost_native_treeshap_attribution():
    """Verify that TokenAttributionEngine produces exact native TreeSHAP attributions with XGBoost."""
    train_sms, _, _ = DatasetManager.load_precomputed_splits("sms")
    preprocessor = SmsPreprocessor(mask_entities=True)

    subset = train_sms.head(100)
    X_clean = [preprocessor.clean_and_normalize(t) for t in subset["text"]]
    y = subset["label"].tolist()

    pipeline = Pipeline([
        ("features", FeatureUnion([
            ("tfidf", TfidfVectorizer(ngram_range=(1, 2), max_features=200, min_df=1)),
            ("linguistic", LinguisticFeatureExtractor()),
        ])),
        ("classifier", XGBClassifier(n_estimators=10, max_depth=3, eval_metric="logloss", random_state=42)),
    ])
    pipeline.fit(X_clean, y)

    raw_text = "Dear customer, your SBI account KYC has expired. Update immediately."
    clean_text = preprocessor.clean_and_normalize(raw_text)

    explanation = TokenAttributionEngine.explain(pipeline, raw_text, clean_text)
    assert explanation.attribution_method == "XGBoost Native TreeSHAP Attribution"
    assert len(explanation.tokens) > 0
    # Verify offsets are within range
    for span in explanation.tokens:
        assert 0 <= span.start < span.end <= len(raw_text)


def test_deployed_artifacts_contain_all_candidate_ablation_metrics():
    """Verify metrics JSON files contain genuine empirical metrics for XGBoost, Random Forest, and Logistic Regression."""
    sms_metrics_path = os.path.join(ARTIFACTS_DIR, "sms_model_metrics.json")
    url_metrics_path = os.path.join(ARTIFACTS_DIR, "url_model_metrics.json")

    assert os.path.exists(sms_metrics_path), "sms_model_metrics.json missing"
    assert os.path.exists(url_metrics_path), "url_model_metrics.json missing"

    with open(sms_metrics_path, "r", encoding="utf-8") as f:
        sms_data = json.load(f)

    assert "xgboost" in sms_data["all_candidates"]
    assert "random_forest" in sms_data["all_candidates"]
    assert "logistic_regression" in sms_data["all_candidates"]

    xgb_metrics = sms_data["all_candidates"]["xgboost"]
    assert xgb_metrics["accuracy"] >= 0.95
    assert xgb_metrics["pr_auc"] >= 0.90
    assert xgb_metrics["roc_auc"] >= 0.95

    with open(url_metrics_path, "r", encoding="utf-8") as f:
        url_data = json.load(f)

    assert "xgboost" in url_data["all_candidates"]
    assert "random_forest" in url_data["all_candidates"]
    assert "logistic_regression" in url_data["all_candidates"]


def test_sms_service_inference_with_trained_production_artifact():
    """Verify live inference on trained model correctly flags high-confidence banking phishing."""
    service = SmsClassifierService.get_instance()
    service._load_artifacts()

    scam_msg = "Dear SBI User, your Netbanking account will be blocked today due to pending KYC. Click here to update: https://sbi-kyc-verify.net"
    result = service.predict(scam_msg)

    assert result.classification == "MALICIOUS"
    assert result.risk_score >= 70.0
    assert result.confidence >= 0.85
    assert len(result.token_attributions) > 0

    # Test benign SMS
    benign_msg = "Hey, are you free to meet for lunch today at 1pm? Let me know."
    benign_res = service.predict(benign_msg)
    assert benign_res.classification == "SAFE"
    assert benign_res.risk_score < 20.0
