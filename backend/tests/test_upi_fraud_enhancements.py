"""Comprehensive unit and integration tests for UPI Fraud Detection Enhancements:
1. Complete NPCI URI parameter parser (pa, pn, mc, tr, tn, am, cu, mode, url, orgid, sign, mid).
2. EMVCo BharatQR specification TLV decoder and intent extraction.
3. Standalone VPA regex extraction with strict email address filtering.
4. Collect request detection and deceptive refund note heuristics.
5. Micro-payment token drain probe detection (reverse Rs 1 mandate lure).
6. Institutional impersonation detection (official brand vs personal P2P wallet).
7. User feedback submission endpoint (/api/v1/scan/feedback) with quarantine persistence.
8. End-to-end integration in SMS message scanning endpoint.
"""

import uuid
import pytest
from starlette.testclient import TestClient

from app.main import app
from app.services.upi.parser import (
    UpiIntentParser,
    UpiIntentDetails,
    BharatQrParser,
    POPULAR_PSP_HANDLES,
)
from app.services.upi.risk_analyzer import UpiRiskAnalyzer, UpiRiskAssessment
from app.services.upi.qr_decoder import QrDecoderService, QrPayloadType
from app.models.scan import UserFeedback


@pytest.fixture
def client():
    return TestClient(app)


# =========================================================================
# 1. Complete NPCI UPI URI Parameter Parsing
# =========================================================================

def test_parse_complete_npci_uri_all_parameters():
    """Verify that all standard NPCI parameters are parsed and URL-decoded."""
    raw = (
        "upi://pay?pa=merchant%40okhdfcbank"
        "&pn=Starbucks%20Coffee"
        "&mc=5812"
        "&tr=TXN10982347"
        "&tn=Caramel%20Macchiato"
        "&am=375.50"
        "&cu=INR"
        "&mode=02"
        "&url=https%3A%2F%2Fstarbucks.in%2Finvoice%2F1098"
        "&orgid=180001"
        "&sign=MEYCIQC3Z...=="
        "&mid=MERCH9821"
        "&msid=STORE01"
        "&mtid=TERM05"
    )
    details = UpiIntentParser.parse(raw)

    assert details.is_upi is True
    assert details.is_valid_format is True
    assert details.pa == "merchant@okhdfcbank"
    assert details.pn == "Starbucks Coffee"
    assert details.mc == "5812"
    assert details.tr == "TXN10982347"
    assert details.tn == "Caramel Macchiato"
    assert details.am == 375.50
    assert details.cu == "INR"
    assert details.mode == "02"
    assert details.url == "https://starbucks.in/invoice/1098"
    assert details.orgid == "180001"
    assert details.sign == "MEYCIQC3Z...=="
    assert details.mid == "MERCH9821"
    assert details.msid == "STORE01"
    assert details.mtid == "TERM05"
    assert details.vpa_user == "merchant"
    assert details.vpa_handle == "okhdfcbank"
    assert details.is_bharat_qr is False


def test_vpa_syntax_validation():
    """Verify VPA syntax rules per NPCI guidelines."""
    assert UpiIntentParser.is_valid_vpa_syntax("user@okhdfcbank") is True
    assert UpiIntentParser.is_valid_vpa_syntax("john.doe_99@paytm") is True
    assert UpiIntentParser.is_valid_vpa_syntax("shop-1@ybl") is True

    # Invalid VPAs
    assert UpiIntentParser.is_valid_vpa_syntax("invalid") is False
    assert UpiIntentParser.is_valid_vpa_syntax("two@at@signs") is False
    assert UpiIntentParser.is_valid_vpa_syntax(".startingdot@paytm") is False
    assert UpiIntentParser.is_valid_vpa_syntax("double..dot@paytm") is False
    assert UpiIntentParser.is_valid_vpa_syntax("a@b") is False  # Too short


# =========================================================================
# 2. BharatQR EMVCo Specification Decoding
# =========================================================================

def test_bharat_qr_emvco_tlv_decoding():
    """Verify parsing of standard EMVCo Merchant-Presented BharatQR payload."""
    vpa = "coffee@okhdfcbank"
    sub_26 = f"0011lu.npci.upi01{len(vpa):02d}{vpa}"
    raw_bqr = (
        f"00020101021226{len(sub_26):02d}{sub_26}"
        "5204541153033565406250.005802IN5917Fresh Coffee Cafe6304ABCD"
    )

    assert BharatQrParser.is_emvco_payload(raw_bqr) is True
    bqr_details = BharatQrParser.parse_bharat_qr(raw_bqr)

    assert bqr_details is not None
    assert bqr_details.is_upi is True
    assert bqr_details.is_bharat_qr is True
    assert bqr_details.pa == "coffee@okhdfcbank"
    assert bqr_details.pn == "Fresh Coffee Cafe"
    assert bqr_details.mc == "5411"
    assert bqr_details.am == 250.00
    assert bqr_details.cu == "INR"
    assert bqr_details.mode == "02"

    # Also test routing in QrDecoderService
    assert QrDecoderService.identify_payload_type(raw_bqr) == QrPayloadType.UPI_INTENT


# =========================================================================
# 3. Standalone VPA Extraction & Email Filtering
# =========================================================================

