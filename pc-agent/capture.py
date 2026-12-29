"""Captura de tela em memória, dHash 64 bits e detecção de mudanças.

Nenhum frame é gravado em disco. mss/Pillow são importados tardiamente para
permitir testar dHash e ChangeTracker sem dependências nativas.
"""
from __future__ import annotations

import io
from dataclasses import dataclass


@dataclass
class MonitorInfo:
    id: int
    w: int
    h: int
    primary: bool = False


@dataclass
class CapturedFrame:
    jpeg: bytes
    width: int
    height: int
    image: object = None


def list_monitors() -> list[MonitorInfo]:
    try:
        import mss
        with mss.mss() as sct:
            out = []
            for idx, mon in enumerate(sct.monitors[1:], start=1):
                out.append(MonitorInfo(
                    id=idx,
                    w=int(mon.get("width", 0)),
                    h=int(mon.get("height", 0)),
                    primary=(int(mon.get("left", 0)) == 0 and int(mon.get("top", 0)) == 0),
                ))
            return out
    except Exception:
        return []


def dhash(img, hash_size: int = 8) -> int:
    gray = img.convert("L").resize((hash_size + 1, hash_size))
    pixels = list(gray.getdata())
    bits = 0
    row_len = hash_size + 1
    for row in range(hash_size):
        base = row * row_len
        for col in range(hash_size):
            left = pixels[base + col]
            right = pixels[base + col + 1]
            bits = (bits << 1) | (1 if left > right else 0)
    return bits


def hamming(a: int, b: int) -> int:
    return (int(a) ^ int(b)).bit_count()


def fit_size(width: int, height: int, max_width: int) -> tuple[int, int]:
    if max_width and width > max_width > 0:
        scale = max_width / float(width)
        return max(1, int(round(width * scale))), max(1, int(round(height * scale)))
    return max(1, int(width)), max(1, int(height))


def _crop_for_monitor(base: dict, focus_rect: dict | None):
    if not focus_rect:
        return base
    try:
        left = max(base["left"], int(focus_rect["left"]))
        top = max(base["top"], int(focus_rect["top"]))
        right = min(base["left"] + base["width"], int(focus_rect["right"]))
        bottom = min(base["top"] + base["height"], int(focus_rect["bottom"]))
        if right - left >= 64 and bottom - top >= 64:
            return {"left": left, "top": top, "width": right - left, "height": bottom - top}
    except Exception:
        pass
    return base


def capture_frame(monitor_id: int = 1, max_width: int = 1024, quality: int = 65, focus_rect: dict | None = None) -> CapturedFrame:
    import mss
    from PIL import Image

    max_width = max(256, min(int(max_width or 1024), 1920))
    quality = max(30, min(int(quality or 65), 85))
    with mss.mss() as sct:
        monitors = sct.monitors
        idx = int(monitor_id or 1)
        if idx < 1 or idx >= len(monitors):
            idx = 1 if len(monitors) > 1 else 0
        base = monitors[idx]
        region = _crop_for_monitor(base, focus_rect)
        shot = sct.grab(region)
        img = Image.frombytes("RGB", shot.size, shot.rgb)
        nw, nh = fit_size(img.width, img.height, max_width)
        if (nw, nh) != (img.width, img.height):
            img = img.resize((nw, nh), Image.LANCZOS)
        buf = io.BytesIO()
        img.save(buf, format="JPEG", quality=quality, optimize=True)
        return CapturedFrame(jpeg=buf.getvalue(), width=img.width, height=img.height, image=img)


def capture_screen(monitor_id: int = 1, max_width: int = 1024, quality: int = 65, focus_rect: dict | None = None):
    frame = capture_frame(monitor_id=monitor_id, max_width=max_width, quality=quality, focus_rect=focus_rect)
    return frame.jpeg, frame.width, frame.height


class ChangeTracker:
    """Compara o dHash atual com o último frame enviado por monitor."""

    def __init__(self, min_diff_bits: int = 10):
        self.min_diff_bits = int(min_diff_bits)
        self._last: dict[int, int] = {}

    def update(self, monitor_id: int, img) -> tuple[bool, int]:
        digest = dhash(img)
        prev = self._last.get(int(monitor_id))
        self._last[int(monitor_id)] = digest
        if prev is None:
            return True, 64
        diff = hamming(digest, prev)
        return diff >= self.min_diff_bits, diff

    def reset(self, monitor_id: int | None = None) -> None:
        if monitor_id is None:
            self._last.clear()
        else:
            self._last.pop(int(monitor_id), None)
