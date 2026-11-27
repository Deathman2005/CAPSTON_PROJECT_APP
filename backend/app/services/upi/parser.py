"""UPI Deep-Link Intent and BharatQR Parser conforming to NPCI Specifications."""

import re
import urllib.parse
from typing import Optional, Dict, Any, List, Tuple
from pydantic import BaseModel, Field


# Well-known Indian PSP handles across NPCI member banks and TPAP applications
POPULAR_PSP_HANDLES = {
    "okhdfcbank", "okaxis", "okicici", "oksbi", "paytm", "ybl", "ibl", "axl",
    "barodampay", "upi", "apl", "fbl", "idfcbank", "kotak", "postbank", "indus",
    "federal", "cnrb", "unionbank", "pnb", "boi", "airtel", "amazonpay", "aubank",
    "scb", "hsbc", "dbs", "rbl", "yesbank", "icici", "hdfcbank", "axisbank", "sbi",
    "jupiteraxis", "slice", "fam", "cred", "niyo", "naviaxis", "freecharge", "mobikwik"
}

# Standard email domains to filter out when extracting standalone VPAs
COMMON_EMAIL_DOMAINS = {
    "gmail.com", "yahoo.com", "hotmail.com", "outlook.com", "icloud.com",
    "protonmail.com", "mail.com", "zoho.com", "aol.com", "live.com", "yandex.com"
}

# Recognized institutional / brand impersonation patterns
INSTITUTIONAL_KEYWORDS = [
    "sbi", "hdfc", "icici", "axis", "kotak", "pnb", "bob", "canara", "union bank",
    "bank", "electricity", "bescom", "tneb", "discom", "power", "bijli", "water",
    "post office", "india post", "courier", "customs", "tax", "income tax",
    "police", "cyber cell", "telecom", "airtel", "jio", "vi", "support",
    "customer care", "helpdesk", "refund", "lottery", "kbc", "prime minister", "yojana"
]

# Strict NPCI VPA regex pattern
VPA_REGEX_PATTERN = re.compile(
    r"\b([a-zA-Z0-9.\-_]{2,64})@([a-zA-Z0-9]{2,32})\b"
)


class UpiIntentDetails(BaseModel):
    """Structured decomposition of an NPCI UPI payment intent URI or BharatQR payload."""

    is_upi: bool = Field(True, description="Whether the payload is a valid UPI scheme or BharatQR")
    pa: Optional[str] = Field(None, description="Payee VPA / UPI ID (e.g. merchant@okhdfcbank)")
    pn: Optional[str] = Field(None, description="Payee display name")
    mc: Optional[str] = Field(None, description="Merchant Category Code (MCC)")
    tr: Optional[str] = Field(None, description="Transaction Reference ID")
    tn: Optional[str] = Field(None, description="Transaction Note / Description")
    am: Optional[float] = Field(None, description="Requested payment amount")
    cu: str = Field("INR", description="Currency code (defaults to INR)")
    mode: Optional[str] = Field(None, description="QR mode (e.g. 01 for static, 02 for dynamic, 05 for collect)")
    url: Optional[str] = Field(None, description="Embedded invoice or merchant URL")
    orgid: Optional[str] = Field(None, description="NPCI Bank/Partner Org ID")
    sign: Optional[str] = Field(None, description="Digital signature of the verified intent")
    mid: Optional[str] = Field(None, description="Merchant ID")
    msid: Optional[str] = Field(None, description="Merchant Store ID")
    mtid: Optional[str] = Field(None, description="Merchant Terminal ID")
    vpa_user: Optional[str] = Field(None, description="Username part of VPA (before @)")
    vpa_handle: Optional[str] = Field(None, description="PSP handle of VPA (after @)")
    is_valid_format: bool = Field(True, description="Whether essential UPI fields are syntactically valid")
    is_bharat_qr: bool = Field(False, description="Whether decoded from an EMVCo BharatQR specification")
    raw_uri: str = Field(..., description="Original raw UPI intent or QR string")


