import asyncio
import base64
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

import config as cfgmod
import media_control
import server as srvmod
from capture import CapturedFrame
from privacy import PrivacyGuard
from server import PcAgentServer


class FakeWS:
    def __init__(self, incoming):
        self.incoming = list(incoming)
        self.sent = []
        self.closed = None

    async def recv(self):
        if self.incoming:
            return self.incoming.pop(0)
        return None

    async def send(self, text):
        self.sent.append(json.loads(text))

    async def close(self, code=1000, reason=""):
        self.closed = (code, reason)


def build_server(tmp_path, monkeypatch, snapshot=None, paused=False):
    cfg = cfgmod.AgentConfig(
        base_dir=str(tmp_path), device_name="PC Teste", token="token-seguro-123", port=0
    )
    server = PcAgentServer(cfg, guard=PrivacyGuard(terms=[]))
    server.paused = paused
    monkeypatch.setattr(srvmod, "list_monitors", lambda: [])
    monkeypatch.setattr(srvmod, "get_active_window_rect", lambda: None)
    monkeypatch.setattr(
        srvmod,
        "get_window_snapshot",
        lambda guard: snapshot or {"app": "Code.exe", "title": "main.py", "idleSec": 3, "blocked": False, "reason": ""},
    )
    calls = []

    def fake_capture(monitor_id=1, max_width=1024, quality=65, focus_rect=None):
        calls.append({"monitor_id": monitor_id, "max_width": max_width, "quality": quality, "focus_rect": focus_rect})
        return CapturedFrame(jpeg=b"fakejpeg", width=320, height=180, image=None)

    monkeypatch.setattr(srvmod, "capture_frame", fake_capture)
    return server, calls


def run_client(server, ws):
    asyncio.run(server.handle_client(ws))


def test_rejects_wrong_token(tmp_path, monkeypatch):
    server, calls = build_server(tmp_path, monkeypatch)
    ws = FakeWS([json.dumps({"type": "auth", "token": "errado"})])
    run_client(server, ws)
    assert ws.closed is not None and ws.closed[0] == 4003
    assert any(m.get("type") == "error" for m in ws.sent)
    assert server.connected_count == 0
    assert calls == []


def test_rejects_non_auth_first_message(tmp_path, monkeypatch):
    server, _ = build_server(tmp_path, monkeypatch)
    ws = FakeWS([json.dumps({"type": "request_screen", "requestId": "x"})])
    run_client(server, ws)
    assert ws.closed[0] == 4003
    assert all(m.get("type") != "hello_ok" for m in ws.sent)


def test_auth_sends_hello_ok(tmp_path, monkeypatch):
    server, _ = build_server(tmp_path, monkeypatch)
    ws = FakeWS([json.dumps({"type": "auth", "token": "token-seguro-123"})])
    run_client(server, ws)
    assert ws.sent[0]["type"] == "hello_ok"
    assert ws.sent[0]["paused"] is False
    assert ws.sent[0]["monitors"] == []


def test_request_screen_returns_frame(tmp_path, monkeypatch):
    server, calls = build_server(tmp_path, monkeypatch)
    req = {"type": "request_screen", "requestId": "r1", "monitorId": 2, "maxWidth": 1200, "quality": 70, "mode": "full"}
    ws = FakeWS([json.dumps({"type": "auth", "token": "token-seguro-123"}), json.dumps(req)])
    run_client(server, ws)
    frame = [m for m in ws.sent if m.get("type") == "screen_frame"][0]
    assert frame["requestId"] == "r1"
    assert base64.b64decode(frame["data"]) == b"fakejpeg"
    assert frame["width"] == 320 and frame["height"] == 180
    assert calls == [{"monitor_id": 2, "max_width": 1200, "quality": 70, "focus_rect": None}]


def test_focus_active_window_passes_rect(tmp_path, monkeypatch):
    server, calls = build_server(tmp_path, monkeypatch)
    rect = {"left": 10, "top": 20, "right": 900, "bottom": 700}
    monkeypatch.setattr(srvmod, "get_active_window_rect", lambda: rect)
    req = {"type": "request_screen", "requestId": "r2", "monitorId": 1, "maxWidth": 1024, "quality": 65, "mode": "active_window"}
    ws = FakeWS([json.dumps({"type": "auth", "token": "token-seguro-123"}), json.dumps(req)])
    run_client(server, ws)
    assert calls[0]["focus_rect"] == rect
    assert any(m.get("type") == "screen_frame" for m in ws.sent)


