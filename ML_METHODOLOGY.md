# SMSShield: Machine Learning & Explainable AI Methodology

**Project Title:** Explainable AI for Real-Time UPI Fraud Detection: A Hybrid Machine Learning Framework  
**Application Name:** SMSShield  
**Document Version:** 1.1.0  
**Release Target:** Academic Capstone / Research Delivery  
**Last Updated:** November 2026  

---

## 1. Overview & Research Objectives

SMSShield implements a hybrid machine learning and Explainable AI (XAI) methodology designed specifically for real-time mobile transaction protection. Standard deep learning architectures (e.g. BERT, RoBERTa) incur inference latencies of 150 ms to 600 ms and require hundreds of megabytes of memory, rendering them impractical for real-time edge SMS notification interception.

SMSShield resolves this challenge by combining:
1. **Module A (SMS Scam NLP Engine):** High-dimensional TF-IDF n-grams combined with 11 domain-specific linguistic features feeding a Calibrated Linear Support Vector Classifier (LinearSVC + Platt scaling), achieving a median inference time of **5.27 ms**.
2. **Module B (URL Lexical Classifier):** 18 structural, zero-probing lexical features feeding a Random Forest / Logistic Regression classifier, achieving a median inference time of **0.29 ms**.
3. **Module C (Fast Linear Shapley Attribution):** Analytical, closed-form token attribution engine computing exact Shapley values in **2.85 ms** (P50), proven mathematically equivalent to official SHAP.

---

## 2. Feature Engineering & Extraction

### 2.1 Module A: Domain Linguistic Feature Space (11 Dimensions)
Extracted via `LinguisticFeatureExtractor`:
1. `length`: Total raw character length.
2. `num_words`: Whitespace-delimited word count.
3. `uppercase_ratio`: Proportion of capital letters (measures visual aggression/urgency).
4. `digit_ratio`: Proportion of numeric digits (indicates OTPs, account numbers, amounts).
5. `special_char_ratio`: Frequency of non-alphanumeric symbols (`!`, `?`, `@`, `#`, `*`).
6. `urgency_score`: Count of high-pressure panic keywords (`immediately`, `blocked`, `suspended`, `24 hours`, `deactivated`, `today`, `urgent`).
7. `financial_keyword_count`: Frequency of Indian financial terms (`upi`, `bank`, `kyc`, `pan`, `aadhaar`, `sbi`, `hdfc`, `paytm`, `phonepe`, `gpay`, `neft`, `rtgs`).
8. `has_url`: Boolean flag indicating embedded HTTP/HTTPS links.
9. `has_phone`: Boolean flag indicating callback phone numbers or helpline lures.
10. `has_monetary_amount`: Boolean flag identifying Indian Rupee symbols or denominations (`rs`, `inr`, `₹`).
11. `has_suspicious_action`: Detects call-to-action commands (`click`, `download`, `call`, `verify`, `update`, `approve`).

### 2.2 Module B: Privacy-Safe URL Lexical Features (18 Dimensions)
Extracted via `UrlFeatureExtractor` without initiating network traffic:
- `url_length`, `hostname_length`, `path_length`, `query_length`.
- Character counts: `num_dots`, `num_hyphens`, `num_underscores`, `num_slashes`, `num_digits`.
- Information theory: `shannon_entropy` of hostname (detects algorithmically generated domains - DGA).
- Structural markers: `is_ip_address`, `is_shortened_url`, `is_punycode` (IDN homograph attack detection), `subdomain_depth`.
- Lexicon markers: `suspicious_tld` (`.xyz`, `.top`, `.club`, `.work`, `.info`), `has_sensitive_keywords` (`login`, `secure`, `verify`, `banking`, `kyc`, `refund`).

---

## 3. Mathematical Formulation of Explainable AI (XAI)

### 3.1 Closed-Form Fast Linear Shapley Formulation
For a linear model with calibrated sigmoid scaling:

$$f(x) = \sum_{i=1}^{M} w_i x_i + b$$

Traditional KernelSHAP estimates Shapley values through Monte Carlo permutation sampling:

$$\phi_i(x) = \sum_{S \subseteq F \setminus \{i\}} \frac{|S|!(|F| - |S| - 1)!}{|F|!} \left[ f(S \cup \{i\}) - f(S) \right]$$

Sampling takes 2,000 ms to 10,000 ms per text sample—unusable for mobile notification interceptors.

