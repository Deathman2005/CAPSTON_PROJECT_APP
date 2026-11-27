"""Explainable AI (XAI) SHAP Research and Empirical Visualization Generator.

Generates official SHAP summary plots, beeswarm plots, and local waterfall attributions
for both SMS text classification and URL phishing threat models using the test evaluation split.
Exports publication-quality figures for academic capstone presentation and reports.
"""

import os
import json
import logging
from pathlib import Path
from typing import Dict, Any, List, Optional, Tuple

import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt
import numpy as np
import pandas as pd
import joblib
import shap

from app.ml.features import LinguisticFeatureExtractor
from app.ml.url_features import UrlFeatureExtractor

logger = logging.getLogger("smsshield.ml.shap_research")

# Project directories
BASE_DIR = Path(__file__).resolve().parent.parent.parent.parent
BACKEND_DIR = BASE_DIR / "backend"
REPORTS_DIR = BASE_DIR / "reports"
FIGURES_DIR = REPORTS_DIR / "figures"
SMS_ARTIFACT_PATH = BACKEND_DIR / "app" / "ml" / "artifacts" / "sms_classifier.joblib"
URL_ARTIFACT_PATH = BACKEND_DIR / "app" / "ml" / "artifacts" / "url_classifier.joblib"

SMS_TEST_SPLIT_PATHS = [
    BASE_DIR / "datasets" / "splits" / "sms_test_15.csv",
    BACKEND_DIR / "app" / "ml" / "data" / "splits" / "sms_test_15.csv",
]

URL_TEST_SPLIT_PATHS = [
    BASE_DIR / "datasets" / "splits" / "url_test_15.csv",
    BACKEND_DIR / "app" / "ml" / "data" / "splits" / "url_test_15.csv",
]


def ensure_directories():
    """Ensures output directories exist."""
    FIGURES_DIR.mkdir(parents=True, exist_ok=True)
    REPORTS_DIR.mkdir(parents=True, exist_ok=True)


def get_first_existing_path(paths: List[Path]) -> Path:
    """Finds the first existing path from a candidate list."""
    for p in paths:
        if p.exists():
            return p
    raise FileNotFoundError(f"None of the candidate paths exist: {paths}")


