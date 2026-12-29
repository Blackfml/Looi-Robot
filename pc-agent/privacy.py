"""Filtro de privacidade do LOOI PC Agent.

Nunca captura a tela quando o app/título/URL atual combina com a blacklist.
A blacklist é editável em privacy_blacklist.json, mas os termos obrigatórios
(bancos, gerenciadores de senha e abas anônimas) permanecem sempre ativos.
"""
from __future__ import annotations

import json
import re
import unicodedata
from pathlib import Path

MANDATORY_TERMS = [
    "nubank", "itau", "bradesco", "caixa", "santander", "inter", "c6",
    "banco do brasil", "banco", "banking", "internet banking", "mobile banking",
    "pix", "checkout", "mercado pago", "pagseguro", "paypal",
    "1password", "bitwarden", "keepass", "lastpass", "dashlane",
    "incognito", "inprivate", "navegacao privativa", "private browsing",
    "janela anonima", "aba anonima", "senha", "password", "password manager",
    "cofre", "authenticator", "2fa", "token bancario",
]


def normalize(text: str) -> str:
    if not text:
        return ""
    folded = unicodedata.normalize("NFKD", str(text))
    folded = "".join(ch for ch in folded if not unicodedata.combining(ch))
    return re.sub(r"\s+", " ", folded.casefold()).strip()


def _dedupe(items):
    seen = set()
    out = []
    for item in items:
        norm = normalize(item)
        if norm and norm not in seen:
            seen.add(norm)
            out.append(norm)
    return out


def load_terms(blacklist_path=None) -> list[str]:
    raw = []
    if blacklist_path:
        path = Path(blacklist_path)
        if path.exists():
            try:
                data = json.loads(path.read_text(encoding="utf-8"))
                if isinstance(data, dict):
                    raw = data.get("terms", [])
                elif isinstance(data, list):
                    raw = data
            except Exception:
                raw = []
    return _dedupe(list(MANDATORY_TERMS) + [t for t in raw if isinstance(t, str)])


class PrivacyGuard:
    def __init__(self, terms=None, blacklist_path=None):
        if terms is None:
            terms = load_terms(blacklist_path)
        else:
            terms = _dedupe(list(MANDATORY_TERMS) + list(terms))
        self.terms = terms
        self._patterns = [(term, self._compile(term)) for term in terms]

    @staticmethod
    def _compile(term: str):
        escaped = re.escape(term)
        if len(term) <= 5:
            return re.compile(r"(?<![a-z0-9])" + escaped + r"(?![a-z0-9])")
        return re.compile(escaped)

    def match_reason(self, *parts) -> str:
        text = normalize(" ".join(p for p in parts if p))
        if not text:
            return ""
        for term, pattern in self._patterns:
            if pattern.search(text):
                return term
        return ""

    def is_blocked(self, app: str = "", title: str = "", url: str = "") -> bool:
        return bool(self.match_reason(app, title, url))

    def scrub(self, app: str = "", title: str = "", url: str = "") -> dict:
        reason = self.match_reason(app, title, url)
        if reason:
            return {"blocked": True, "reason": reason, "app": "", "title": "", "url": ""}
        return {"blocked": False, "reason": "", "app": app or "", "title": title or "", "url": url or ""}

    def sanitize_title(self, app: str = "", title: str = "") -> str:
        if self.is_blocked(app, title):
            return ""
        return title or ""