class BharatQrParser:
    """Decodes EMVCo Merchant-Presented Mode TLV payload for BharatQR."""

    @classmethod
    def is_emvco_payload(cls, text: str) -> bool:
        """Checks if content starts with EMVCo standard payload format indicator (Tag 00)."""
        if not text or not isinstance(text, str):
            return False
        clean = text.strip()
        return clean.startswith("000201") or (len(clean) >= 16 and clean[:2] == "00" and clean[2:4] == "02")

    @classmethod
    def parse_tlv(cls, text: str) -> Dict[str, str]:
        """Parses top-level EMVCo TLV (Tag-Length-Value) records."""
        clean = text.strip()
        i = 0
        tlv_map: Dict[str, str] = {}
        while i + 4 <= len(clean):
            tag = clean[i:i + 2]
            try:
                length = int(clean[i + 2:i + 4])
            except ValueError:
                break
            val_start = i + 4
            val_end = val_start + length
            if val_end > len(clean):
                break
            val = clean[val_start:val_end]
            tlv_map[tag] = val
            i = val_end
        return tlv_map

    @classmethod
    def parse_bharat_qr(cls, text: str) -> Optional[UpiIntentDetails]:
        """Parses BharatQR EMVCo string and extracts UPI parameters."""
        if not cls.is_emvco_payload(text):
            return None

        tlv = cls.parse_tlv(text)
        if "00" not in tlv:
            return None

        # Extract VPA: Tag 26 is UPI Merchant Account Information in NPCI BharatQR
        pa = None
        tag_26 = tlv.get("26", "")
        if tag_26:
            # Sub-TLV inside Tag 26: Subtag 00=GUID, Subtag 01=VPA
            sub_tlv = cls.parse_tlv(tag_26)
            pa = sub_tlv.get("01") or tag_26
        # Also check tags 27-31 if present
        if not pa:
            for sub_tag in ["27", "28", "29", "30", "31"]:
                if sub_tag in tlv:
                    sub_tlv = cls.parse_tlv(tlv[sub_tag])
                    if "01" in sub_tlv and "@" in sub_tlv["01"]:
                        pa = sub_tlv["01"]
                        break

        # If pa still contains sub-tags, clean it
        if pa and "@" in pa:
            pa_match = re.search(r"[a-zA-Z0-9.\-_]+@[a-zA-Z0-9]+", pa)
            if pa_match:
                pa = pa_match.group(0)

        # Merchant Category Code (Tag 52)
        mc = tlv.get("52")

        # Currency (Tag 53): 356 = INR
        cu_code = tlv.get("53", "356")
        cu = "INR" if cu_code in ("356", "INR") else cu_code

        # Amount (Tag 54)
        am_val: Optional[float] = None
        am_raw = tlv.get("54")
        if am_raw:
            try:
                am_val = round(float(am_raw), 2)
            except ValueError:
                am_val = None

        # Merchant Name (Tag 59)
        pn = tlv.get("59")

        # Additional Data (Tag 62): Bill number / reference
        tr = None
        tn = None
        tag_62 = tlv.get("62", "")
        if tag_62:
            sub_62 = cls.parse_tlv(tag_62)
            tr = sub_62.get("01") or sub_62.get("05")
            tn = sub_62.get("08") or sub_62.get("07")

        # Point of Initiation: Tag 01 ("11" = static, "12" = dynamic)
        poi = tlv.get("01")
        mode = "02" if poi == "12" else "01"

        vpa_user = None
        vpa_handle = None
        is_valid = bool(pa and "@" in pa)
        if is_valid and pa:
            parts = pa.lower().split("@", 1)
            vpa_user = parts[0]
            vpa_handle = parts[1]

        return UpiIntentDetails(
            is_upi=True,
            pa=pa,
            pn=pn,
            mc=mc,
            tr=tr,
            tn=tn,
            am=am_val,
            cu=cu,
            mode=mode,
            vpa_user=vpa_user,
            vpa_handle=vpa_handle,
            is_valid_format=is_valid,
            is_bharat_qr=True,
            raw_uri=text,
        )