def generate_sms_shap_analysis(
    output_dir: Path = FIGURES_DIR,
    max_samples: int = 150,
) -> Dict[str, Any]:
    """
    Computes official SHAP values on the SMS test split and generates:
    1. shap_summary_plot_sms.png (Bar plot of top global features)
    2. shap_beeswarm_sms.png (Beeswarm plot of feature impact)
    3. shap_waterfall_scam.png (Local waterfall explanation for a phishing SMS)
    4. shap_waterfall_legit.png (Local waterfall explanation for a legitimate SMS)
    """
    logger.info("Starting SMS SHAP empirical analysis...")
    sms_test_path = get_first_existing_path(SMS_TEST_SPLIT_PATHS)
    pipeline = joblib.load(SMS_ARTIFACT_PATH)

    df_test = pd.read_csv(sms_test_path)
    if len(df_test) > max_samples:
        df_sample = df_test.sample(n=max_samples, random_state=42).reset_index(drop=True)
    else:
        df_sample = df_test.copy()

    features_step = pipeline.named_steps["features"]
    classifier = pipeline.named_steps["classifier"]

    # Extract feature names
    feature_names = [
        f.replace("tfidf__", "").replace("linguistic__", "")
        for f in features_step.get_feature_names_out()
    ]

    # Transform text to sparse/dense matrix
    X_test_vec = features_step.transform(df_sample["text"]).toarray()

    # Extract linear estimator for SHAP
    if hasattr(classifier, "calibrated_classifiers_"):
        base_est = classifier.calibrated_classifiers_[0].estimator
    else:
        base_est = classifier

    # Compute official SHAP values using LinearExplainer
    explainer = shap.LinearExplainer(base_est, X_test_vec, feature_perturbation="interventional")
    explanation = explainer(X_test_vec)
    explanation.feature_names = feature_names

    # 1. SHAP Global Feature Importance Bar Plot
    plt.figure(figsize=(10, 6))
    shap.summary_plot(
        explanation.values,
        X_test_vec,
        feature_names=feature_names,
        plot_type="bar",
        max_display=15,
        show=False,
    )
    plt.title("SHAP Global Feature Importance (SMS Fraud Detection)", fontsize=13, fontweight="bold", pad=12)
    plt.xlabel("Mean |SHAP Value| (Average Impact on Fraud Risk)", fontsize=11)
    plt.tight_layout()
    bar_path = output_dir / "shap_summary_plot_sms.png"
    plt.savefig(bar_path, dpi=300)
    plt.close()
    logger.info(f"Saved: {bar_path}")

    # 2. SHAP Beeswarm Plot
    plt.figure(figsize=(10, 7))
    shap.summary_plot(
        explanation.values,
        X_test_vec,
        feature_names=feature_names,
        max_display=15,
        show=False,
    )
    plt.title("SHAP Feature Attribution Distribution (SMS Fraud Detection)", fontsize=13, fontweight="bold", pad=12)
    plt.xlabel("SHAP Value (Impact on Log-Odds of Scam)", fontsize=11)
    plt.tight_layout()
    beeswarm_path = output_dir / "shap_beeswarm_sms.png"
    plt.savefig(beeswarm_path, dpi=300)
    plt.close()
    logger.info(f"Saved: {beeswarm_path}")

    # 3. Local Waterfall Plot: Real Scam Message
    scam_text = "URGENT: Your SBI bank account has been blocked today. Update KYC immediately at http://bit.ly/sbi to restore access."
    X_scam = features_step.transform([scam_text]).toarray()
    scam_exp = explainer(X_scam)
    scam_exp.feature_names = feature_names

    plt.figure(figsize=(10, 6))
    shap.plots.waterfall(scam_exp[0], max_display=10, show=False)
    plt.title("SHAP Waterfall: Deceptive Bank KYC Phishing Scam", fontsize=12, fontweight="bold", pad=10)
    plt.tight_layout()
    scam_waterfall_path = output_dir / "shap_waterfall_scam.png"
    plt.savefig(scam_waterfall_path, dpi=300)
    plt.close()
    logger.info(f"Saved: {scam_waterfall_path}")

    # 4. Local Waterfall Plot: Legitimate Transactional Message
    legit_text = "Your OTP for netbanking login is 492012. Valid for 10 minutes. SBI never asks for your password or OTP."
    X_legit = features_step.transform([legit_text]).toarray()
    legit_exp = explainer(X_legit)
    legit_exp.feature_names = feature_names

    plt.figure(figsize=(10, 6))
    shap.plots.waterfall(legit_exp[0], max_display=10, show=False)
    plt.title("SHAP Waterfall: Legitimate Bank OTP Transaction", fontsize=12, fontweight="bold", pad=10)
    plt.tight_layout()
    legit_waterfall_path = output_dir / "shap_waterfall_legit.png"
    plt.savefig(legit_waterfall_path, dpi=300)
    plt.close()
    logger.info(f"Saved: {legit_waterfall_path}")

    # Compute mean absolute SHAP values per feature
    mean_abs_shap = np.mean(np.abs(explanation.values), axis=0)
    top_indices = np.argsort(mean_abs_shap)[::-1][:30]

    top_features = []
    for idx in top_indices:
        feat = feature_names[idx]
        score = float(mean_abs_shap[idx])
        # Determine average directionality (positive = scam driver, negative = safe anchor)
        avg_sign = float(np.mean(explanation.values[:, idx]))
        impact_type = "risk_driver" if avg_sign > 0 else "safety_anchor"
        top_features.append({
            "feature": feat,
            "mean_abs_shap": round(score, 5),
            "net_direction": round(avg_sign, 5),
            "impact_type": impact_type,
        })

    return {
        "status": "success",
        "sample_size": len(df_sample),
        "total_features": len(feature_names),
        "figures": [
            str(bar_path),
            str(beeswarm_path),
            str(scam_waterfall_path),
            str(legit_waterfall_path),
        ],
        "top_features": top_features,
    }


