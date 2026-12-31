"""Servidor WebSocket+TLS do LOOI PC Agent (protocolo v4)."""
from __future__ import annotations

import asyncio
import base64
import hmac
import json
import logging
import socket
import ssl
import time
from typing import Any

import config as cfgmod
from capture import ChangeTracker, CapturedFrame, capture_frame, dhash, list_monitors
from media_control import (
    ALLOWED_MEDIA_ACTIONS,
    is_valid_https_url,
    open_url,
    perform_media_action,
    set_clipboard,
)
from privacy import PrivacyGuard
from window_meta import get_active_window_rect, get_window_snapshot

log = logging.getLogger("looi.pc")

STATUS_INTERVAL_SEC = 5
AUTH_TIMEOUT_SEC = 8


class PcAgentServer:
    def __init__(self, config: cfgmod.AgentConfig, guard: PrivacyGuard | None = None):
        self.config = config
        self.guard = guard or PrivacyGuard(blacklist_path=config.blacklist_path)
        self.clients: set[Any] = set()
        self.paused = False
        self.watch_enabled = False
        self.watch_interval = int(getattr(config, "watch_interval", 60) or 60)
        self.min_diff_bits = 10
        self.selected_monitor = 1
        self.tracker = ChangeTracker(self.min_diff_bits)
        self.started_at = time.time()
        self._loop: asyncio.AbstractEventLoop | None = None
        self._stop_event: asyncio.Event | None = None
        self._status_task: asyncio.Task | None = None
        self._watch_task: asyncio.Task | None = None
        self.last_reply_seq = 0
        self.last_reply_text = ""
        self._mdns = None
        self._mdns_info = None

    @property
    def connected_count(self) -> int:
        return len(self.clients)

    # ---------------- utilidades ----------------

    @staticmethod
    def _parse(raw) -> dict | None:
        try:
            if isinstance(raw, (bytes, bytearray)):
                raw = raw.decode("utf-8")
            data = json.loads(raw)
            return data if isinstance(data, dict) else None
        except Exception:
            return None

    def _check_token(self, token: Any) -> bool:
        if not isinstance(token, str) or not self.config.token:
            return False
        return hmac.compare_digest(token, self.config.token)

    @staticmethod
    async def _send(websocket, payload: dict) -> bool:
        try:
            await websocket.send(json.dumps(payload, ensure_ascii=False))
            return True
        except Exception:
            return False

    async def _broadcast(self, payload: dict) -> None:
        if not self.clients:
            return
        for ws in list(self.clients):
            ok = await self._send(ws, payload)
            if not ok:
                self.clients.discard(ws)

    # ---------------- payloads ----------------

    async def hai_payload(self) -> dict:
        monitors = await asyncio.to_thread(list_monitors)
        return {
            "type": "hello_ok",
            "monitors": [{"id": m.id, "w": m.w, "h": m.h, "primary": m.primary} for m in monitors],
            "paused": self.paused,
            "watch": self.watch_enabled,
            "capabilities": ["screen", "mediaControl", "clipboard", "openUrlHttpsOnly", "watch"],
            "version": "4.1",
            "replySeq": self.last_reply_seq,
        }

    async def _status_payload(self) -> dict:
        snap = await asyncio.to_thread(get_window_snapshot, self.guard)
        return {
            "type": "pc_status",
            "app": snap["app"],
            "title": snap["title"],
            "idleSec": snap["idleSec"],
            "blocked": snap["blocked"],
            "paused": self.paused,
            "monitorId": self.selected_monitor,
        }

    async def _broadcast_status(self) -> None:
        if self.clients:
            await self._broadcast(await self._status_payload())

    # ---------------- loops ----------------

    async def _status_loop(self) -> None:
        while True:
            try:
                await self._broadcast_status()
            except asyncio.CancelledError:
                raise
            except Exception as exc:
                log.warning("Falha no status do PC: %s", exc)
            await asyncio.sleep(STATUS_INTERVAL_SEC)

    async def _watch_loop(self) -> None:
        while True:
            try:
                wait = max(30, min(int(self.watch_interval), 300))
                await asyncio.sleep(wait)
                if not self.watch_enabled or self.paused or not self.clients:
                    continue
                snap = await asyncio.to_thread(get_window_snapshot, self.guard)
                if snap["blocked"]:
                    continue
                frame: CapturedFrame = await asyncio.to_thread(
                    capture_frame, self.selected_monitor, self.config.max_width, self.config.jpeg_quality, None
                )
                changed, diff = self.tracker.update(self.selected_monitor, frame.image)
                if not changed:
                    continue
                payload = {
                    "type": "pc_watch",
                    "monitorId": self.selected_monitor,
                    "changed": True,
                    "diffBits": diff,
                    "hash": f"{dhash(frame.image):016x}",
                    "width": frame.width,
                    "height": frame.height,
                    "data": base64.b64encode(frame.jpeg).decode("ascii"),
                    "at": int(time.time() * 1000),
                }
                await self._broadcast(payload)
            except asyncio.CancelledError:
                raise
            except Exception as exc:
                log.warning("Falha no acompanhamento de tela: %s", exc)

    def _ensure_watch_task(self) -> None:
        if not self.watch_enabled:
            return
        if self._watch_task is None or self._watch_task.done():
            self._watch_task = asyncio.create_task(self._watch_loop())

    def _cancel_watch_task(self) -> None:
        task = self._watch_task
        self._watch_task = None
        if task is not None and not task.done():
            task.cancel()

    # ---------------- autenticação / cliente ----------------

    async def handle_client(self, websocket, path=None) -> None:
        try:
            raw = await asyncio.wait_for(websocket.recv(), timeout=AUTH_TIMEOUT_SEC)
        except Exception:
            try:
                await websocket.close(4000, "auth timeout")
            except Exception:
                pass
            return

        auth = self._parse(raw)
        if not auth or auth.get("type") != "auth" or not self._check_token(auth.get("token")):
            await self._send(websocket, {"type": "error", "message": "Token inválido."})
            try:
                await websocket.close(4003, "auth failed")
            except Exception:
                pass
            return

        self.clients.add(websocket)
        log.info("LOOI Android autenticado (%d cliente(s)).", len(self.clients))
        try:
            await self._send(websocket, await self.hai_payload())
            self._ensure_watch_task()
            while True:
                raw = await websocket.recv()
                if raw is None:
                    break
                await self.handle_message(websocket, raw)
        except asyncio.CancelledError:
            raise
        except Exception as exc:
            log.debug("Cliente desconectou: %s", exc)
        finally:
            self.clients.discard(websocket)
            if not self.clients:
                self._cancel_watch_task()
            try:
                await websocket.close()
            except Exception:
                pass

    async def handle_message(self, websocket, raw) -> None:
        msg = self._parse(raw)
        if msg is None:
            await self._send(websocket, {"type": "error", "message": "JSON inválido."})
            return
        kind = msg.get("type")
        try:
            if kind == "request_screen":
                await self._handle_screen(websocket, msg)
            elif kind == "set_watch_mode":
                self.watch_enabled = bool(msg.get("enabled", False))
                self.watch_interval = max(30, min(int(msg.get("intervalSec", self.watch_interval) or 60), 300))
                self.min_diff_bits = max(1, min(int(msg.get("minDiffBits", 10) or 10), 64))
                self.tracker.min_diff_bits = self.min_diff_bits
                if self.watch_enabled:
                    self._ensure_watch_task()
                else:
                    self._cancel_watch_task()
                await self._send(websocket, {"type": "ack", "for": "set_watch_mode", "ok": True})
            elif kind == "set_paused":
                self.paused = bool(msg.get("paused", False))
                await self._broadcast_status()
            elif kind == "clipboard_set":
                text = msg.get("text", "")
                if not isinstance(text, str) or not text.strip():
                    await self._send(websocket, {"type": "error", "message": "Texto vazio."})
                else:
                    ok = await asyncio.to_thread(set_clipboard, text)
                    await self._send(websocket, {"type": "ack", "for": "clipboard_set", "ok": bool(ok)})
            elif kind == "media_control":
                action = msg.get("action")
                if action not in ALLOWED_MEDIA_ACTIONS:
                    await self._send(websocket, {"type": "error", "message": "Ação de mídia inválida."})
                else:
                    ok = await asyncio.to_thread(perform_media_action, action)
                    await self._send(websocket, {"type": "ack", "for": "media_control", "ok": bool(ok), "action": action})
            elif kind == "open_url":
                url = msg.get("url", "")
                if not is_valid_https_url(url):
                    await self._send(websocket, {"type": "error", "message": "Somente URLs https são permitidas."})
                else:
                    ok = await asyncio.to_thread(open_url, url)
                    await self._send(websocket, {"type": "ack", "for": "open_url", "ok": bool(ok)})
            elif kind == "looi_reply":
                text = msg.get("text", "")
                if not isinstance(text, str) or not text.strip():
                    await self._send(websocket, {"type": "error", "message": "Resposta vazia."})
                else:
                    clean = " ".join(text.split())[:600]
                    self.last_reply_text = clean
                    self.last_reply_seq += 1
                    await self._send(websocket, {"type": "ack", "for": "looi_reply", "ok": True, "seq": self.last_reply_seq})
            elif kind == "ping":
                await self._send(websocket, {"type": "pong"})
            else:
                await self._send(websocket, {"type": "error", "message": f"Tipo desconhecido: {kind}"})
        except asyncio.CancelledError:
            raise
        except Exception as exc:
            payload = {"type": "error", "message": f"Erro ao processar {kind}: {exc}"}
            if kind == "request_screen":
                payload["requestId"] = str(msg.get("requestId") or "")
            await self._send(websocket, payload)

    async def _handle_screen(self, websocket, msg: dict) -> None:
        request_id = str(msg.get("requestId") or "")
        if self.paused:
            await self._send(websocket, {"type": "screen_blocked", "requestId": request_id, "reason": "pausado"})
            return
        snap = await asyncio.to_thread(get_window_snapshot, self.guard)
        if snap["blocked"]:
            await self._send(websocket, {"type": "screen_blocked", "requestId": request_id, "reason": "janela_privada"})
            return
        try:
            monitor_id = int(msg.get("monitorId") or self.selected_monitor or 1)
            max_width = int(msg.get("maxWidth") or self.config.max_width)
            quality = int(msg.get("quality") or self.config.jpeg_quality)
            focus_mode = str(msg.get("mode") or "") == "active_window" or bool(msg.get("focusActiveWindow", False))
            focus_rect = await asyncio.to_thread(get_active_window_rect) if focus_mode else None
            frame: CapturedFrame = await asyncio.to_thread(
                capture_frame, monitor_id, max_width, quality, focus_rect
            )
        except Exception as exc:
            await self._send(websocket, {
                "type": "error",
                "requestId": request_id,
                "message": f"Falha ao capturar tela: {exc}",
            })
            return
        await self._send(websocket, {
            "type": "screen_frame",
            "requestId": request_id,
            "data": base64.b64encode(frame.jpeg).decode("ascii"),
            "width": frame.width,
            "height": frame.height,
            "changed": True,
            "monitorId": monitor_id,
        })

    # ---------------- controle local (bandeja / atalho) ----------------

    def toggle_paused(self) -> bool:
        self.paused = not self.paused
        self._schedule(self._broadcast_status())
        return self.paused

    def set_paused_sync(self, paused: bool) -> None:
        self.paused = bool(paused)
        self._schedule(self._broadcast_status())

    def cycle_monitor(self) -> int:
        monitors = list_monitors()
        if not monitors:
            self.selected_monitor = 1
        else:
            ids = [m.id for m in monitors]
            idx = ids.index(self.selected_monitor) + 1 if self.selected_monitor in ids else 0
            self.selected_monitor = ids[idx % len(ids)]
        self._schedule(self._broadcast_status())
        return self.selected_monitor

    def rotate_token(self) -> str:
        token = cfgmod.rotate_token(self.config)
        self._schedule(self._kick_clients())
        return token

    async def _kick_clients(self) -> None:
        for ws in list(self.clients):
            await self._send(ws, {"type": "error", "message": "Token renovado. Pareie novamente."})
            try:
                await ws.close(4003, "token rotated")
            except Exception:
                pass
        self.clients.clear()
        self._cancel_watch_task()

    def push_looi_chat(self, text: str) -> bool:
        clean = " ".join(str(text or "").split())[:600]
        if not clean or not self.clients:
            return False
        self._schedule(self._broadcast({"type": "looi_chat", "text": clean}))
        return True

    def _schedule(self, coro) -> None:
        if self._loop is not None and self._loop.is_running():
            asyncio.run_coroutine_threadsafe(coro, self._loop)
        else:
            coro.close()

    # ---------------- mDNS ----------------

    def _start_mdns(self) -> None:
        try:
            from zeroconf import ServiceInfo, Zeroconf
            safe = "".join(ch if ch.isalnum() or ch in "-_" else "-" for ch in (self.config.device_name or "LOOI-PC"))
            ip = cfgmod.detect_lan_ip()
            self._mdns = Zeroconf()
            self._mdns_info = ServiceInfo(
                "_looi-pc._tcp.local.",
                f"{safe}._looi-pc._tcp.local.",
                addresses=[socket.inet_aton(ip)],
                port=int(self.config.port),
                properties={"name": self.config.device_name or "LOOI PC"},
                server=f"{safe}.local.",
            )
            self._mdns.register_service(self._mdns_info)
        except Exception as exc:
            log.debug("mDNS indisponível: %s", exc)
            self._mdns = None
            self._mdns_info = None

    def _stop_mdns(self) -> None:
        try:
            if self._mdns is not None and self._mdns_info is not None:
                self._mdns.unregister_service(self._mdns_info)
            if self._mdns is not None:
                self._mdns.close()
        except Exception:
            pass
        self._mdns = None
        self._mdns_info = None

    # ---------------- ciclo de vida ----------------

    async def serve(self) -> None:
        import websockets
        ctx = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
        ctx.load_cert_chain(str(self.config.cert_path), str(self.config.key_path))
        self._loop = asyncio.get_running_loop()
        self._stop_event = asyncio.Event()
        async with websockets.serve(
            self.handle_client,
            self.config.host,
            int(self.config.port),
            ssl=ctx,
            max_size=8 * 1024 * 1024,
            ping_interval=20,
            ping_timeout=20,
        ):
            self._status_task = asyncio.create_task(self._status_loop())
            self._start_mdns()
            log.info(
                "LOOI PC Agent ouvindo em wss://%s:%s (TLS pinning obrigatório)",
                self.config.host,
                self.config.port,
            )
            try:
                await self._stop_event.wait()
            finally:
                self._cancel_watch_task()
                if self._status_task is not None:
                    self._status_task.cancel()
                self._stop_mdns()
                for ws in list(self.clients):
                    try:
                        await ws.close(1001, "servidor encerrando")
                    except Exception:
                        pass
                self.clients.clear()

    def run_forever(self) -> None:
        asyncio.run(self.serve())

    def shutdown(self) -> None:
        loop = self._loop
        event = self._stop_event
        if loop is not None and event is not None and loop.is_running():
            loop.call_soon_threadsafe(event.set)
