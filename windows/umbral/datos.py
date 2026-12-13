"""Estado de Umbral en el PC: modos, modo activo, pases, registro y ajustes.

Se guarda en %APPDATA%\\Umbral\\estado.json (solo en este PC). Los ids de los modos
(estudio, concentracion, juego) son los mismos del celular: así se sincronizan.
"""
import json
import os
import secrets
import threading
from pathlib import Path

from . import APP

SITIOS_REDES = [
    "youtube.com", "instagram.com", "tiktok.com", "x.com", "twitter.com",
    "reddit.com", "facebook.com", "twitch.tv", "threads.net",
]


def carpeta() -> Path:
    base = os.environ.get("APPDATA") or str(Path.home() / ".config")
    p = Path(base) / APP
    p.mkdir(parents=True, exist_ok=True)
    return p


def modos_iniciales() -> list[dict]:
    return [
        {"id": "estudio", "nombre": "Estudio", "bloquea": True, "programas": [], "juegos": True,
         "sitios": list(SITIOS_REDES), "horarios": [], "ventanas": [], "tecla": "Ctrl+Alt+E"},
        {"id": "concentracion", "nombre": "Concentración", "bloquea": True, "programas": ["discord.exe"],
         "juegos": True, "sitios": SITIOS_REDES + ["discord.com"], "horarios": [], "ventanas": [],
         "tecla": "Ctrl+Alt+C"},
        {"id": "juego", "nombre": "Juego", "bloquea": False, "programas": [], "juegos": False,
         "sitios": [], "horarios": [], "ventanas": [], "tecla": "Ctrl+Alt+J"},
    ]


AJUSTES = {
    "estilo": "sereno",
    "tema": "oscuro",
    "tono": "azul",          # solo Sobrio
    "movimiento": "sistema",  # sistema, completo, suave o apagado
    "espera": 60,          # segundos del freno
    "minutos_pase": 5,
    "tecla_salir": "Ctrl+Alt+S",
    "sincro": {"activa": False, "servidor": "https://ntfy.sh", "tema": "", "clave": "", "ultimo_id": ""},
    "dispositivo": "",
    "geometria": None,
}

GUARDAR_DIAS = 120


class Almacen:
    """Estado en un dict con guardado atómico. Úsalo desde el hilo principal."""

    def __init__(self, ruta: Path | None = None):
        self.ruta = ruta or (carpeta() / "estado.json")
        self._cerrojo = threading.Lock()
        e = None
        try:
            e = json.loads(self.ruta.read_text(encoding="utf-8"))
        except (OSError, ValueError):
            pass
        self.e = self._completar(e or {})
        self.guardar()

    @staticmethod
    def _completar(e: dict) -> dict:
        e.setdefault("modos", modos_iniciales())
        e.setdefault("manual", None)
        e.setdefault("saltar", {})
        e.setdefault("pases", [])
        e.setdefault("eventos", [])
        e.setdefault("sesion_modo", None)
        e.setdefault("sesion_desde", 0)
        a = e.setdefault("ajustes", {})
        for k, v in AJUSTES.items():
            if k not in a:
                a[k] = json.loads(json.dumps(v))
        for k, v in AJUSTES["sincro"].items():
            a["sincro"].setdefault(k, v)
        if not a["dispositivo"]:
            a["dispositivo"] = "pc-" + secrets.token_hex(4)
        for m in e["modos"]:
            for k, v in (("programas", []), ("juegos", False), ("sitios", []), ("horarios", []),
                         ("ventanas", []), ("tecla", ""), ("bloquea", True)):
                m.setdefault(k, v)
        return e

    @property
    def ajustes(self) -> dict:
        return self.e["ajustes"]

    def modo(self, mid: str) -> dict | None:
        return next((m for m in self.e["modos"] if m["id"] == mid), None)

    def guardar(self):
        with self._cerrojo:
            tmp = self.ruta.with_suffix(".tmp")
            tmp.write_text(json.dumps(self.e, ensure_ascii=False, indent=1), encoding="utf-8")
            os.replace(tmp, self.ruta)