def test_blocked_window_never_captures(tmp_path, monkeypatch):
    snapshot = {"app": "Nubank", "title": "Extrato", "idleSec": 0, "blocked": True, "reason": "nubank"}
    server, calls = build_server(tmp_path, monkeypatch, snapshot=snapshot)
    req = {"type": "request_screen", "requestId": "r3", "monitorId": 1}
    ws = FakeWS([json.dumps({"type": "auth", "token": "token-seguro-123"}), json.dumps(req)])
    run_client(server, ws)
    blocked = [m for m in ws.sent if m.get("type") == "screen_blocked"]
    assert blocked and blocked[0]["requestId"] == "r3"
    assert blocked[0]["reason"] == "janela_privada"
    assert calls == []


def test_paused_never_captures(tmp_path, monkeypatch):
    server, calls = build_server(tmp_path, monkeypatch, paused=True)
    req = {"type": "request_screen", "requestId": "r4", "monitorId": 1}
    ws = FakeWS([json.dumps({"type": "auth", "token": "token-seguro-123"}), json.dumps(req)])
    run_client(server, ws)
    blocked = [m for m in ws.sent if m.get("type") == "screen_blocked"]
    assert blocked and blocked[0]["reason"] == "pausado"
    assert calls == []


def test_capture_failure_returns_request_id(tmp_path, monkeypatch):
    server, _ = build_server(tmp_path, monkeypatch)

    def fail_capture(monitor_id=1, max_width=1024, quality=65, focus_rect=None):
        raise RuntimeError("monitor indisponível")

    monkeypatch.setattr(srvmod, "capture_frame", fail_capture)
    req = {"type": "request_screen", "requestId": "r5", "monitorId": 1}
    ws = FakeWS([json.dumps({"type": "auth", "token": "token-seguro-123"}), json.dumps(req)])
    run_client(server, ws)
    errors = [m for m in ws.sent if m.get("type") == "error"]
    assert errors and errors[0]["requestId"] == "r5"
    assert "Falha ao capturar tela" in errors[0]["message"]
    assert all(m.get("type") != "screen_frame" for m in ws.sent)


def test_set_paused_and_invalid_media_action(tmp_path, monkeypatch):
    server, _ = build_server(tmp_path, monkeypatch)
    incoming = [
        json.dumps({"type": "auth", "token": "token-seguro-123"}),
        json.dumps({"type": "set_paused", "paused": True}),
        json.dumps({"type": "media_control", "action": "rm -rf /"}),
        json.dumps({"type": "open_url", "url": "http://example.com"}),
        "não é json",
    ]
    ws = FakeWS(incoming)
    run_client(server, ws)
    assert server.paused is True
    errors = [m for m in ws.sent if m.get("type") == "error"]
    assert len(errors) >= 3
    statuses = [m for m in ws.sent if m.get("type") == "pc_status"]
    assert statuses and statuses[-1]["paused"] is True


def test_rotate_token_changes_secret(tmp_path, monkeypatch):
    server, _ = build_server(tmp_path, monkeypatch)
    old = server.config.token
    new = server.rotate_token()
    assert new != old and len(new) >= 32
    saved = json.loads(server.config.config_path.read_text(encoding="utf-8"))
    assert saved["token"] == new


def test_open_url_only_https(monkeypatch):
    opened = []
    monkeypatch.setattr(media_control.webbrowser, "open", lambda url: opened.append(url) or True)
    assert media_control.is_valid_https_url("https://example.com/path?q=1#x")
    for bad in ["http://example.com", "javascript:alert(1)", "file:///etc/passwd", "https://", "", "https://exa mple.com", "ftp://example.com"]:
        assert not media_control.is_valid_https_url(bad)
        assert media_control.open_url(bad) is False
    assert opened == []
    assert media_control.open_url("https://example.com") is True
    assert opened == ["https://example.com"]
