"""Bandeja/Janela do LOOI PC Agent com QR Code, pausa e troca de token."""
from __future__ import annotations

import json
import logging
import os
import subprocess
import sys
import webbrowser
from pathlib import Path

import config as cfgmod

log = logging.getLogger("looi.tray")


def _open_path(path: Path) -> None:
    try:
        if sys.platform.startswith("win"):
            os.startfile(str(path))  # type: ignore[attr-defined]
            return
        if sys.platform == "darwin":
            subprocess.Popen(["open", str(path)])
            return
        if subprocess.run(["which", "xdg-open"], capture_output=True).returncode == 0:
            subprocess.Popen(["xdg-open", str(path)])
            return
    except Exception:
        pass
    try:
        webbrowser.open(path.resolve().as_uri())
    except Exception:
        pass


class TrayApp:
    def __init__(self, config: cfgmod.AgentConfig, server):
        import tkinter as tk
        self.tk = tk
        self.config = config
        self.server = server
        self.root = tk.Tk()
        self.root.title("LOOI PC Agent")
        self.root.withdraw()
        self.qr_window = None
        self._qr_photo = None
        self.qr_info_var = tk.StringVar()
        self.qr_status_var = tk.StringVar()
        self.pause_btn_var = tk.StringVar(value="Pausar leitura (Ctrl+Shift+L)")
        self.icon = None
        self.bubble = None
        self.bubble_label = None
        self._bubble_drag = None
        self.chat_window = None
        self.chat_text = None
        self.chat_entry = None
        self._last_reply_seq = 0
        self._hotkeys = None
        self._setup_bubble()
        self._setup_tray_icon()
        self._setup_hotkey()
        self.root.after(500, self._tick)

    # ---------------- bolha e chat ----------------

    def _setup_bubble(self) -> None:
        tk = self.tk
        try:
            win = tk.Toplevel(self.root)
            win.overrideredirect(True)
            win.attributes("-topmost", True)
            try:
                win.attributes("-alpha", 0.94)
            except Exception:
                pass
            win.geometry("+90+90")
            win.configure(bg="#0B0F14", highlightbackground="#55ECFF", highlightthickness=1)
            label = tk.Label(
                win, text="LOOI", fg="#55ECFF", bg="#0B0F14",
                font=("TkDefaultFont", 11, "bold"), padx=12, pady=8, cursor="hand2"
            )
            label.pack()
            def start_drag(event):
                self._bubble_drag = (event.x_root - win.winfo_x(), event.y_root - win.winfo_y())
            def on_drag(event):
                if self._bubble_drag is None:
                    return
                dx, dy = self._bubble_drag
                win.geometry(f"+{event.x_root - dx}+{event.y_root - dy}")
            def stop_drag(_event):
                self._bubble_drag = None
            label.bind("<ButtonPress-1>", start_drag)
            label.bind("<B1-Motion>", on_drag)
            label.bind("<ButtonRelease-1>", stop_drag)
            label.bind("<Double-Button-1>", lambda _e: self.show_chat())
            win.bind("<Double-Button-1>", lambda _e: self.show_chat())
            self.bubble = win
            self.bubble_label = label
        except Exception as exc:
            log.debug("Bolha flutuante indisponível: %s", exc)
            self.bubble = None
            self.bubble_label = None

    def toggle_bubble(self) -> None:
        if self.bubble is None:
            self._setup_bubble()
            return
        try:
            if self.bubble.winfo_viewable():
                self.bubble.withdraw()
            else:
                self.bubble.deiconify()
                self.bubble.lift()
        except Exception:
            pass

    def show_chat(self) -> None:
        tk = self.tk
        try:
            if self.chat_window is None:
                win = tk.Toplevel(self.root)
                win.title("LOOI — Chat")
                win.geometry("420x360")
                win.configure(bg="#0B0F14")
                win.protocol("WM_DELETE_WINDOW", lambda: win.withdraw())
                txt = tk.Text(win, bg="#111821", fg="#E6F1FF", insertbackground="#E6F1FF", wrap="word", height=12, state="disabled", relief="flat")
                txt.pack(fill="both", expand=True, padx=10, pady=(10, 6))
                row = tk.Frame(win, bg="#0B0F14")
                row.pack(fill="x", padx=10, pady=(0, 10))
                entry = tk.Entry(row, bg="#111821", fg="#E6F1FF", insertbackground="#E6F1FF", relief="flat")
                entry.pack(side="left", fill="x", expand=True, ipady=6)
                def send(_event=None):
                    text = entry.get().strip()
                    if not text:
                        return "break"
                    self._append_chat("Você", text)
                    if not self.server.push_looi_chat(text):
                        self._append_chat("Sistema", "Nenhum celular conectado ao PC Agent agora.")
                    entry.delete(0, "end")
                    return "break"
                entry.bind("<Return>", send)
                tk.Button(row, text="Enviar", command=send, bg="#55ECFF", fg="#041018", relief="flat", padx=12, pady=5).pack(side="left", padx=(8, 0))
                self.chat_window = win
                self.chat_text = txt
                self.chat_entry = entry
            self.chat_window.deiconify()
            self.chat_window.lift()
            if self.chat_entry is not None:
                self.chat_entry.focus_set()
        except Exception as exc:
            log.debug("Chat indisponível: %s", exc)

    def _append_chat(self, who: str, text: str) -> None:
        try:
            if self.chat_text is None:
                return
            self.chat_text.configure(state="normal")
            self.chat_text.insert("end", f"{who}: {text}\n")
            self.chat_text.see("end")
            self.chat_text.configure(state="disabled")
        except Exception:
            pass

    # ---------------- QR ----------------

    def show_qr(self) -> None:
        import qrcode
        from PIL import Image, ImageTk

        payload = cfgmod.build_pairing_payload(self.config)
        qr = qrcode.QRCode(error_correction=qrcode.constants.ERROR_CORRECT_M, box_size=8, border=2)
        qr.add_data(json.dumps(payload, ensure_ascii=False))
        qr.make(fit=True)
        img = qr.make_image(fill_color="black", back_color="white").convert("RGB").resize((300, 300), Image.NEAREST)
        photo = ImageTk.PhotoImage(img)
        self._qr_photo = photo
        tk = self.tk
        if self.qr_window is not None:
            try:
                self.qr_window.destroy()
            except Exception:
                pass
        win = tk.Toplevel(self.root)
        win.title("LOOI PC Agent — Pareamento")
        win.configure(bg="#0B0F14")
        self.qr_window = win
        tk.Label(win, image=photo, bg="white", bd=0).pack(padx=18, pady=(18, 10))
        tk.Label(win, text="Escaneie no LOOI → aba PC → Escanear QR Code", fg="#55ECFF", bg="#0B0F14", font=("TkDefaultFont", 10, "bold")).pack(pady=(0, 4))
        tk.Label(win, textvariable=self.qr_info_var, fg="#98A2AF", bg="#0B0F14", justify="center", wraplength=360).pack(padx=18, pady=2)
        tk.Label(win, textvariable=self.qr_status_var, fg="#98A2AF", bg="#0B0F14", justify="center", wraplength=360).pack(padx=18, pady=(2, 10))
        btns = tk.Frame(win, bg="#0B0F14")
        btns.pack(padx=14, pady=(0, 14), fill="x")
        controls = [
            (self.pause_btn_var, self.toggle_pause),
            ("Trocar Monitor", self.cycle_monitor),
            ("Gerar Novo Token", self.rotate_token),
            ("Abrir Config", self.open_config),
            ("Abrir Blacklist", self.open_blacklist),
            ("Sair", self.quit),
        ]
        for idx, (label, action) in enumerate(controls):
            if isinstance(label, str):
                text, var = label, None
            else:
                text, var = None, label
            kw = {"textvariable": var} if var is not None else {"text": text}
            tk.Button(btns, command=action, bg="#121820", fg="#E6EEF6", activebackground="#1D2833", activeforeground="#FFFFFF", relief="flat", padx=8, pady=6, **kw).grid(row=idx // 2, column=idx % 2, sticky="ew", padx=4, pady=4)
        btns.columnconfigure(0, weight=1)
        btns.columnconfigure(1, weight=1)
        win.protocol("WM_DELETE_WINDOW", self._on_close_qr)
        self._refresh_qr_info()

    def _on_close_qr(self) -> None:
        if self.icon is not None:
            if self.qr_window is not None:
                self.qr_window.withdraw()
        else:
            self.quit()

    def _refresh_qr_info(self) -> None:
        payload = cfgmod.build_pairing_payload(self.config)
        fp = payload["fingerprint"].replace("SHA256:", "")
        info = (
            f"PC: {payload['name']}\n"
            f"Endereço: {payload['host']}:{payload['port']} (TLS)\n"
            f"Fingerprint: {fp[:16]}…{fp[-8:]}\n"
            f"Token: {payload['token'][:6]}… (mostrado completo só no QR)"
        )
        status = (
            f"Android conectado: {'sim' if self.server.connected_count > 0 else 'não'} • "
            f"Leitura: {'PAUSADA' if self.server.paused else 'ativa'} • Monitor: {self.server.selected_monitor}"
        )
        try:
            self.qr_info_var.set(info)
            self.qr_status_var.set(status)
        except Exception:
            pass
        self.pause_btn_var.set("Retomar leitura (Ctrl+Shift+L)" if self.server.paused else "Pausar leitura (Ctrl+Shift+L)")

    # ---------------- ícone / atalho ----------------

    def _make_icon_image(self):
        from PIL import Image, ImageDraw
        connected = self.server.connected_count > 0
        paused = self.server.paused
        color = (255, 212, 94) if paused else ((53, 230, 107) if connected else (95, 120, 145))
        img = Image.new("RGB", (64, 64), (4, 8, 12))
        draw = ImageDraw.Draw(img)
        draw.rounded_rectangle([10, 20, 27, 44], radius=8, fill=color)
        draw.rounded_rectangle([37, 20, 54, 44], radius=8, fill=color)
        return img

    def _setup_tray_icon(self) -> None:
        try:
            import pystray
            menu = pystray.Menu(
                pystray.MenuItem("Mostrar QR Code", self._ui_cb(self.show_qr), default=True),
                pystray.MenuItem("Abrir chat do LOOI", self._ui_cb(self.show_chat)),
                pystray.MenuItem("Mostrar/ocultar bolha flutuante", self._ui_cb(self.toggle_bubble)),
                pystray.MenuItem("Pausar/Retomar (Ctrl+Shift+L)", self._ui_cb(self.toggle_pause)),
                pystray.MenuItem("Trocar Monitor", self._ui_cb(self.cycle_monitor)),
                pystray.MenuItem("Gerar Novo Token", self._ui_cb(self.rotate_token)),
                pystray.MenuItem("Abrir Config", self._ui_cb(self.open_config)),
                pystray.MenuItem("Abrir Blacklist", self._ui_cb(self.open_blacklist)),
                pystray.Menu.SEPARATOR,
                pystray.MenuItem("Sair", self._ui_cb(self.quit)),
            )
            self.icon = pystray.Icon("looi-pc-agent", self._make_icon_image(), "LOOI PC Agent", menu)
            self.icon.run_detached()
        except Exception as exc:
            log.debug("Bandeja indisponível (%s); usando janela Tk.", exc)
            self.icon = None

    def _ui_cb(self, fn):
        return lambda *_: self.root.after(0, fn)

    def _setup_hotkey(self) -> None:
        try:
            from pynput import keyboard
            listener = keyboard.GlobalHotKeys({"<ctrl>+<shift>+l": lambda: self.root.after(0, self.toggle_pause)})
            listener.daemon = True
            listener.start()
            self._hotkeys = listener
        except Exception as exc:
            log.debug("Atalho global indisponível: %s", exc)

    # ---------------- ações ----------------

    def toggle_pause(self) -> None:
        self.server.toggle_paused()
        self._refresh_qr_info()

    def cycle_monitor(self) -> None:
        self.server.cycle_monitor()
        self._refresh_qr_info()

    def rotate_token(self) -> None:
        self.server.rotate_token()
        if self.qr_window is not None:
            self.show_qr()

    def open_config(self) -> None:
        _open_path(self.config.config_path)

    def open_blacklist(self) -> None:
        _open_path(self.config.blacklist_path)

    def _tick(self) -> None:
        try:
            if self.icon is not None:
                self.icon.icon = self._make_icon_image()
                state = "pausado" if self.server.paused else ("conectado" if self.server.connected_count > 0 else "aguardando")
                self.icon.title = f"LOOI PC Agent — {state}"
            self._refresh_qr_info()
        except Exception:
            pass
        try:
            seq = int(getattr(self.server, "last_reply_seq", 0) or 0)
            if seq > self._last_reply_seq:
                self._last_reply_seq = seq
                reply = str(getattr(self.server, "last_reply_text", "") or "")
                if reply:
                    self._append_chat("LOOI", reply)
                    if self.bubble_label is not None:
                        short = reply if len(reply) <= 42 else reply[:39] + "..."
                        self.bubble_label.configure(text=f"LOOI: {short}")
                        self.root.after(6000, lambda: self.bubble_label.configure(text="LOOI") if self.bubble_label is not None else None)
        except Exception:
            pass
        try:
            self.root.after(500, self._tick)
        except Exception:
            pass

    def run(self) -> None:
        self.show_qr()
        self.root.mainloop()

    def quit(self) -> None:
        try:
            if self._hotkeys is not None:
                self._hotkeys.stop()
        except Exception:
            pass
        try:
            if self.icon is not None:
                self.icon.stop()
        except Exception:
            pass
        try:
            self.server.shutdown()
        except Exception:
            pass
        try:
            self.root.quit()
            self.root.destroy()
        except Exception:
            pass
