"""Configuração, token, TLS autoassinado e fingerprint do LOOI PC Agent."""
from __future__ import annotations

import hashlib
import json
import os
import secrets
import socket
from dataclasses import asdict, dataclass
from pathlib import Path

APP_DIR = Path.home() / ".looi-pc-agent"
DEFAULT_PORT = 8765


@dataclass
class AgentConfig:
    host: str = "0.0.0.0"
    port: int = DEFAULT_PORT
    device_name: str = ""
    token: str = ""
    base_dir: str = ""
    max_width: int = 1024
    jpeg_quality: int = 65
    watch_interval: int = 60

    @property
    def base_path(self) -> Path:
        return Path(self.base_dir) if self.base_dir else APP_DIR

    @property
    def config_path(self) -> Path:
        return self.base_path / "config.json"

    @property
    def cert_path(self) -> Path:
        return self.base_path / "cert.pem"

    @property
    def key_path(self) -> Path:
        return self.base_path / "key.pem"

    @property
    def blacklist_path(self) -> Path:
        return self.base_path / "privacy_blacklist.json"


def _write_private(path: Path, text: str) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(text, encoding="utf-8")
    try:
        os.chmod(path, 0o600)
    except Exception:
        pass


def save_config(cfg: AgentConfig) -> None:
    data = asdict(cfg)
    _write_private(cfg.config_path, json.dumps(data, indent=2, ensure_ascii=False))


def _ensure_blacklist_file(path: Path) -> None:
    if path.exists():
        return
    source = Path(__file__).with_name("privacy_blacklist.json")
    if source.exists():
        _write_private(path, source.read_text(encoding="utf-8"))
    else:
        _write_private(path, json.dumps({"terms": []}, indent=2))


def _ensure_tls(cfg: AgentConfig) -> None:
    if cfg.cert_path.exists() and cfg.key_path.exists():
        return
    from cryptography import x509
    from cryptography.hazmat.primitives import hashes, serialization
    from cryptography.hazmat.primitives.asymmetric import rsa
    from cryptography.x509.oid import NameOID
    import datetime as dt
    import ipaddress

    key = rsa.generate_private_key(public_exponent=65537, key_size=2048)
    name = x509.Name([
        x509.NameAttribute(NameOID.COMMON_NAME, "LOOI PC Agent"),
        x509.NameAttribute(NameOID.ORGANIZATION_NAME, "LOOI"),
    ])
    now = dt.datetime.now(dt.timezone.utc)
    alt = [x509.DNSName("localhost")]
    hostname = socket.gethostname()
    if hostname:
        try:
            alt.append(x509.DNSName(hostname))
        except Exception:
            pass
    for ip in ("127.0.0.1", detect_lan_ip()):
        try:
            alt.append(x509.IPAddress(ipaddress.ip_address(ip)))
        except Exception:
            pass
    cert = (
        x509.CertificateBuilder()
        .subject_name(name)
        .issuer_name(name)
        .public_key(key.public_key())
        .serial_number(x509.random_serial_number())
        .not_valid_before(now - dt.timedelta(minutes=5))
        .not_valid_after(now + dt.timedelta(days=3650))
        .add_extension(x509.SubjectAlternativeName(alt), critical=False)
        .add_extension(x509.BasicConstraints(ca=False, path_length=None), critical=True)
        .sign(key, hashes.SHA256())
    )
    _write_private(
        cfg.cert_path,
        cert.public_bytes(serialization.Encoding.PEM).decode("ascii"),
    )
    _write_private(
        cfg.key_path,
        key.private_bytes(
            serialization.Encoding.PEM,
            serialization.PrivateFormat.TraditionalOpenSSL,
            serialization.NoEncryption(),
        ).decode("ascii"),
    )


def load_or_create(base_dir=None, port: int | None = None, host: str | None = None) -> AgentConfig:
    base = Path(base_dir) if base_dir else APP_DIR
    base.mkdir(parents=True, exist_ok=True)
    try:
        os.chmod(base, 0o700)
    except Exception:
        pass
    cfg = AgentConfig(base_dir=str(base), device_name=socket.gethostname() or "Meu PC")
    cfg_path = base / "config.json"
    if cfg_path.exists():
        try:
            data = json.loads(cfg_path.read_text(encoding="utf-8"))
            for key in ("host", "port", "device_name", "token", "max_width", "jpeg_quality", "watch_interval"):
                if key in data:
                    setattr(cfg, key, data[key])
        except Exception:
            pass
    if not cfg.token:
        cfg.token = secrets.token_urlsafe(32)
    if not cfg.device_name:
        cfg.device_name = socket.gethostname() or "Meu PC"
    if port is not None:
        cfg.port = int(port)
    if host is not None:
        cfg.host = host
    save_config(cfg)
    _ensure_tls(cfg)
    _ensure_blacklist_file(cfg.blacklist_path)
    return cfg


def rotate_token(cfg: AgentConfig) -> str:
    cfg.token = secrets.token_urlsafe(32)
    save_config(cfg)
    return cfg.token


def cert_fingerprint(cert_path) -> str:
    from cryptography import x509
    from cryptography.hazmat.primitives import serialization
    cert = x509.load_pem_x509_certificate(Path(cert_path).read_bytes())
    digest = hashlib.sha256(cert.public_bytes(serialization.Encoding.DER)).hexdigest()
    return "SHA256:" + digest


def detect_lan_ip() -> str:
    try:
        s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        s.settimeout(0.2)
        s.connect(("8.8.8.8", 80))
        ip = s.getsockname()[0]
        s.close()
        if ip and not ip.startswith("127."):
            return ip
    except Exception:
        pass
    try:
        ip = socket.gethostbyname(socket.gethostname())
        if ip:
            return ip
    except Exception:
        pass
    return "127.0.0.1"


def build_pairing_payload(cfg: AgentConfig, host_ip: str | None = None) -> dict:
    return {
        "v": 1,
        "name": cfg.device_name,
        "host": host_ip or detect_lan_ip(),
        "port": int(cfg.port),
        "tls": True,
        "fingerprint": cert_fingerprint(cfg.cert_path),
        "token": cfg.token,
    }