class UpiIntentParser:
    """Parses and normalizes NPCI UPI payment URIs and BharatQR codes."""

    @classmethod
    def is_upi_uri(cls, text: str) -> bool:
        """Checks if string starts with upi:// scheme."""
        if not text or not isinstance(text, str):
            return False
        stripped = text.strip().lower()
        return stripped.startswith("upi://pay") or stripped.startswith("upi://")

    @classmethod
    def is_valid_vpa_syntax(cls, vpa: str) -> bool:
        """
        Validates syntactic correctness of a VPA address based on NPCI specs:
        - Must contain exactly one '@'
        - Username: 2-64 alphanumeric, dot, hyphen, underscore
        - Handle: 2-32 alphanumeric characters
        - No adjacent or trailing dots
        """
        if not vpa or not isinstance(vpa, str):
            return False
        clean = vpa.strip()
        if clean.count("@") != 1:
            return False
        user, handle = clean.split("@")
        if not (2 <= len(user) <= 64 and 2 <= len(handle) <= 32):
            return False
        if ".." in user or user.startswith(".") or user.endswith("."):
            return False
        if not re.match(r"^[a-zA-Z0-9.\-_]+$", user):
            return False
        if not re.match(r"^[a-zA-Z0-9]+$", handle):
            return False
        return True

    @classmethod
    def extract_vpa_addresses(cls, text: str) -> List[str]:
        """
        Extracts all standalone Virtual Payment Addresses (VPAs) from plain text.
        Defensively filters out common email addresses (e.g. user@gmail.com).
        """
        if not text or not isinstance(text, str):
            return []

        vpas: List[str] = []
        for match in VPA_REGEX_PATTERN.finditer(text):
            candidate = match.group(0).strip()
            handle = match.group(2).lower()

            # Rule 1: Exclude standard email domains
            email_domain = f"{handle}.com"
            if handle in COMMON_EMAIL_DOMAINS or email_domain in COMMON_EMAIL_DOMAINS:
                continue

            # Rule 2: If handle is in popular PSP handles or contains bank/pay keywords
            is_recognized_psp = (
                handle in POPULAR_PSP_HANDLES
                or any(k in handle for k in ["bank", "pay", "upi", "axis", "sbi", "hdfc", "icici", "pnb", "boi", "kotak"])
            )

            if is_recognized_psp and cls.is_valid_vpa_syntax(candidate):
                vpas.append(candidate)

        return list(dict.fromkeys(vpas))

    @classmethod
    def parse(cls, raw_uri: str) -> UpiIntentDetails:
        """
        Parses an NPCI standard UPI URI (e.g. upi://pay?pa=...&pn=...&am=...)
        or an EMVCo BharatQR payload.
        Handles URL-encoded query strings and parameters.
        """
        raw_uri_clean = raw_uri.strip() if raw_uri else ""

        # Case 1: Check if input is an EMVCo / BharatQR payload
        if BharatQrParser.is_emvco_payload(raw_uri_clean):
            bqr_details = BharatQrParser.parse_bharat_qr(raw_uri_clean)
            if bqr_details:
                return bqr_details

        # Case 2: UPI URI scheme (upi://pay?...)
        if not cls.is_upi_uri(raw_uri_clean):
            return UpiIntentDetails(
                is_upi=False,
                is_valid_format=False,
                raw_uri=raw_uri_clean,
            )

        # Parse query string
        parsed = urllib.parse.urlparse(raw_uri_clean)
        query_str = parsed.query
        params = urllib.parse.parse_qs(query_str, keep_blank_values=True)

        def get_single(key: str) -> Optional[str]:
            vals = params.get(key)
            if vals and len(vals) > 0 and vals[0].strip():
                return urllib.parse.unquote(vals[0].strip())
            return None

        pa = get_single("pa")
        pn = get_single("pn")
        mc = get_single("mc")
        tr = get_single("tr")
        tn = get_single("tn")
        cu = get_single("cu") or "INR"
        mode = get_single("mode")
        url_param = get_single("url")
        orgid = get_single("orgid")
        sign = get_single("sign")
        mid = get_single("mid")
        msid = get_single("msid")
        mtid = get_single("mtid")

        # Parse amount
        am_val: Optional[float] = None
        am_raw = get_single("am")
        if am_raw:
            try:
                am_val = round(float(am_raw), 2)
            except ValueError:
                am_val = None

        # Decompose VPA
        vpa_user = None
        vpa_handle = None
        is_valid = True

        if pa:
            pa_clean = pa.strip()
            if cls.is_valid_vpa_syntax(pa_clean):
                parts = pa_clean.lower().split("@", 1)
                vpa_user = parts[0]
                vpa_handle = parts[1]
            else:
                is_valid = False
        else:
            is_valid = False

        return UpiIntentDetails(
            is_upi=True,
            pa=pa,
            pn=pn,
            mc=mc,
            tr=tr,
            tn=tn,
            am=am_val,
            cu=cu,
            mode=mode,
            url=url_param,
            orgid=orgid,
            sign=sign,
            mid=mid,
            msid=msid,
            mtid=mtid,
            vpa_user=vpa_user,
            vpa_handle=vpa_handle,
            is_valid_format=is_valid,
            is_bharat_qr=False,
            raw_uri=raw_uri_clean,
        )

