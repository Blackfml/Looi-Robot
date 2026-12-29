import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from privacy import MANDATORY_TERMS, PrivacyGuard, load_terms, normalize


def test_normalize_strips_accents_and_case():
    assert normalize("  Itaú  ") == "itau"
    assert normalize("Navegação PRIVATIVA") == "navegacao privativa"


def test_blocks_banks_passwords_and_private_tabs():
    guard = PrivacyGuard()
    samples = [
        ("Nubank", "Extrato"),
        ("Google Chrome", "Itaú - Saldo da conta"),
        ("Bradesco", "Net Empresa"),
        ("Caixa", "Internet banking"),
        ("Santander", "Portal"),
        ("Inter", "Meu banco"),
        ("C6 Bank", ""),
        ("Mercado Livre", "Checkout - Pix"),
        ("1Password", "Cofre"),
        ("Bitwarden", "Vault"),
        ("KeePassXC", "senhas.kdbx"),
        ("LastPass", "Vault"),
        ("Google Chrome", "Nova aba anônima"),
        ("Google Chrome", "Navegação privativa"),
        ("Microsoft Edge", "InPrivate"),
        ("Google Chrome", "Incognito"),
    ]
    for app, title in samples:
        assert guard.is_blocked(app, title), f"deveria bloquear {app!r} / {title!r}"


def test_allows_normal_work_apps():
    guard = PrivacyGuard()
    samples = [
        ("Code.exe", "main.py - LOOI - Visual Studio Code"),
        ("Calculadora", "Calculadora"),
        ("explorer.exe", "Documentos"),
        ("Spotify", "Música"),
        ("Notepad", "notas.txt"),
        ("printer", "pixel art"),
    ]
    for app, title in samples:
        assert not guard.is_blocked(app, title), f"não deveria bloquear {app!r} / {title!r}"


def test_scrub_hides_title_and_app_when_blocked():
    guard = PrivacyGuard()
    blocked = guard.scrub("Nubank", "Saldo disponível R$ 10.000")
    assert blocked["blocked"] is True
    assert blocked["title"] == ""
    assert blocked["app"] == ""
    assert blocked["reason"] == "nubank"
    assert guard.sanitize_title("Nubank", "Saldo") == ""

    safe = guard.scrub("Code.exe", "main.py")
    assert safe["blocked"] is False
    assert safe["app"] == "Code.exe"
    assert safe["title"] == "main.py"
    assert guard.sanitize_title("Code.exe", "main.py") == "main.py"


def test_custom_terms_are_loaded_but_mandatory_stay_active(tmp_path):
    path = tmp_path / "privacy_blacklist.json"
    path.write_text(json.dumps({"terms": ["meuapp-secreto", "Projeto Confidencial"]}), encoding="utf-8")
    terms = load_terms(path)
    for required in ("nubank", "1password", "incognito", "navegacao privativa"):
        assert required in terms
    guard = PrivacyGuard(blacklist_path=path)
    assert guard.is_blocked("MeuApp-Secreto", "janela")
    assert guard.is_blocked("Chrome", "Projeto Confidencial")
    assert guard.is_blocked("Nubank", "Extrato")
    assert not guard.is_blocked("Code.exe", "main.py")
    assert all(t in MANDATORY_TERMS for t in ("nubank", "bitwarden", "inprivate"))


def test_short_terms_use_word_boundaries():
    guard = PrivacyGuard()
    assert not guard.is_blocked("printer", "driver")
    assert not guard.is_blocked("Foto", "pixel art")
    assert guard.is_blocked("Nubank", "pix enviado")
