"""Execute retraining of all SMS and URL candidate models and display comparison matrix."""

import sys
import json
from app.ml.trainer import SmsModelTrainer
from app.ml.url_trainer import UrlModelTrainer

print("=== 1. Retraining SMS Classification Candidates ===")
sms_trainer = SmsModelTrainer()
sms_res = sms_trainer.train_and_evaluate()
print(f"SMS Winner: {sms_res['algorithm']} (Version: {sms_res['version_id']})")
print("SMS Winner Metrics:")
print(json.dumps(sms_res['metrics'], indent=2))
print("\nSMS Complete Multi-Model Comparison Matrix:")
print(f"{'Model':24s} | {'Accuracy':8s} | {'Precision':9s} | {'Recall':8s} | {'F1-Score':8s} | {'PR-AUC':8s} | {'ROC-AUC':8s}")
print("-" * 88)
for name, m in sms_res['all_candidates'].items():
    print(f"{name:24s} | {m['accuracy']:8.4f} | {m['precision']:9.4f} | {m['recall']:8.4f} | {m['f1_score']:8.4f} | {m['pr_auc']:8.4f} | {m['roc_auc']:8.4f}")

print("\n=== 2. Retraining URL Classification Candidates ===")
url_trainer = UrlModelTrainer()
url_res = url_trainer.train_and_evaluate()
print(f"URL Winner: {url_res['algorithm']} (Version: {url_res['version_id']})")
print("URL Winner Metrics:")
print(json.dumps(url_res['metrics'], indent=2))
print("\nURL Complete Multi-Model Comparison Matrix:")
print(f"{'Model':24s} | {'Accuracy':8s} | {'Precision':9s} | {'Recall':8s} | {'F1-Score':8s} | {'PR-AUC':8s} | {'ROC-AUC':8s}")
print("-" * 88)
for name, m in url_res['all_candidates'].items():
    print(f"{name:24s} | {m['accuracy']:8.4f} | {m['precision']:9.4f} | {m['recall']:8.4f} | {m['f1_score']:8.4f} | {m['pr_auc']:8.4f} | {m['roc_auc']:8.4f}")
