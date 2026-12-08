"""Reglas de Umbral (las mismas del celular): qué modo manda, horarios, freno, pases y registro.

Tiempos en milisegundos desde 1970, como en Android, para que la sincronización hable el mismo idioma.
"""
import secrets
import time
from datetime import datetime, timedelta

DIA = 24 * 60 * 60 * 1000


def ahora() -> int:
    return int(time.time() * 1000)


def _dt(ms: int) -> datetime:
    return datetime.fromtimestamp(ms / 1000)


def _ms(d: datetime) -> int:
    return int(d.timestamp() * 1000)


def inicio_dia(ms: int, dias: int = 0) -> int:
    d = _dt(ms).replace(hour=0, minute=0, second=0, microsecond=0) + timedelta(days=dias)
    return _ms(d)


def fin_horario(modo: dict, t: int) -> int | None:
    """Si t cae dentro de un horario del modo, cuándo termina ese bloque.
    Horario: {"dias": [1..7] (1 = lunes), "inicio": min, "fin": min}; si fin < inicio termina al día siguiente."""
    d = _dt(t)
    hoy = d.replace(hour=0, minute=0, second=0, microsecond=0)
    minuto = d.hour * 60 + d.minute
    dia = d.isoweekday()
    ayer = 7 if dia == 1 else dia - 1
    for h in modo.get("horarios", []):
        ini, fin, dias = h["inicio"], h["fin"], set(h["dias"])
        if ini < fin:
            if dia in dias and ini <= minuto < fin:
                return _ms(hoy + timedelta(minutes=fin))
        elif ini > fin:
            if dia in dias and minuto >= ini:
                return _ms(hoy + timedelta(days=1, minutes=fin))
            if ayer in dias and minuto < fin:
                return _ms(hoy + timedelta(minutes=fin))
    return None


def proximo(e: dict, t: int):
    hoy = _dt(t).replace(hour=0, minute=0, second=0, microsecond=0)
    mejor = None
    for k in range(8):
        dia = hoy + timedelta(days=k)
        for m in e["modos"]:
            for h in m.get("horarios", []):
                if dia.isoweekday() not in h["dias"]:
                    continue
                ini = _ms(dia + timedelta(minutes=h["inicio"]))
                if ini > t and (mejor is None or ini < mejor[1]):
                    mejor = (m, ini)
        if mejor:
            return mejor
    return None


def activo(e: dict, t: int | None = None) -> dict | None:
    """{"modo": dict, "manual": bool, "hasta": ms | None} o None."""
    t = ahora() if t is None else t
    man = e.get("manual")
    if man and (man.get("hasta") is None or t < man["hasta"]):
        m = next((x for x in e["modos"] if x["id"] == man["modo"]), None)
        if m:
            return {"modo": m, "manual": True, "hasta": man.get("hasta")}
    for m in e["modos"]:
        fin = fin_horario(m, t)
        if fin is None or e["saltar"].get(m["id"], 0) > t:
            continue
        return {"modo": m, "manual": False, "hasta": fin}
    return None


def duracion(minutos: int) -> str:
    if minutos < 60:
        return f"{minutos} min"
    h, m = divmod(minutos, 60)
    return f"{h} h" if m == 0 else f"{h} h {m} min"


def hora(ms: int) -> str:
    return _dt(ms).strftime("%H:%M")


DIAS = ["L", "M", "X", "J", "V", "S", "D"]


def texto_horario(h: dict) -> str:
    dias = set(h["dias"])
    if len(dias) == 7:
        d = "Todos los días"
    elif dias == {1, 2, 3, 4, 5}:
        d = "Lunes a viernes"
    elif dias == {6, 7}:
        d = "Fines de semana"
    else:
        d = " ".join(DIAS[x - 1] for x in sorted(dias))
    f = lambda x: f"{x // 60:02d}:{x % 60:02d}"
    sig = " (día siguiente)" if h["fin"] < h["inicio"] else ""
    return f"{d} · {f(h['inicio'])}–{f(h['fin'])}{sig}"


