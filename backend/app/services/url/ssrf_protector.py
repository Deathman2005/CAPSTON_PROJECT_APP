"""Server-Side Request Forgery (SSRF) and DNS Rebinding Protection Engine."""

import socket
import ipaddress
from typing import Tuple, List, Union
from urllib.parse import urlparse


class SSRFViolationError(Exception):
    """Raised when an inspected URL targets an internal or forbidden IP/hostname."""
    pass


# Private, loopback, link-local, and cloud metadata IP networks (IPv4 & IPv6)
DISALLOWED_NETWORKS = [
    # IPv4 Private / Loopback / Special
    ipaddress.ip_network("127.0.0.0/8"),          # Loopback
    ipaddress.ip_network("10.0.0.0/8"),           # RFC 1918 Private
    ipaddress.ip_network("172.16.0.0/12"),        # RFC 1918 Private
    ipaddress.ip_network("192.168.0.0/16"),       # RFC 1918 Private
    ipaddress.ip_network("169.254.0.0/16"),       # Link-local & Cloud Metadata (AWS/GCP/Azure)
    ipaddress.ip_network("100.64.0.0/10"),        # Carrier-grade NAT
    ipaddress.ip_network("192.0.0.0/24"),         # IETF Protocol Assignments
    ipaddress.ip_network("198.18.0.0/15"),        # Benchmarking
    ipaddress.ip_network("224.0.0.0/4"),          # Multicast
    ipaddress.ip_network("240.0.0.0/4"),          # Reserved
    ipaddress.ip_network("0.0.0.0/8"),            # Current network
    # IPv6 Loopback / Link-Local / Metadata / ULA
    ipaddress.ip_network("::1/128"),              # Loopback
    ipaddress.ip_network("::/128"),               # Unspecified
    ipaddress.ip_network("fc00::/7"),             # Unique local address (ULA)
    ipaddress.ip_network("fe80::/10"),            # Link-local
    ipaddress.ip_network("ff00::/8"),             # Multicast
    ipaddress.ip_network("::ffff:0:0/96"),        # IPv4-mapped IPv6
    ipaddress.ip_network("64:ff9b::/96"),         # IPv4/IPv6 translation
    ipaddress.ip_network("2001:db8::/32"),        # Documentation
    ipaddress.ip_network("2002::/16"),            # 6to4
    ipaddress.ip_network("fd00:ec2::254/128"),    # AWS IMDSv2 IPv6
]

FORBIDDEN_HOSTNAMES = {
    "localhost",
    "localhost.localdomain",
    "ip6-localhost",
    "ip6-loopback",
    "metadata.google.internal",
    "metadata.google",
    "instance-data",
}

DISALLOWED_PORTS = {
    21, 22, 23, 25, 53, 110, 135, 137, 138, 139, 143, 445,
    465, 587, 993, 995, 1433, 1521, 3306, 5432, 6379, 11211, 27017,
}


def is_ip_blocked(ip: Union[ipaddress.IPv4Address, ipaddress.IPv6Address]) -> Tuple[bool, str]:
    """
    Checks whether an IP address belongs to any disallowed or internal network.
    Handles IPv4-mapped IPv6, RFC 1918, link-local, loopback, and cloud metadata.
    """
    # 1. Unmap IPv4-mapped IPv6 addresses (e.g. ::ffff:127.0.0.1 -> 127.0.0.1)
    if isinstance(ip, ipaddress.IPv6Address) and ip.ipv4_mapped:
        return is_ip_blocked(ip.ipv4_mapped)

    # 2. Check standard ipaddress properties
    if (
        ip.is_loopback
        or ip.is_private
        or ip.is_link_local
        or ip.is_multicast
        or ip.is_reserved
        or ip.is_unspecified
    ):
        return True, f"IP {ip} belongs to disallowed network or is private/loopback (SSRF Protection)"

    # 3. Check explicit disallowed CIDR networks
    for network in DISALLOWED_NETWORKS:
        try:
            if ip in network:
                return True, f"IP {ip} belongs to disallowed network {network}"
        except TypeError:
            continue

    return False, ""


def resolve_and_validate_hostname(hostname: str) -> List[str]:
    """
    Safely resolves a hostname to IPv4/IPv6 addresses and verifies none belong to
    disallowed private/internal networks, mitigating DNS rebinding and IP obfuscation.
    """
    host_clean = hostname.strip().lower().strip("[]")

    if host_clean in FORBIDDEN_HOSTNAMES:
        raise SSRFViolationError(f"Access to hostname '{host_clean}' is prohibited (SSRF Protection).")

    # If already a literal IP address or integer/hex obfuscated IP
    try:
        ip: Union[ipaddress.IPv4Address, ipaddress.IPv6Address]
        if host_clean.isdigit():
            ip = ipaddress.ip_address(int(host_clean))
        elif host_clean.startswith("0x") or host_clean.startswith("0X"):
            ip = ipaddress.ip_address(int(host_clean, 16))
        else:
            ip = ipaddress.ip_address(host_clean)

        blocked, reason = is_ip_blocked(ip)
        if blocked:
            raise SSRFViolationError(f"Prohibited destination: {reason} (SSRF Protection).")
        return [str(ip)]
    except ValueError:
        pass

    # Resolve hostname via DNS
    try:
        addr_info = socket.getaddrinfo(host_clean, None, proto=socket.IPPROTO_TCP)
    except socket.gaierror as e:
        raise SSRFViolationError(f"Unable to resolve hostname '{host_clean}': {e}")

    resolved_ips: List[str] = []
    for family, _, _, _, sockaddr in addr_info:
        ip_str = sockaddr[0]
        try:
            ip = ipaddress.ip_address(ip_str)
            blocked, reason = is_ip_blocked(ip)
            if blocked:
                raise SSRFViolationError(
                    f"Hostname '{host_clean}' resolves to prohibited destination: {reason} (SSRF / DNS Rebinding Protection)."
                )
            if ip_str not in resolved_ips:
                resolved_ips.append(ip_str)
        except ValueError:
            continue

    if not resolved_ips:
        raise SSRFViolationError(f"Hostname '{host_clean}' could not be resolved to a valid IP address.")

    return resolved_ips


def validate_url_for_safe_inspection(url: str) -> None:
    """
    Complete security gate for any outbound URL inspection.
    Validates scheme, hostname, and resolves IP against SSRF rules.
    """
    parsed = urlparse(url)
    scheme = (parsed.scheme or "").lower()

    if scheme not in ("http", "https"):
        raise SSRFViolationError(f"Invalid URL scheme '{scheme}'. Only HTTP and HTTPS are permitted for safety.")

    if not parsed.hostname:
        raise SSRFViolationError("URL does not contain a valid destination host.")

    if parsed.port and parsed.port in DISALLOWED_PORTS:
        raise SSRFViolationError(f"Access to prohibited port {parsed.port} is blocked (SSRF Protection).")

    resolve_and_validate_hostname(parsed.hostname)
