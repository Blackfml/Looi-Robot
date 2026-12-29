"""Janela ativa e tempo ocioso por plataforma, com fallbacks seguros."""
from __future__ import annotations

import os
import shutil
import subprocess
import sys


def _run(cmd, timeout=1.5) -> str:
    try:
        res = subprocess.run(cmd, capture_output=True, text=True, timeout=timeout)
        if res.returncode == 0:
            return res.stdout.strip()
    except Exception:
        pass
    return ""


def _windows_active():
    import ctypes
    user32 = ctypes.windll.user32
    kernel32 = ctypes.windll.kernel32
    hwnd = user32.GetForegroundWindow()
    if not hwnd:
        return "", ""
    length = user32.GetWindowTextLengthW(hwnd)
    buf = ctypes.create_unicode_buffer(length + 1)
    user32.GetWindowTextW(hwnd, buf, length + 1)
    title = buf.value
    pid = ctypes.c_ulong()
    user32.GetWindowThreadProcessId(hwnd, ctypes.byref(pid))
    app = ""
    handle = kernel32.OpenProcess(0x1000, False, pid.value)
    if handle:
        try:
            size = ctypes.c_ulong(1024)
            exe = ctypes.create_unicode_buffer(1024)
            if kernel32.QueryFullProcessImageNameW(handle, 0, exe, ctypes.byref(size)):
                app = os.path.basename(exe.value)
        finally:
            kernel32.CloseHandle(handle)
    return app or "Windows", title


def _windows_rect():
    import ctypes
    from ctypes import wintypes
    user32 = ctypes.windll.user32
    hwnd = user32.GetForegroundWindow()
    if not hwnd:
        return None
    rect = wintypes.RECT()
    if user32.GetWindowRect(hwnd, ctypes.byref(rect)):
        return {"left": rect.left, "top": rect.top, "right": rect.right, "bottom": rect.bottom}
    return None


def _windows_idle() -> float:
    import ctypes
    from ctypes import wintypes

    class LASTINPUTINFO(ctypes.Structure):
        _fields_ = [("cbSize", wintypes.UINT), ("dwTime", wintypes.DWORD)]

    info = LASTINPUTINFO()
    info.cbSize = ctypes.sizeof(LASTINPUTINFO)
    if ctypes.windll.user32.GetLastInputInfo(ctypes.byref(info)):
        now = ctypes.windll.kernel32.GetTickCount()
        return max(0.0, ((now - info.dwTime) & 0xFFFFFFFF) / 1000.0)
    return 0.0


def _mac_active():
    script = 'tell application "System Events"\nset frontApp to first application process whose frontmost is true\nset appName to name of frontApp\nset winTitle to ""\ntry\nset winTitle to name of front window of frontApp\nend try\nreturn appName & linefeed & winTitle\nend tell'
    out = _run(["osascript", "-e", script])
    if not out:
        return "", ""
    parts = out.split("\n", 1)
    return parts[0], (parts[1] if len(parts) > 1 else "")


def _linux_active():
    if not shutil.which("xdotool"):
        return "", ""
    wid = _run(["xdotool", "getactivewindow"])
    if not wid:
        return "", ""
    title = _run(["xdotool", "getwindowname", wid])
    pid = _run(["xdotool", "getwindowpid", wid])
    app = ""
    if pid.isdigit():
        try:
            with open(f"/proc/{pid}/comm", "r", encoding="utf-8") as fh:
                app = fh.read().strip()
        except Exception:
            app = ""
    return app, title


def _linux_idle() -> float:
    if shutil.which("xprintidle"):
        out = _run(["xprintidle"])
        if out.isdigit():
            return int(out) / 1000.0
    return 0.0


def _linux_rect():
    if not shutil.which("xdotool"):
        return None
    out = _run(["xdotool", "getactivewindow", "getwindowgeometry", "--shell"])
    values = {}
    for line in out.splitlines():
        if "=" in line:
            k, v = line.split("=", 1)
            values[k.strip()] = v.strip()
    try:
        x = int(values["X"]); y = int(values["Y"]); w = int(values["WIDTH"]); h = int(values["HEIGHT"])
        if w > 0 and h > 0:
            return {"left": x, "top": y, "right": x + w, "bottom": y + h}
    except Exception:
        pass
    return None


def get_active_window() -> tuple[str, str]:
    try:
        if sys.platform.startswith("win"):
            return _windows_active()
        if sys.platform == "darwin":
            return _mac_active()
        return _linux_active()
    except Exception:
        return "", ""


def get_idle_seconds() -> float:
    try:
        if sys.platform.startswith("win"):
            return _windows_idle()
        if sys.platform == "darwin":
            return 0.0
        return _linux_idle()
    except Exception:
        return 0.0


def get_active_window_rect() -> dict | None:
    try:
        if sys.platform.startswith("win"):
            return _windows_rect()
        if sys.platform == "darwin":
            return None
        return _linux_rect()
    except Exception:
        return None


def get_window_snapshot(guard) -> dict:
    app, title = get_active_window()
    idle = int(get_idle_seconds())
    clean = guard.scrub(app, title)
    return {
        "app": clean["app"],
        "title": clean["title"],
        "idleSec": idle,
        "blocked": clean["blocked"],
        "reason": clean["reason"],
    }