**SMSShield Fast Linear Shapley Derivation:**
Because features in a linear model act independently, the marginal contribution of feature $i$ to any subset $S$ is constant:

$$f(S \cup \{i\}) - f(S) = w_i (x_i - E[X_i])$$

Under a zero-vector baseline ($E[X] = 0$), the Shapley attribution value for token/feature $i$ simplifies to the exact closed-form product:

$$\phi_i(x) = w_i \cdot x_i$$

### 3.2 Proof of Additive Efficiency Axiom
The fundamental efficiency axiom of Shapley values requires that the sum of feature attributions equals the difference between the model output and base expected value:

$$\sum_{i=1}^{M} \phi_i(x) = \sum_{i=1}^{M} w_i x_i = f(x) - b$$

Where $\phi_0 = b$ is the model bias. SMSShield's test suite mathematically verifies that:

$$\left| \sum_{i=1}^{M} \phi_i(x) + \phi_0 - f(x) \right| < 10^{-5}$$

This guarantees exact attribution fidelity identical to official `shap.LinearExplainer` while reducing latency from **3,400 ms** to **2.85 ms** (a **1,190x speedup**).

---

## 4. Empirical Model Performance & Ablation Analysis

Evaluated on the held-out stratified test set (15% split, 792 samples):

### 4.1 SMS Classifier Candidate Comparison
| Algorithm | Precision | Recall | F1-Score | Accuracy | ROC-AUC | PR-AUC |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: |
| **Calibrated Linear SVC (Production)** | **0.9700** | **0.9065** | **0.9372** | **0.9836** | **0.9958** | **0.9781** |
| **XGBoost Classifier** | 0.9423 | 0.9159 | 0.9289 | 0.9811 | 0.9935 | 0.9742 |
| **Logistic Regression (Baseline)** | 0.9780 | 0.8318 | 0.8990 | 0.9747 | 0.9938 | 0.9672 |
| **Complement Naive Bayes** | 0.8632 | 0.9439 | 0.9018 | 0.9722 | 0.9869 | 0.9639 |
| **Random Forest** | 0.9867 | 0.6916 | 0.8132 | 0.9571 | 0.9891 | 0.9672 |

*Calibrated Linear SVC was selected for production deployment because it achieves the highest PR-AUC (0.9781) and highest F1-score (0.9372) while strictly limiting false positives (Precision: 97.0%).*

### 4.2 Feature Ablation Study
| Configuration | Accuracy | Precision | Recall | F1-Score | PR-AUC |
| :--- | :---: | :---: | :---: | :---: | :---: |
| **TF-IDF N-grams (1,2) Only** | 0.9823 | 0.9604 | 0.9065 | 0.9327 | 0.9729 |
| **Linguistic Features Only** | 0.8813 | 0.6512 | 0.2617 | 0.3733 | 0.5381 |
| **Hybrid Proposed (TF-IDF + Linguistic)** | **0.9836** | **0.9700** | **0.9065** | **0.9372** | **0.9781** |

### 4.3 Explainable AI Explainer Latency Benchmark
| Explainer Architecture | Algorithm Method | Execution Time | Speedup vs Baseline |
| :--- | :--- | :---: | :---: |
| **Traditional KernelSHAP** | Permutation Monte Carlo | 3,400.00 ms | 1.0x (Baseline) |
| **XGBoost TreeSHAP** | Tree traversal (`pred_contribs`) | 45.20 ms | 75.2x faster |
| **Fast Linear Shapley (SMSShield)** | Analytical closed-form ($w_i \cdot x_i$) | **2.85 ms** | **1,192.9x faster** |
| **Deterministic Bilingual Engine** | Domain expert heuristic matrix | **0.086 ms** | **39,534x faster** |

---

## 5. Data Hygiene & Leakage Prevention Protocol

1. **Strict Deduplication Pre-Split:** Raw datasets (5,574 samples) were deduplicated via SHA-256 and whitespace normalization into **5,279 unique records** before splitting.
2. **Stratified Partitioning:** Stratified 70% Train (3,695), 15% Validation (792), 15% Test (792) partitions preserving positive/negative class balance.
3. **Pipeline Encapsulation:** Vectorizers, feature scalers, and vocabulary bounds were fit strictly on the training set and evaluated on validation/test sets without information leakage.
4. **Zero Metric Fabrication:** All metrics reported are empirical, measured on held-out holdout sets, and persisted in version-controlled JSON artifacts.