class Motor:
    """Cambia el estado y avisa. `al_cambiar()` lo escucha la interfaz; `al_publicar(msg)`, la sincronización."""

    def __init__(self, almacen):
        self.a = almacen
        self.al_cambiar = []
        self.al_publicar = []

    @property
    def e(self):
        return self.a.e

    def _avisar(self):
        self.a.guardar()
        for f in self.al_cambiar:
            f()

    def _publicar(self, msg: dict):
        msg = {"v": 1, "de": self.a.ajustes["dispositivo"], "t": ahora(), **msg}
        for f in self.al_publicar:
            f(msg)

    def activo(self, t=None):
        return activo(self.e, t)

    def tarea_actual(self) -> str:
        a = self.activo()
        return (self.e.get("manual") or {}).get("tarea", "") if a and a["manual"] else ""

    def resumen_para_inicio(self, equipo: str) -> dict:
        """Lo que Inicio muestra en su tarjeta: tiempo de hoy por modo (sin la sesión en curso, que Inicio
        cuenta en vivo), intentos bloqueados, pases y el modo activo."""
        t = ahora()
        ini = inicio_dia(t)
        e = self.e
        sesion = None
        corte = t
        if e["sesion_modo"] and e["sesion_desde"]:
            corte = e["sesion_desde"]
            sesion = {"modo": e["sesion_modo"], "desde": max(e["sesion_desde"], ini)}
        r = self.resumen_dia(ini, inicio_dia(t, 1), corte)
        a = self.activo(t)
        return {
            "tipo": "resumen", "equipo": equipo, "dia": _dt(t).strftime("%Y-%m-%d"),
            "minutos": r["minutos"], "bloqueos": r["bloqueos"], "pases": r["pases"],
            "aTiempo": r["a_tiempo"], "tarde": r["tarde"], "sesion": sesion,
            "activo": {"modo": a["modo"]["id"], "hasta": a["hasta"], "tarea": self.tarea_actual()} if a else None,
            "nombres": {m["id"]: m["nombre"] for m in e["modos"]},
        }

    # ---------- modos ----------
    def activar(self, mid: str, minutos: int | None = None, publicar: bool = True,
                desde: int | None = None, hasta: int | None = None, tarea: str = ""):
        t = ahora()
        desde = desde or t
        if hasta is None and minutos:
            hasta = t + minutos * 60_000
        self.e["manual"] = {"modo": mid, "desde": desde, "hasta": hasta, "tarea": tarea or ""}
        self.e["saltar"].pop(mid, None)
        if tarea:
            self.e["eventos"].append({"t": t, "tipo": "tarea", "modo": mid, "etiqueta": tarea})
        self.revisar(forzar=True)
        if publicar:
            self._publicar({"tipo": "activar", "modo": mid, "desde": desde, "hasta": hasta, "tarea": tarea or ""})

    def salir(self, publicar: bool = True):
        t = ahora()
        a = self.activo(t)
        if not a:
            return
        m = a["modo"]
        self.e["saltar"] = {k: v for k, v in self.e["saltar"].items() if v > t}
        fin = fin_horario(m, t)
        if fin:
            self.e["saltar"][m["id"]] = fin
        if m["bloquea"]:
            self.e["eventos"].append({"t": t, "tipo": "salida", "modo": m["id"]})
        self.e["manual"] = None
        self.revisar(forzar=True)
        if publicar:
            self._publicar({"tipo": "salir", "modo": m["id"]})

    def aplicar_remoto(self, msg: dict) -> str | None:
        """Aplica un mensaje del otro equipo. Devuelve un texto para avisar, o None."""
        if msg.get("de") == self.a.ajustes["dispositivo"]:
            return None
        tipo, mid = msg.get("tipo"), msg.get("modo")
        m = self.a.modo(mid) if mid else None
        if tipo == "activar" and m:
            hasta = msg.get("hasta")
            if hasta is not None and hasta <= ahora():
                return None
            a = self.activo()
            if a and a["modo"]["id"] == mid and a["manual"] and a["hasta"] == hasta:
                return None
            tarea = msg.get("tarea") or ""
            self.activar(mid, publicar=False, desde=msg.get("desde"), hasta=hasta, tarea=tarea)
            return f"{m['nombre']} activado" + (f" para «{tarea}»" if tarea else " desde el otro equipo")
        if tipo == "salir":
            a = self.activo()
            if a and a["modo"]["id"] == mid:
                self.salir(publicar=False)
                return f"Saliste de {a['modo']['nombre']} en el otro equipo"
        return None

    # ---------- pases ----------
    def tiene_pase(self, clave: str, t=None) -> bool:
        t = ahora() if t is None else t
        return any(p["clave"] == clave and p["hasta"] > t for p in self.e["pases"])

    def dar_pase(self, clave: str, etiqueta: str):
        t = ahora()
        hasta = t + self.a.ajustes["minutos_pase"] * 60_000
        a = self.activo(t)
        self.e["pases"] = [p for p in self.e["pases"] if p["clave"] != clave]
        self.e["pases"].append({"clave": clave, "etiqueta": etiqueta, "hasta": hasta, "evento": t})
        self.e["eventos"].append({"t": t, "tipo": "pase", "modo": a["modo"]["id"] if a else "",
                                  "etiqueta": etiqueta, "fin": hasta, "resultado": ""})
        self._avisar()

    def cerrar_pase(self, p: dict, resultado: str):
        self.e["pases"] = [x for x in self.e["pases"] if x is not p and x != p]
        for v in self.e["eventos"]:
            if v["tipo"] == "pase" and v["t"] == p["evento"]:
                v["resultado"] = resultado
        self._avisar()

    def registrar_bloqueo(self, mid: str, etiqueta: str):
        self.e["eventos"].append({"t": ahora(), "tipo": "bloqueo", "modo": mid, "etiqueta": etiqueta})
        self.a.guardar()

    # ---------- registro ----------
    def revisar(self, forzar: bool = False):
        """Anota cambios de modo como sesiones y limpia lo vencido."""
        t = ahora()
        e = self.e
        a = activo(e, t)
        mid = a["modo"]["id"] if a else None
        vencido = bool(e["manual"] and e["manual"].get("hasta") is not None and e["manual"]["hasta"] <= t)
        cambio = mid != e["sesion_modo"]
        if cambio or vencido:
            if cambio and e["sesion_modo"] and e["sesion_desde"]:
                e["eventos"].append({"t": e["sesion_desde"], "tipo": "sesion", "modo": e["sesion_modo"], "fin": t})
            if cambio:
                e["sesion_modo"] = mid
                e["sesion_desde"] = t if mid else 0
            if vencido:
                e["manual"] = None
            limite = t - 120 * DIA
            e["eventos"] = [v for v in e["eventos"] if v["t"] >= limite]
            e["saltar"] = {k: v for k, v in e["saltar"].items() if v > t}
        if cambio or vencido or forzar:
            self._avisar()
        return cambio

    def resumen_dia(self, ini: int, fin: int, t=None) -> dict:
        t = ahora() if t is None else t
        acum = {}

        def sumar(modo, a, b):
            s, f = max(a, ini), min(b, fin)
            if f > s:
                acum[modo] = acum.get(modo, 0) + (f - s)

        for v in self.e["eventos"]:
            if v["tipo"] == "sesion":
                sumar(v["modo"], v["t"], v["fin"])
        if self.e["sesion_modo"] and self.e["sesion_desde"]:
            sumar(self.e["sesion_modo"], self.e["sesion_desde"], t)
        del_dia = [v for v in self.e["eventos"] if ini <= v["t"] < fin]
        bloqueos = {}
        for v in del_dia:
            if v["tipo"] == "bloqueo":
                bloqueos[v["etiqueta"]] = bloqueos.get(v["etiqueta"], 0) + 1
        pases = [v for v in del_dia if v["tipo"] == "pase"]
        return {
            "minutos": {k: v // 60_000 for k, v in acum.items() if v >= 60_000},
            "bloqueos": bloqueos,
            "pases": len(pases),
            "a_tiempo": sum(1 for p in pases if p["resultado"] == "a tiempo"),
            "tarde": sum(1 for p in pases if p["resultado"] == "tarde"),
            "eventos": del_dia,
        }

    def nombre(self, mid: str) -> str:
        m = self.a.modo(mid)
        return m["nombre"] if m else mid


def nuevo_id() -> str:
    return "m" + secrets.token_hex(3)
