"""Controle de mídia, área de transferência e abertura de URL https (sem shell da IA)."""
from __future__ import annotations

import os
import shutil
import subprocess
import sys
import webbrowser
from urllib.parse import urlparse

ALLOWED_MEDIA_ACTIONS = {"play_pause", "next", "prev", "vol_up", "vol_down", "mute"}


def is_valid_https_url(url: str) -> bool:
    if not isinstance(url, str):
        return False
    candidate = url.strip()
    if not candidate or len(candidate) > 2000:
        return False
    if any(ord(ch) < 33 or ch in "\r\n\t" for ch in candidate):
        return False
    try:
        parsed = urlparse(candidate)
    except Exception:
        return False
    return parsed.scheme == "https" and bool(parsed.netloc) and "." in parsed.netloc


def open_url(url: str) -> bool:
    if not is_valid_https_url(url):
        return False
    try:
        return bool(webbrowser.open(url.strip()))
    except Exception:
        return False


def _windows_tap(vk: int) -> None:
    import ctypes
    user32 = ctypes.windll.user32
    user32.keybd_event(vk, 0, 0, 0)
    user32.keybd_event(vk, 0, 0x0002, 0)


def _windows_media(action: str) -> bool:
    vk = {
        "play_pause": 0xB3, "next": 0xB0, "prev": 0xB1,
        "vol_up": 0xAF, "vol_down": 0xAE, "mute": 0xAD,
    }.get(action)
    if vk is None:
        return False
    _windows_tap(vk)
    return True


def _linux_media(action: str) -> bool:
    if action in {"play_pause", "next", "prev"} and shutil.which("playerctl"):
        arg = {"play_pause": "play-pause", "next": "next", "prev": "previous"}[action]
        try:
            return subprocess.run(["playerctl", arg], timeout=2, capture_output=True).returncode == 0
        except Exception:
            return False
    if shutil.which("pactl"):
        args = {
            "vol_up": ["pactl", "set-sink-volume", "@DEFAULT_SINK@", "+5%"],
            "vol_down": ["pactl", "set-sink-volume", "@DEFAULT_SINK@", "-5%"],
            "mute": ["pactl", "set-sink-mute", "@DEFAULT_SINK@", "toggle"],
        }.get(action)
        if args:
            try:
                return subprocess.run(args, timeout=2, capture_output=True).returncode == 0
            except Exception:
                return False
    if shutil.which("amixer") and action in {"vol_up", "vol_down", "mute"}:
        arg = {"vol_up": "5%+", "vol_down": "5%-", "mute": "toggle"}[action]
        try:
            return subprocess.run(["amixer", "-q", "set", "Master", arg], timeout=2, capture_output=True).returncode == 0
        except Exception:
            return False
    return False


def _mac_media(action: str) -> bool:
    script = {
        "play_pause": 'tell application "Music" to playpause',
        "next": 'tell application "Music" to next track',
        "prev": 'tell application "Music" to previous track',
        "vol_up": 'set volume output volume ((output volume of (get volume settings)) + 5)',
        "vol_down": 'set volume output volume ((output volume of (get volume settings)) - 5)',
        "mute": 'set volume output muted (not (output muted of (get volume settings)))',
    }.get(action)
    if not script:
        return False
    try:
        return subprocess.run(["osascript", "-e", script], timeout=2, capture_output=True).returncode == 0
    except Exception:
        return False


def perform_media_action(action: str) -> bool:
    if action not in ALLOWED_MEDIA_ACTIONS:
        return False
    try:
        if sys.platform.startswith("win"):
            return _windows_media(action)
        if sys.platform == "darwin":
            return _mac_media(action)
        return _linux_media(action)
    except Exception:
        return False


def _windows_clipboard(text: str) -> bool:
    import ctypes
    from ctypes import wintypes
    user32 = ctypes.windll.user32
    kernel32 = ctypes.windll.kernel32
    CF_UNICODETEXT = 13
    GMEM_MOVEABLE = 0x0002
    kernel32.GlobalAlloc.restype = wintypes.HGLOBAL
    kernel32.GlobalLock.argtypes = [wintypes.HGLOBAL]
    kernel32.GlobalLock.restype = wintypes.LPVOID
    kernel32.GlobalUnlock.argtypes = [wintypes.HGLOBAL]
    user32.SetClipboardData.argtypes = [wintypes.UINT, wintypes.HANDLE]
    user32.SetClipboardData.restype = wintypes.HANDLE
    if not user32.OpenClipboard(None):
        return False
    try:
        user32.EmptyClipboard()
        data = (text + "\0").encode("utf-16-le")
        handle = kernel32.GlobalAlloc(GMEM_MOVEABLE, len(data))
        if not handle:
            return False
        ptr = kernel32.GlobalLock(handle)
        if not ptr:
            return False
        try:
            ctypes.memmove(ptr, data, len(data))
        finally:
            kernel32.GlobalUnlock(handle)
        if not user32.SetClipboardData(CF_UNICODETEXT, handle):
            return False
        return True
    finally:
        user32.CloseClipboard()


def set_clipboard(text: str) -> bool:
    if not isinstance(text, str):
        return False
    text = text[:4000]
    try:
        if sys.platform.startswith("win"):
            return _windows_clipboard(text)
        cmds = []
        if sys.platform == "darwin":
            cmds = [["pbcopy"]]
        else:
            if shutil.which("wl-copy"):
                cmds.append(["wl-copy"])
            if shutil.which("xclip"):
                cmds.append(["xclip", "-selection", "clipboard"])
            if shutil.which("xsel"):
                cmds.append(["xsel", "--clipboard", "--input"])
        for cmd in cmds:
            try:
                res = subprocess.run(cmd, input=text, text=True, timeout=2, capture_output=True)
                if res.returncode == 0:
                    return True
            except Exception:
                continue
        return False
    except Exception:
        return False
