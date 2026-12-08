"""Todo lo que habla con Windows: ventana al frente, minimizar y restaurar, disposición de ventanas,
teclas globales, barra de direcciones de los navegadores e inicio con Windows.

Fuera de Windows (pruebas) las funciones no hacen nada.
"""
import ctypes
import ntpath
import os
import sys
import threading
import time

ES_WINDOWS = sys.platform == "win32"

# Navegadores de la familia Firefox (la barra de direcciones se llama «urlbar-input») y de la familia Chrome
FIREFOX = {"firefox.exe", "zen.exe", "floorp.exe", "librewolf.exe", "waterfox.exe", "mullvadbrowser.exe"}
CHROMIUM = {"chrome.exe", "msedge.exe", "brave.exe", "opera.exe", "vivaldi.exe", "thorium.exe", "chromium.exe",
            "arc.exe", "yandex.exe", "browser.exe"}
NAVEGADORES = FIREFOX | CHROMIUM

# Respaldo cuando no se puede leer la dirección: el título de la pestaña («… - YouTube — Zen Browser»)
TITULOS = {
    "youtube.com": ("youtube",), "instagram.com": ("instagram",), "tiktok.com": ("tiktok",),
    "reddit.com": ("reddit",), "facebook.com": ("facebook",), "twitch.tv": ("twitch",),
    "x.com": (" / x", "on x:", "en x:"), "twitter.com": (" / x", "twitter"), "threads.net": ("threads",),
    "discord.com": ("discord",),
}


def dominio_por_titulo(titulo: str) -> str | None:
    t = (titulo or "").lower()
    for sitio, claves in TITULOS.items():
        if any(c in t for c in claves):
            return sitio
    return None

# Lanzadores de juegos y carpetas donde se instalan los juegos
LANZADORES = {
    "steam.exe", "steamwebhelper.exe", "epicgameslauncher.exe", "riotclientservices.exe", "riotclientux.exe",
    "leagueclient.exe", "leagueclientux.exe", "battle.net.exe", "eadesktop.exe", "origin.exe", "upc.exe",
    "ubisoftconnect.exe", "galaxyclient.exe", "playnite.desktopapp.exe", "xboxpcapp.exe",
}
CARPETAS_JUEGOS = (
    "\\steamapps\\common\\", "\\epic games\\", "\\riot games\\", "\\xboxgames\\", "\\gog galaxy\\games\\",
    "\\ea games\\", "\\ubisoft game launcher\\games\\", "\\battle.net\\", "\\blizzard entertainment\\",
)


def es_juego(ruta: str) -> bool:
    r = (ruta or "").lower()
    return ntpath.basename(r) in LANZADORES or any(c in r for c in CARPETAS_JUEGOS)


if ES_WINDOWS:
    from ctypes import wintypes

    user32 = ctypes.WinDLL("user32", use_last_error=True)
    dwmapi = ctypes.WinDLL("dwmapi")

    class RECT(ctypes.Structure):
        _fields_ = [("left", ctypes.c_long), ("top", ctypes.c_long), ("right", ctypes.c_long), ("bottom", ctypes.c_long)]

    class POINT(ctypes.Structure):
        _fields_ = [("x", ctypes.c_long), ("y", ctypes.c_long)]

    class WINDOWPLACEMENT(ctypes.Structure):
        _fields_ = [("length", wintypes.UINT), ("flags", wintypes.UINT), ("showCmd", wintypes.UINT),
                    ("ptMinPosition", POINT), ("ptMaxPosition", POINT), ("rcNormalPosition", RECT)]

    user32.GetForegroundWindow.restype = wintypes.HWND
    user32.GetWindowThreadProcessId.argtypes = [wintypes.HWND, ctypes.POINTER(wintypes.DWORD)]
    user32.GetWindowTextLengthW.argtypes = [wintypes.HWND]
    user32.GetWindowTextW.argtypes = [wintypes.HWND, wintypes.LPWSTR, ctypes.c_int]
    user32.IsWindowVisible.argtypes = [wintypes.HWND]
    user32.IsIconic.argtypes = [wintypes.HWND]
    user32.ShowWindow.argtypes = [wintypes.HWND, ctypes.c_int]
    user32.SetForegroundWindow.argtypes = [wintypes.HWND]
    user32.GetWindow.argtypes = [wintypes.HWND, wintypes.UINT]
    user32.GetWindow.restype = wintypes.HWND
    user32.GetWindowLongW.argtypes = [wintypes.HWND, ctypes.c_int]
    user32.GetWindowPlacement.argtypes = [wintypes.HWND, ctypes.POINTER(WINDOWPLACEMENT)]
    user32.SetWindowPlacement.argtypes = [wintypes.HWND, ctypes.POINTER(WINDOWPLACEMENT)]
    user32.GetWindowRect.argtypes = [wintypes.HWND, ctypes.POINTER(RECT)]
    EnumProc = ctypes.WINFUNCTYPE(wintypes.BOOL, wintypes.HWND, wintypes.LPARAM)


def ventana_delante() -> int:
    return int(user32.GetForegroundWindow() or 0) if ES_WINDOWS else 0


