"""Sincronización con el celular por ntfy.

Cada mensaje es JSON cifrado con AES-256-GCM. La llave sale de tu clave con PBKDF2-SHA256
(100 000 vueltas, sal fija «umbral-sync-v1»). El texto publicado es base64(nonce de 12 bytes + cifrado + etiqueta).
Es exactamente el mismo formato que usa la app de Android (Sincro.kt).

El código de enlace tiene la forma  umbral1|<tema de ntfy>|<clave>  y se pega en el otro equipo.
"""
import base64
import hashlib
import json
import os
import secrets
import threading
import time

SAL = b"umbral-sync-v1"
VUELTAS = 100_000
PREFIJO = "umbral1"


def llave(clave: str) -> bytes:
    return hashlib.pbkdf2_hmac("sha256", clave.encode("utf-8"), SAL, VUELTAS, 32)


def cifrar(msg: dict, k: bytes) -> str:
    from cryptography.hazmat.primitives.ciphers.aead import AESGCM
    nonce = os.urandom(12)
    datos = json.dumps(msg, separators=(",", ":")).encode("utf-8")
    return base64.b64encode(nonce + AESGCM(k).encrypt(nonce, datos, None)).decode("ascii")


def descifrar(texto: str, k: bytes) -> dict | None:
    from cryptography.hazmat.primitives.ciphers.aead import AESGCM
    try:
        crudo = base64.b64decode(texto.strip())
        return json.loads(AESGCM(k).decrypt(crudo[:12], crudo[12:], None))
    except Exception:
        return None


def nuevo_codigo() -> tuple[str, str]:
    """(tema, clave) nuevos y difíciles de adivinar."""
    alfabeto = "abcdefghijkmnpqrstuvwxyz23456789"
    tema = "umbral-" + "".join(secrets.choice(alfabeto) for _ in range(14))
    clave = "".join(secrets.choice(alfabeto) for _ in range(20))
    return tema, clave


def codigo(tema: str, clave: str) -> str:
    return f"{PREFIJO}|{tema}|{clave}"


def leer_codigo(texto: str) -> tuple[str, str] | None:
    partes = texto.strip().split("|")
    if len(partes) == 3 and partes[0] == PREFIJO and partes[1] and partes[2]:
        return partes[1], partes[2]
    return None


class Sincro:
    """Publica y escucha en segundo plano. `al_recibir(msg)` se llama desde otro hilo:
    la interfaz debe pasarlo al hilo principal (lo hace ventana.py con una señal)."""

    def __init__(self, ajustes: dict, guardar):
        self.aj = ajustes
        self.guardar = guardar
        self.al_recibir = None
        self.estado = "apagada"
        self.ultimo = 0
        self._hilo = None
        self._parar = threading.Event()
        self._k = None

    @property
    def cfg(self) -> dict:
        return self.aj["sincro"]

    def lista(self) -> bool:
        return bool(self.cfg["activa"] and self.cfg["tema"] and self.cfg["clave"])

    def iniciar(self):
        self.detener()
        if not self.lista():
            self.estado = "apagada"
            return
        self._k = llave(self.cfg["clave"])
        self.estado = "conectando…"
        self._parar = threading.Event()
        self._hilo = threading.Thread(target=self._escuchar, args=(self._parar,), daemon=True)
        self._hilo.start()

    def detener(self):
        self._parar.set()
        self._hilo = None

    def publicar(self, msg: dict):
        if not self.lista():
            return
        k = self._k or llave(self.cfg["clave"])
        url = f"{self.cfg['servidor'].rstrip('/')}/{self.cfg['tema']}"

        def enviar():
            import requests
            for _ in range(3):
                try:
                    requests.post(url, data=cifrar(msg, k).encode("ascii"), timeout=10)
                    return
                except Exception:
                    time.sleep(3)
        threading.Thread(target=enviar, daemon=True).start()

    def _escuchar(self, parar: threading.Event):
        import requests
        espera = 2
        while not parar.is_set():
            desde = self.cfg.get("ultimo_id") or "12h"
            url = f"{self.cfg['servidor'].rstrip('/')}/{self.cfg['tema']}/json?since={desde}"
            try:
                with requests.get(url, stream=True, timeout=(10, 90)) as r:
                    r.raise_for_status()
                    self.estado = "conectada"
                    espera = 2
                    for linea in r.iter_lines():
                        if parar.is_set():
                            return
                        if not linea:
                            continue
                        ev = json.loads(linea)
                        if ev.get("event") != "message":
                            continue
                        self.cfg["ultimo_id"] = ev.get("id", "")
                        self.guardar()
                        msg = descifrar(ev.get("message", ""), self._k)
                        if msg and self.al_recibir:
                            self.ultimo = int(time.time() * 1000)
                            self.al_recibir(msg)
            except Exception as ex:
                self.estado = f"sin conexión ({type(ex).__name__})"
            parar.wait(espera)
            espera = min(espera * 2, 60)