def generate_url_shap_analysis(
    output_dir: Path = FIGURES_DIR,
) -> Dict[str, Any]:
    """
    Computes official SHAP values on the URL test split and generates:
    1. shap_summary_plot_url.png (Feature importance for 18 lexical URL signals)
    """
    logger.info("Starting URL SHAP empirical analysis...")
    url_test_path = get_first_existing_path(URL_TEST_SPLIT_PATHS)
    pipeline = joblib.load(URL_ARTIFACT_PATH)

    df_test = pd.read_csv(url_test_path)
    url_col = "url" if "url" in df_test.columns else df_test.columns[0]
    features_step = pipeline.named_steps["features"]
    scaler_step = pipeline.named_steps["scaler"]
    classifier = pipeline.named_steps["classifier"]

    # Extract lexical features
    if hasattr(features_step, "get_feature_names_out"):
        feature_names = list(features_step.get_feature_names_out())
    elif hasattr(features_step, "FEATURE_KEYS"):
        feature_names = list(features_step.FEATURE_KEYS)
    else:
        feature_names = [
            "url_length", "hostname_length", "path_length", "num_dots", "num_hyphens",
            "num_underscores", "num_slashes", "num_digits", "digit_ratio", "num_subdomains",
            "num_query_params", "has_at_symbol", "is_ip", "is_https", "is_shortened",
            "is_punycode", "suspicious_tld", "sensitive_keyword_count", "entropy"
        ]

    raw_features = features_step.transform(df_test[url_col])
    X_scaled = scaler_step.transform(raw_features)

    # Compute SHAP with LinearExplainer on LogisticRegression
    explainer = shap.LinearExplainer(classifier, X_scaled, feature_perturbation="interventional")
    explanation = explainer(X_scaled)
    explanation.feature_names = feature_names

    plt.figure(figsize=(10, 6))
    shap.summary_plot(
        explanation.values,
        X_scaled,
        feature_names=feature_names,
        plot_type="bar",
        max_display=15,
        show=False,
    )
    plt.title("SHAP Feature Importance (URL Phishing Detection)", fontsize=13, fontweight="bold", pad=12)
    plt.xlabel("Mean |SHAP Value| (Impact on Phishing Probability)", fontsize=11)
    plt.tight_layout()
    url_bar_path = output_dir / "shap_summary_plot_url.png"
    plt.savefig(url_bar_path, dpi=300)
    plt.close()
    logger.info(f"Saved: {url_bar_path}")

    # Compute mean absolute SHAP values per URL feature
    mean_abs_shap = np.mean(np.abs(explanation.values), axis=0)
    top_indices = np.argsort(mean_abs_shap)[::-1]

    top_url_features = []
    for idx in top_indices:
        feat = feature_names[idx]
        score = float(mean_abs_shap[idx])
        avg_sign = float(np.mean(explanation.values[:, idx]))
        top_url_features.append({
            "feature": feat,
            "mean_abs_shap": round(score, 5),
            "net_direction": round(avg_sign, 5),
            "impact_type": "phishing_driver" if avg_sign > 0 else "benign_indicator",
        })

    return {
        "status": "success",
        "sample_size": len(df_test),
        "total_features": len(feature_names),
        "figures": [str(url_bar_path)],
        "top_features": top_url_features,
    }


def run_shap_research(output_dir: Optional[Path] = None) -> Dict[str, Any]:
    """Executes the complete SHAP research benchmarking pipeline and saves summary reports."""
    target_dir = output_dir or FIGURES_DIR
    target_dir.mkdir(parents=True, exist_ok=True)
    REPORTS_DIR.mkdir(parents=True, exist_ok=True)

    sms_results = generate_sms_shap_analysis(target_dir)
    url_results = generate_url_shap_analysis(target_dir)

    summary_report = {
        "generated_at": pd.Timestamp.now(tz="UTC").isoformat(),
        "shap_version": shap.__version__,
        "sms_analysis": sms_results,
        "url_analysis": url_results,
        "mathematical_framework": {
            "linear_shapley": "phi_i(x) = w_i * (x_i - E[X_i]) = w_i * x_i (for zero baseline)",
            "efficiency_axiom": "sum(phi_i) + phi_0 == f(x)",
            "treeshap_equivalent": "Native C++ XGBoost booster.predict(dmatrix, pred_contribs=True)",
        },
    }

    summary_json_path = REPORTS_DIR / "shap_feature_importance.json"
    with open(summary_json_path, "w", encoding="utf-8") as f:
        json.dump(summary_report, f, indent=2)
    logger.info(f"Exported SHAP feature summary: {summary_json_path}")

    return summary_report


if __name__ == "__main__":
    logging.basicConfig(level=logging.INFO, format="%(asctime)s [%(levelname)s] %(message)s")
    report = run_shap_research()
    print("\nSHAP Research Generation Completed Successfully!")
    print(f"Total SMS top features: {len(report['sms_analysis']['top_features'])}")
    print(f"Total URL top features: {len(report['url_analysis']['top_features'])}")
    print(f"Summary JSON saved to: {REPORTS_DIR / 'shap_feature_importance.json'}")