def test_extract_vpas_from_plain_text():
    """
    Verify standalone VPA regex extracts legitimate payment handles
    while defensively ignoring standard email addresses.
    """
    text = (
        "Hey, send Rs 500 to my UPI id rahul.sharma@okhdfcbank or merchant99@paytm. "
        "Do NOT email my personal address rahul.sharma@gmail.com or contact support@yahoo.com."
    )
    extracted = UpiIntentParser.extract_vpa_addresses(text)

    # Should contain the two UPI VPAs
    assert "rahul.sharma@okhdfcbank" in extracted
    assert "merchant99@paytm" in extracted

    # Should NOT contain standard email addresses
    assert "rahul.sharma@gmail.com" not in extracted
    assert "support@yahoo.com" not in extracted


# =========================================================================
# 4. Collect Request and Deceptive Lure Detection
# =========================================================================

def test_deceptive_collect_request_disguised_as_refund():
    """
    Verify high-severity flagging when a collect request is disguised
    with credit/refund phrases.
    """
    raw = (
        "upi://pay?pa=fraudster@ybl"
        "&pn=Paytm%20Cashback%20Center"
        "&am=3499.00"
        "&mode=05"  # Mode 05 = Collect Request
        "&tn=APPROVED_REFUND_CLAIM_IMMEDIATELY"
    )
    details = UpiIntentParser.parse(raw)
    assessment = UpiRiskAnalyzer.evaluate(details)

    assert assessment.classification == "MALICIOUS"
    assert assessment.risk_score >= 95.0
    assert assessment.is_collect_request is True
    assert assessment.credit_lure_detected is True
    assert assessment.fraud_scenario == "fake_upi_collect_request"
    assert any("Deceptive Collect Request" in ind for ind in assessment.indicators)


def test_micro_payment_reverse_token_drain_probe():
    """
    Verify detection of Re 1 reverse mandate authorization probes.
    """
    raw = (
        "upi://pay?pa=mandate_collector@paytm"
        "&pn=Account%20Verification%20Center"
        "&am=1.00"
        "&tn=VERIFY_ACCOUNT_TO_RECEIVE_CREDIT"
    )
    details = UpiIntentParser.parse(raw)
    assessment = UpiRiskAnalyzer.evaluate(details)

    assert assessment.classification == "MALICIOUS"
    assert assessment.risk_score >= 85.0
    assert any("Micro-payment" in ind for ind in assessment.indicators)


def test_institutional_impersonation_personal_wallet():
    """
    Verify detection when payee claims to be official bank/utility
    but the destination is a personal mobile number wallet.
    """
    raw = "upi://pay?pa=919876543210@paytm&pn=BESCOM%20Electricity%20Bill%20Office&am=1450.00"
    details = UpiIntentParser.parse(raw)
    assessment = UpiRiskAnalyzer.evaluate(details)

    assert assessment.classification == "MALICIOUS"
    assert assessment.impersonation_detected is True
    assert any("Impersonation Detected" in ind for ind in assessment.indicators)


# =========================================================================
# 5. User Feedback Quarantine Submission Endpoint
# =========================================================================

def test_submit_scan_feedback_quarantined(client):
    """
    Verify POST /api/v1/scan/feedback accepts user feedback,
    returns HTTP 201 Created, and stores the record in quarantine.
    """
    payload = {
        "scan_id": str(uuid.uuid4()),
        "content_type": "sms",
        "reported_text": "Electricity bill unpaid. Power cut tonight. Pay immediately to bescom@paytm",
        "reported_verdict": "scam",
        "system_verdict": "SUSPICIOUS",
        "comments": "The sender claims to be electricity board but uses a personal paytm VPA.",
    }

    response = client.post("/api/v1/scan/feedback", json=payload)
    assert response.status_code == 201

    data = response.json()
    assert "feedback_id" in data
    assert data["status"] == "quarantined"
    assert data["content_type"] == "sms"
    assert data["reported_verdict"] == "scam"


def test_submit_scan_feedback_validation_error(client):
    """Verify endpoint rejects invalid content_type or reported_verdict."""
    # Invalid content_type
    bad_payload = {
        "content_type": "unknown_type",
        "reported_verdict": "scam",
    }
    response = client.post("/api/v1/scan/feedback", json=bad_payload)
    assert response.status_code == 422


# =========================================================================
# 6. End-to-End Integration in Message Scanning Endpoint
# =========================================================================

def test_scan_message_detects_embedded_upi_scam(client):
    """
    Verify POST /api/v1/scan/message identifies an embedded VPA paired with
    a credit lure, elevating the message risk to MALICIOUS.
    """
    scam_msg = (
        "Congratulations! You won Rs 25,000 cash prize in our Diwali lucky draw. "
        "Approve the payment request to prize.winner@okhdfcbank to claim your refund."
    )
    response = client.post(
        "/api/v1/scan/message",
        json={"message_text": scam_msg, "source_type": "manual_input"},
    )
    assert response.status_code == 200

    data = response.json()
    assert data["classification"] == "MALICIOUS"
    assert data["risk_score"] >= 85.0
    assert any("prize.winner@okhdfcbank" in r or "Payment Address" in r for r in data["reasons"])