def pid_de(hwnd: int) -> int:
    if not ES_WINDOWS or not hwnd:
        return 0
    pid = wintypes.DWORD()
    user32.GetWindowThreadProcessId(hwnd, ctypes.byref(pid))
    return pid.value


_exes: dict[int, str] = {}


def exe_de(pid: int) -> str:
    """Ruta completa del programa del proceso (con caché)."""
    if not pid:
        return ""
    r = _exes.get(pid)
    if r is None:
        try:
            import psutil
            r = psutil.Process(pid).exe()
        except Exception:
            r = ""
        if len(_exes) > 500:
            _exes.clear()
        _exes[pid] = r
    return r


def titulo(hwnd: int) -> str:
    if not ES_WINDOWS:
        return ""
    n = user32.GetWindowTextLengthW(hwnd)
    b = ctypes.create_unicode_buffer(n + 1)
    user32.GetWindowTextW(hwnd, b, n + 1)
    return b.value


def rect(hwnd: int) -> tuple[int, int, int, int] | None:
    if not ES_WINDOWS:
        return None
    r = RECT()
    if not user32.GetWindowRect(hwnd, ctypes.byref(r)):
        return None
    return r.left, r.top, r.right, r.bottom


def minimizar(hwnd: int):
    if ES_WINDOWS and hwnd:
        user32.ShowWindow(hwnd, 6)  # SW_MINIMIZE


def restaurar(hwnd: int):
    if ES_WINDOWS and hwnd:
        if user32.IsIconic(hwnd):
            user32.ShowWindow(hwnd, 9)  # SW_RESTORE
        user32.SetForegroundWindow(hwnd)


def _oculta(hwnd) -> bool:
    """Ventanas «fantasma» de Windows 10/11 (apps de la tienda suspendidas)."""
    v = ctypes.c_int(0)
    dwmapi.DwmGetWindowAttribute(wintypes.HWND(hwnd), 14, ctypes.byref(v), ctypes.sizeof(v))  # DWMWA_CLOAKED
    return v.value != 0


def ventanas() -> list[dict]:
    """Ventanas principales visibles: {hwnd, pid, exe, titulo}."""
    if not ES_WINDOWS:
        return []
    yo = os.getpid()
    lista = []

    def cada(hwnd, _):
        if not user32.IsWindowVisible(hwnd) or user32.GetWindow(hwnd, 4):  # GW_OWNER
            return True
        if user32.GetWindowLongW(hwnd, -20) & 0x80:  # WS_EX_TOOLWINDOW
            return True
        t = titulo(hwnd)
        if not t or _oculta(hwnd):
            return True
        pid = pid_de(hwnd)
        if pid == yo:
            return True
        exe = exe_de(pid)
        if not exe or ntpath.basename(exe).lower() in ("applicationframehost.exe", "textinputhost.exe", "shellexperiencehost.exe"):
            return True
        lista.append({"hwnd": int(hwnd), "pid": pid, "exe": exe, "titulo": t})
        return True

    user32.EnumWindows(EnumProc(cada), 0)
    return lista


def ubicacion(hwnd: int) -> dict | None:
    if not ES_WINDOWS:
        return None
    wp = WINDOWPLACEMENT()
    wp.length = ctypes.sizeof(WINDOWPLACEMENT)
    if not user32.GetWindowPlacement(hwnd, ctypes.byref(wp)):
        return None
    r = wp.rcNormalPosition
    estado = {3: "max", 2: "min"}.get(wp.showCmd, "normal")
    return {"x": r.left, "y": r.top, "w": r.right - r.left, "h": r.bottom - r.top, "estado": estado}


def ubicar(hwnd: int, u: dict):
    if not ES_WINDOWS:
        return
    wp = WINDOWPLACEMENT()
    wp.length = ctypes.sizeof(WINDOWPLACEMENT)
    user32.GetWindowPlacement(hwnd, ctypes.byref(wp))
    wp.rcNormalPosition = RECT(u["x"], u["y"], u["x"] + u["w"], u["y"] + u["h"])
    wp.showCmd = {"max": 3, "min": 2}.get(u.get("estado"), 1)
    user32.SetWindowPlacement(hwnd, ctypes.byref(wp))


# ---------------- Teclas globales ----------------

_MODS = {"ctrl": 0x2, "alt": 0x1, "shift": 0x4, "meta": 0x8, "win": 0x8}


def leer_tecla(texto: str) -> tuple[int, int] | None:
    """'Ctrl+Alt+E' → (modificadores, código de tecla virtual)."""
    if not texto:
        return None
    partes = [p.strip().lower() for p in texto.split("+") if p.strip()]
    if not partes:
        return None
    mods = 0
    for p in partes[:-1]:
        if p not in _MODS:
            return None
        mods |= _MODS[p]
    t = partes[-1]
    if len(t) == 1 and t.isalnum():
        vk = ord(t.upper())
    elif t.startswith("f") and t[1:].isdigit() and 1 <= int(t[1:]) <= 24:
        vk = 0x6F + int(t[1:])
    else:
        return None
    return mods, vk


class Teclas:
    """Registra teclas globales con RegisterHotKey en un hilo propio (sin permisos de administrador)."""

    def __init__(self, al_pulsar):
        self.al_pulsar = al_pulsar  # se llama con la etiqueta de la tecla, desde otro hilo
        self._hilo = None
        self._tid = 0
        self.fallidas: list[str] = []

    def registrar(self, teclas: dict[str, str]):
        """teclas: etiqueta → 'Ctrl+Alt+E'."""
        self.detener()
        if not ES_WINDOWS:
            return
        listo = threading.Event()
        self.fallidas = []

        def bucle():
            kernel32 = ctypes.WinDLL("kernel32")
            self._tid = kernel32.GetCurrentThreadId()
            ids = {}
            for i, (etq, texto) in enumerate(teclas.items(), start=1):
                k = leer_tecla(texto)
                if k and user32.RegisterHotKey(None, i, k[0] | 0x4000, k[1]):  # MOD_NOREPEAT
                    ids[i] = etq
                elif texto:
                    self.fallidas.append(texto)
            listo.set()
            msg = wintypes.MSG()
            while user32.GetMessageW(ctypes.byref(msg), None, 0, 0) > 0:
                if msg.message == 0x0312 and msg.wParam in ids:  # WM_HOTKEY
                    self.al_pulsar(ids[msg.wParam])
            for i in ids:
                user32.UnregisterHotKey(None, i)

        self._hilo = threading.Thread(target=bucle, daemon=True)
        self._hilo.start()
        listo.wait(2)

    def detener(self):
        if ES_WINDOWS and self._hilo and self._tid:
            user32.PostThreadMessageW(self._tid, 0x0012, 0, 0)  # WM_QUIT
            self._hilo.join(2)
        self._hilo = None
        self._tid = 0


# ---------------- Barra de direcciones ----------------

class LectorWeb:
    """Lee la dirección de la pestaña activa con UI Automation. Úsalo siempre desde el mismo hilo."""

    def __init__(self):
        self._listo = False
        self._auto = None

    def _iniciar(self):
        if self._listo:
            return
        self._listo = True
        try:
            import uiautomation as auto
            auto.SetGlobalSearchTimeout(0.5)
            self._init = auto.UIAutomationInitializerInThread(debug=False)
            self._auto = auto
        except Exception:
            self._auto = None

    def leer(self, hwnd: int, exe: str) -> str | None:
        if not ES_WINDOWS:
            return None
        self._iniciar()
        auto = self._auto
        if not auto:
            return None
        try:
            ven = auto.ControlFromHandle(hwnd)
            if exe in FIREFOX:
                c = ven.EditControl(AutomationId="urlbar-input", searchDepth=25)
            else:
                barra = ven.ToolBarControl(searchDepth=12)
                c = barra.EditControl(searchDepth=8) if barra.Exists(0.3, 0.1) else ven.EditControl(searchDepth=14)
            if not c.Exists(0.3, 0.1):
                return None
            if c.HasKeyboardFocus:
                return None  # estás escribiendo
            return c.GetValuePattern().Value
        except Exception:
            return None


def dominio_de(texto: str | None) -> str | None:
    """'https://m.YouTube.com/watch?v=…' → 'youtube.com' (igual que en el celular)."""
    if not texto:
        return None
    s = texto.strip().lower()
    if not s or " " in s:
        return None
    for p in ("https://", "http://"):
        if s.startswith(p):
            s = s[len(p):]
    for i, ch in enumerate(s):
        if ch in "/?#:":
            s = s[:i]
            break
    for p in ("www.", "m.", "mobile."):
        if s.startswith(p):
            s = s[len(p):]
    return s if "." in s and not s.startswith(".") and not s.endswith(".") else None


def coincide(host: str, sitio: str) -> bool:
    return host == sitio or host.endswith("." + sitio)


# ---------------- Inicio con Windows ----------------

_RUN = r"Software\Microsoft\Windows\CurrentVersion\Run"


def comando_inicio() -> str:
    pyw = os.path.join(os.path.dirname(sys.executable), "pythonw.exe")
    script = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "Umbral.pyw")
    return f'"{pyw}" "{script}" --bandeja'


def inicio_con_windows() -> bool:
    if not ES_WINDOWS:
        return False
    import winreg
    try:
        with winreg.OpenKey(winreg.HKEY_CURRENT_USER, _RUN) as k:
            winreg.QueryValueEx(k, "Umbral")
            return True
    except OSError:
        return False


def poner_inicio(activo: bool):
    if not ES_WINDOWS:
        return
    import winreg
    with winreg.OpenKey(winreg.HKEY_CURRENT_USER, _RUN, 0, winreg.KEY_SET_VALUE) as k:
        if activo:
            winreg.SetValueEx(k, "Umbral", 0, winreg.REG_SZ, comando_inicio())
        else:
            try:
                winreg.DeleteValue(k, "Umbral")
            except OSError:
                pass


def lanzar(exe: str):
    try:
        import subprocess
        subprocess.Popen([exe], cwd=os.path.dirname(exe), close_fds=True)
        return True
    except Exception:
        return False


def esperar(segundos: float):
    time.sleep(segundos)
