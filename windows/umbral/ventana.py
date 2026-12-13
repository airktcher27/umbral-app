"""Umbral para Windows: bandeja, ventana principal (Hoy, Modos, Registro, Ajustes) y vigilancia del programa al frente."""
import ntpath
import os
import sys
import threading
import time

from PySide6.QtCore import QObject, QPointF, QRectF, Qt, QTimer, Signal
from PySide6.QtGui import QAction, QColor, QIcon, QKeySequence, QPainter, QPainterPath, QPen, QPixmap
from PySide6.QtNetwork import QLocalServer, QLocalSocket
from PySide6.QtWidgets import (QApplication, QCheckBox, QComboBox, QDialog, QDialogButtonBox, QFileDialog,
                               QFrame, QGridLayout, QHBoxLayout, QInputDialog, QKeySequenceEdit, QLabel,
                               QLineEdit, QListWidget, QMainWindow, QMenu, QMessageBox, QPushButton,
                               QScrollArea, QStackedWidget, QSystemTrayIcon, QTimeEdit, QVBoxLayout, QWidget)

from . import VERSION, capa, movimiento, sincro, tema, win
from .datos import Almacen
from .motor import (DIAS, Motor, ahora, duracion, hora, inicio_dia, nuevo_id, proximo, texto_horario)

NOMBRE_SERVIDOR = "UmbralMateo"
DURACIONES = [("30 min", 30), ("1 h", 60), ("2 h", 120), ("Sin límite", None)]


# ---------------- utilidades de interfaz ----------------

def limpiar(lay):
    while lay.count():
        it = lay.takeAt(0)
        if it.widget():
            it.widget().hide()
            it.widget().deleteLater()
        elif it.layout():
            limpiar(it.layout())


def tarjeta(nombre="tarjeta") -> tuple[QFrame, QVBoxLayout]:
    f = QFrame()
    f.setObjectName(nombre)
    v = QVBoxLayout(f)
    v.setContentsMargins(22, 18, 22, 18)
    v.setSpacing(8)
    return f, v


def etiqueta(texto: str) -> QLabel:
    l = QLabel(texto.upper())
    l.setObjectName("etiqueta")
    return l


def sub(texto: str) -> QLabel:
    l = QLabel(texto)
    l.setObjectName("sub")
    l.setWordWrap(True)
    return l


def icono(color: str, fondo: str | None = None) -> QIcon:
    """El umbral (un arco sobre una línea), como el ícono del celular."""
    px = QPixmap(64, 64)
    px.fill(Qt.transparent)
    p = QPainter(px)
    p.setRenderHint(QPainter.Antialiasing)
    if fondo:
        p.setBrush(QColor(fondo))
        p.setPen(Qt.NoPen)
        p.drawRoundedRect(QRectF(2, 2, 60, 60), 16, 16)
    pen = QPen(QColor(color), 5.5)
    pen.setCapStyle(Qt.RoundCap)
    p.setPen(pen)
    p.setBrush(Qt.NoBrush)
    arco = QPainterPath()
    arco.moveTo(20, 50)
    arco.lineTo(20, 32)
    arco.arcTo(QRectF(20, 20, 24, 24), 180, -180)
    arco.lineTo(44, 50)
    p.drawPath(arco)
    p.drawLine(QPointF(13, 50), QPointF(51, 50))
    p.setBrush(QColor(color))
    p.setPen(Qt.NoPen)
    p.drawEllipse(QPointF(32, 40), 3.2, 3.2)
    p.end()
    return QIcon(px)


def qr(texto: str, lado: int = 200) -> QPixmap:
    import qrcode
    q = qrcode.QRCode(border=2, error_correction=qrcode.constants.ERROR_CORRECT_M)
    q.add_data(texto)
    q.make(fit=True)
    m = q.get_matrix()
    n = len(m)
    px = QPixmap(lado, lado)
    px.fill(Qt.white)
    p = QPainter(px)
    c = lado / n
    for y, fila in enumerate(m):
        for x, v in enumerate(fila):
            if v:
                p.fillRect(QRectF(x * c, y * c, c + 0.5, c + 0.5), Qt.black)
    p.end()
    return px


_DIAS = ["lunes", "martes", "miércoles", "jueves", "viernes", "sábado", "domingo"]


def dia_corto(ms: int) -> str:
    from datetime import datetime
    d = datetime.fromtimestamp(ms / 1000)
    return f"{_DIAS[d.weekday()]} {d.day}"


class VentanaPrincipal(QMainWindow):
    """Cerrar la ventana la esconde en la bandeja."""

    def __init__(self, al_cerrar):
        super().__init__()
        self._al_cerrar = al_cerrar

    def closeEvent(self, ev):
        ev.ignore()
        self._al_cerrar()


def etiqueta_programa(exe: str) -> str:
    r = exe.replace("/", "\\")
    low = r.lower()
    if "\\steamapps\\common\\" in low:
        i = low.index("\\steamapps\\common\\") + len("\\steamapps\\common\\")
        return r[i:].split("\\")[0]
    base = ntpath.splitext(ntpath.basename(r))[0]
    nombres = {"steam": "Steam", "steamwebhelper": "Steam", "discord": "Discord", "epicgameslauncher": "Epic Games",
               "riotclientservices": "Riot Client", "riotclientux": "Riot Client", "leagueclient": "League of Legends",
               "leagueclientux": "League of Legends", "battle.net": "Battle.net", "eadesktop": "EA app"}
    return nombres.get(base.lower(), base[:1].upper() + base[1:])


# ---------------- puente entre hilos ----------------

class Puente(QObject):
    foco = Signal(int, int, str, str)   # hwnd, pid, exe, dominio
    recibido = Signal(dict)
    tecla = Signal(str)
    mostrar = Signal()


class Vigia(threading.Thread):
    """Mira cada 0,4 s qué programa está al frente y, si es un navegador, qué dominio muestra."""

    def __init__(self, puente: Puente):
        super().__init__(daemon=True)
        self.p = puente
        self.lector = win.LectorWeb()
        self.parar = threading.Event()
        self.por_titulo = False

    def run(self):
        ultimo = None
        ultima_web = 0.0
        ultimo_envio = 0.0
        dominio = ""
        while not self.parar.wait(0.4):
            try:
                hwnd = win.ventana_delante()
                pid = win.pid_de(hwnd)
                exe = win.exe_de(pid)
                base = ntpath.basename(exe).lower()
                t = time.monotonic()
                if (hwnd, exe) != (ultimo[0], ultimo[2]) if ultimo else True:
                    dominio = ""
                if base in win.NAVEGADORES and (t - ultima_web > 1.0 or not ultimo or ultimo[0] != hwnd):
                    ultima_web = t
                    d = win.dominio_de(self.lector.leer(hwnd, base))
                    self.por_titulo = False
                    if not d:
                        # Si no se pudo leer la barra de direcciones, el título de la pestaña
                        d = win.dominio_por_titulo(win.titulo(hwnd))
                        self.por_titulo = bool(d)
                    dominio = d or ""
                actual = (hwnd, pid, exe, dominio)
                if actual != ultimo or t - ultimo_envio > 2:
                    ultimo, ultimo_envio = actual, t
                    self.p.foco.emit(hwnd, pid, exe, dominio)
            except Exception:
                pass


# ---------------- diálogos ----------------

class DialogoSuave(QDialog):
    """Diálogo que aparece con un fundido corto (si Movimiento lo permite)."""

    def showEvent(self, e):
        super().showEvent(e)
        movimiento.aparecer(self)


class DialogoHorario(DialogoSuave):
    def __init__(self, padre):
        super().__init__(padre)
        self.setWindowTitle("Nuevo horario")
        v = QVBoxLayout(self)
        v.addWidget(QLabel("Días"))
        fila = QHBoxLayout()
        self.dias = []
        for i, d in enumerate(DIAS, start=1):
            c = QCheckBox(d)
            c.setChecked(i <= 5)
            self.dias.append(c)
            fila.addWidget(c)
        v.addLayout(fila)
        g = QGridLayout()
        self.ini = QTimeEdit()
        self.fin = QTimeEdit()
        for w, (h, m) in ((self.ini, (8, 0)), (self.fin, (12, 0))):
            w.setDisplayFormat("HH:mm")
            from PySide6.QtCore import QTime
            w.setTime(QTime(h, m))
        g.addWidget(QLabel("Desde"), 0, 0)
        g.addWidget(self.ini, 0, 1)
        g.addWidget(QLabel("Hasta"), 1, 0)
        g.addWidget(self.fin, 1, 1)
        v.addLayout(g)
        v.addWidget(sub("Si «hasta» es antes que «desde», termina al día siguiente."))
        b = QDialogButtonBox(QDialogButtonBox.Ok | QDialogButtonBox.Cancel)
        b.accepted.connect(self.accept)
        b.rejected.connect(self.reject)
        v.addWidget(b)

    def valor(self) -> dict | None:
        dias = [i for i, c in enumerate(self.dias, start=1) if c.isChecked()]
        ini = self.ini.time().hour() * 60 + self.ini.time().minute()
        fin = self.fin.time().hour() * 60 + self.fin.time().minute()
        return {"dias": dias, "inicio": ini, "fin": fin} if dias and ini != fin else None


class DialogoModo(DialogoSuave):
    def __init__(self, padre, modo: dict | None, puede_eliminar: bool):
        super().__init__(padre)
        self.setWindowTitle("Editar modo" if modo else "Nuevo modo")
        self.setMinimumSize(620, 720)
        self.eliminar = False
        m = dict(modo or {"id": nuevo_id(), "nombre": "", "bloquea": True, "programas": [], "juegos": False,
                          "sitios": [], "horarios": [], "ventanas": [], "tecla": ""})
        self.m = m
        area = QScrollArea()
        area.setWidgetResizable(True)
        cuerpo = QWidget()
        v = QVBoxLayout(cuerpo)
        v.setSpacing(10)
        area.setWidget(cuerpo)
        raiz = QVBoxLayout(self)
        raiz.addWidget(area)

        v.addWidget(etiqueta("Nombre"))
        self.nombre = QLineEdit(m["nombre"])
        v.addWidget(self.nombre)
        self.bloquea = QCheckBox("Bloquea programas y sitios")
        self.bloquea.setChecked(m["bloquea"])
        v.addWidget(self.bloquea)
        self.juegos = QCheckBox("Bloquear juegos y lanzadores (Steam, Epic, Riot, Battle.net, EA, Ubisoft, GOG, Xbox)")
        self.juegos.setChecked(m["juegos"])
        v.addWidget(self.juegos)

        v.addWidget(etiqueta("Programas bloqueados"))
        self.programas = QListWidget()
        self.programas.addItems(m["programas"])
        self.programas.setMaximumHeight(130)
        v.addWidget(self.programas)
        fila = QHBoxLayout()
        for texto, fn in (("Agregar programa abierto…", self._abierto), ("Agregar .exe…", self._exe),
                          ("Quitar", lambda: self._quitar(self.programas))):
            b = QPushButton(texto)
            b.clicked.connect(fn)
            fila.addWidget(b)
        v.addLayout(fila)

        v.addWidget(etiqueta("Sitios bloqueados"))
        v.addWidget(sub("En Chrome, Edge, Brave, Firefox, Opera y Vivaldi. Un dominio incluye sus subdominios."))
        self.sitios = QListWidget()
        self.sitios.addItems(m["sitios"])
        self.sitios.setMaximumHeight(150)
        v.addWidget(self.sitios)
        fila = QHBoxLayout()
        self.nuevo_sitio = QLineEdit()
        self.nuevo_sitio.setPlaceholderText("p. ej. youtube.com")
        self.nuevo_sitio.returnPressed.connect(self._sitio)
        b1 = QPushButton("Agregar")
        b1.clicked.connect(self._sitio)
        b2 = QPushButton("Quitar")
        b2.clicked.connect(lambda: self._quitar(self.sitios))
        fila.addWidget(self.nuevo_sitio, 1)
        fila.addWidget(b1)
        fila.addWidget(b2)
        v.addLayout(fila)

        v.addWidget(etiqueta("Horarios"))
        v.addWidget(sub("En estos horarios el modo se activa solo."))
        self.horarios = list(m["horarios"])
        self.lista_h = QListWidget()
        self.lista_h.setMaximumHeight(110)
        v.addWidget(self.lista_h)
        fila = QHBoxLayout()
        b1 = QPushButton("Agregar horario…")
        b1.clicked.connect(self._horario)
        b2 = QPushButton("Quitar")
        b2.clicked.connect(self._quitar_h)
        fila.addWidget(b1)
        fila.addWidget(b2)
        fila.addStretch()
        v.addLayout(fila)
        self._pintar_h()

        v.addWidget(etiqueta("Ventanas"))
        self.ventanas = list(m["ventanas"])
        self.txt_ventanas = sub("")
        v.addWidget(self.txt_ventanas)
        fila = QHBoxLayout()
        for texto, fn in (("Guardar disposición actual", self._guardar_v), ("Probar", self._probar_v),
                          ("Borrar", self._borrar_v)):
            b = QPushButton(texto)
            b.clicked.connect(fn)
            fila.addWidget(b)
        fila.addStretch()
        v.addLayout(fila)
        self._pintar_v()

        v.addWidget(etiqueta("Tecla"))
        self.tecla = QKeySequenceEdit(QKeySequence(m.get("tecla", "")))
        try:
            self.tecla.setMaximumSequenceLength(1)
        except AttributeError:
            pass
        v.addWidget(self.tecla)
        v.addWidget(sub("Ctrl, Alt, Shift o Win + una letra, número o F1–F12."))
        v.addStretch()

        botones = QHBoxLayout()
        if modo and puede_eliminar:
            be = QPushButton("Eliminar")
            be.setObjectName("peligro")
            be.clicked.connect(self._eliminar)
            botones.addWidget(be)
        botones.addStretch()
        bc = QPushButton("Cancelar")
        bc.clicked.connect(self.reject)
        bg = QPushButton("Guardar")
        bg.setObjectName("primario")
        bg.clicked.connect(self._guardar)
        botones.addWidget(bc)
        botones.addWidget(bg)
        raiz.addLayout(botones)

    def _abierto(self):
        nombres = sorted({ntpath.basename(w["exe"]).lower() for w in win.ventanas()})
        if not nombres:
            QMessageBox.information(self, "Umbral", "No encontré programas abiertos.")
            return
        n, ok = QInputDialog.getItem(self, "Agregar programa", "Programa abierto:", nombres, 0, False)
        if ok and n and not self.programas.findItems(n, Qt.MatchExactly):
            self.programas.addItem(n)

    def _exe(self):
        ruta, _ = QFileDialog.getOpenFileName(self, "Elegir programa", "C:\\", "Programas (*.exe)")
        if ruta:
            n = ntpath.basename(ruta).lower()
            if not self.programas.findItems(n, Qt.MatchExactly):
                self.programas.addItem(n)

    def _quitar(self, lista):
        for it in lista.selectedItems():
            lista.takeItem(lista.row(it))

    def _sitio(self):
        d = win.dominio_de(self.nuevo_sitio.text())
        if d and not self.sitios.findItems(d, Qt.MatchExactly):
            self.sitios.addItem(d)
        self.nuevo_sitio.clear()

    def _pintar_h(self):
        self.lista_h.clear()
        self.lista_h.addItems([texto_horario(h) for h in self.horarios])

    def _horario(self):
        d = DialogoHorario(self)
        if d.exec() == QDialog.Accepted and d.valor():
            self.horarios.append(d.valor())
            self._pintar_h()

    def _quitar_h(self):
        r = self.lista_h.currentRow()
        if r >= 0:
            self.horarios.pop(r)
            self._pintar_h()

    def _pintar_v(self):
        if not self.ventanas:
            self.txt_ventanas.setText("Sin disposición guardada. Acomoda tus ventanas como te gusta para este modo y toca «Guardar disposición actual».")
        else:
            nombres = ", ".join(sorted({etiqueta_programa(x["exe"]) for x in self.ventanas}))
            self.txt_ventanas.setText(f"{len(self.ventanas)} ventanas: {nombres}. Al activar el modo, Umbral abre lo que falte y las pone en su sitio.")

    def _guardar_v(self):
        lista = []
        for w in win.ventanas():
            u = win.ubicacion(w["hwnd"])
            if u and u["estado"] != "min":
                lista.append({"exe": w["exe"], **u})
        self.ventanas = lista
        self._pintar_v()

    def _probar_v(self):
        Ordenador.ordenar(self.ventanas)

    def _borrar_v(self):
        self.ventanas = []
        self._pintar_v()

    def _eliminar(self):
        if QMessageBox.question(self, "Umbral", f"¿Eliminar {self.m['nombre']}?") == QMessageBox.Yes:
            self.eliminar = True
            self.accept()

    def _guardar(self):
        if not self.nombre.text().strip():
            QMessageBox.information(self, "Umbral", "Ponle un nombre al modo.")
            return
        self.m.update({
            "nombre": self.nombre.text().strip(),
            "bloquea": self.bloquea.isChecked(),
            "juegos": self.juegos.isChecked(),
            "programas": [self.programas.item(i).text() for i in range(self.programas.count())],
            "sitios": [self.sitios.item(i).text() for i in range(self.sitios.count())],
            "horarios": self.horarios,
            "ventanas": self.ventanas,
            "tecla": self.tecla.keySequence().toString(QKeySequence.PortableText),
        })
        self.accept()


class Ordenador:
    """Pone las ventanas de un modo en su sitio y abre los programas que falten."""
    _pendientes: list = []
    _reloj: QTimer | None = None
    _intentos = 0

    @classmethod
    def ordenar(cls, lista: list[dict]):
        if not lista:
            return
        usadas = set()
        faltan = []
        abiertas = win.ventanas()
        for u in lista:
            w = next((x for x in abiertas if x["exe"].lower() == u["exe"].lower() and x["hwnd"] not in usadas), None)
            if w:
                usadas.add(w["hwnd"])
                win.ubicar(w["hwnd"], u)
            else:
                faltan.append(u)
        lanzados = set()
        for u in faltan:
            if u["exe"].lower() not in lanzados and os.path.exists(u["exe"]):
                win.lanzar(u["exe"])
                lanzados.add(u["exe"].lower())
        cls._pendientes = faltan
        cls._intentos = 0
        if faltan:
            if cls._reloj is None:
                cls._reloj = QTimer()
                cls._reloj.timeout.connect(cls._reintentar)
            cls._reloj.start(1000)

    @classmethod
    def _reintentar(cls):
        cls._intentos += 1
        abiertas = win.ventanas()
        quedan = []
        for u in cls._pendientes:
            w = next((x for x in abiertas if x["exe"].lower() == u["exe"].lower()), None)
            if w:
                win.ubicar(w["hwnd"], u)
            else:
                quedan.append(u)
        cls._pendientes = quedan
        if not quedan or cls._intentos > 15:
            cls._reloj.stop()


# ---------------- páginas ----------------

class Pagina(QWidget):
    def __init__(self, app, titulo: str):
        super().__init__()
        self.app = app
        area = QScrollArea()
        area.setWidgetResizable(True)
        cuerpo = QWidget()
        self.v = QVBoxLayout(cuerpo)
        self.v.setContentsMargins(34, 28, 34, 28)
        self.v.setSpacing(16)
        area.setWidget(cuerpo)
        raiz = QVBoxLayout(self)
        raiz.setContentsMargins(0, 0, 0, 0)
        raiz.addWidget(area)
        self.titulo = QLabel(titulo)
        self.titulo.setObjectName("titulo")
        self.subt = sub("")
        self.v.addWidget(self.titulo)
        self.v.addWidget(self.subt)
        self.contenido = QVBoxLayout()
        self.contenido.setSpacing(16)
        self.v.addLayout(self.contenido)
        self.v.addStretch()

    def refrescar(self):
        pass


class PaginaHoy(Pagina):
    def __init__(self, app):
        super().__init__(app, "Umbral")
        self.duracion = 60

    def refrescar(self):
        a = self.app
        t = ahora()
        from datetime import datetime
        dias = ["lunes", "martes", "miércoles", "jueves", "viernes", "sábado", "domingo"]
        meses = ["enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre",
                 "octubre", "noviembre", "diciembre"]
        d = datetime.now()
        self.subt.setText(f"{dias[d.weekday()]} {d.day} de {meses[d.month - 1]}")
        limpiar(self.contenido)
        act = a.motor.activo(t)
        f, v = tarjeta("destacada")
        if act:
            m = act["modo"]
            v.addWidget(etiqueta("Modo activo · bloqueo" if m["bloquea"] else "Modo activo"))
            n = QLabel(m["nombre"])
            n.setObjectName("cifra")
            v.addWidget(n)
            e = a.motor.e
            llevas = (t - e["sesion_desde"]) // 60_000 if e["sesion_modo"] == m["id"] and e["sesion_desde"] else 0
            if act["hasta"] is None:
                hasta = "sin límite"
            elif act["manual"]:
                hasta = f"hasta las {hora(act['hasta'])}"
            else:
                hasta = f"por horario hasta las {hora(act['hasta'])}"
            v.addWidget(QLabel(f"Llevas {duracion(llevas)} · {hasta}"))
            if a.motor.tarea_actual():
                v.addWidget(QLabel(f"Para: {a.motor.tarea_actual()}"))
            fila = QHBoxLayout()
            for otro in a.motor.e["modos"]:
                if otro["id"] != m["id"]:
                    b = QPushButton(f"Cambiar a {otro['nombre']}")
                    b.clicked.connect(lambda _=False, mid=otro["id"]: a.cambiar_a(mid, self.duracion))
                    fila.addWidget(b)
            fila.addStretch()
            bs = QPushButton(f"Salir de {m['nombre']}")
            bs.clicked.connect(a.pedir_salir)
            fila.addWidget(bs)
            v.addLayout(fila)
        else:
            v.addWidget(etiqueta("Sin modo activo"))
            n = QLabel("¿Qué toca ahora?")
            n.setObjectName("cifra")
            v.addWidget(n)
            fila = QHBoxLayout()
            fila.addWidget(QLabel("Duración"))
            combo = QComboBox()
            for texto, mins in DURACIONES:
                combo.addItem(texto, mins)
            combo.setCurrentIndex(next((i for i, (_, x) in enumerate(DURACIONES) if x == self.duracion), 1))
            combo.currentIndexChanged.connect(lambda i: setattr(self, "duracion", DURACIONES[i][1]))
            fila.addWidget(combo)
            fila.addStretch()
            v.addLayout(fila)
            fila = QHBoxLayout()
            for m in a.motor.e["modos"]:
                b = QPushButton(f"Empezar {m['nombre']}" + (f"   ({m['tecla']})" if m.get("tecla") else ""))
                b.setObjectName("primario")
                b.clicked.connect(lambda _=False, mid=m["id"]: a.cambiar_a(mid, self.duracion))
                fila.addWidget(b)
            fila.addStretch()
            v.addLayout(fila)
        self.contenido.addWidget(f)

        p = proximo(a.motor.e, t)
        if p:
            f, v = tarjeta()
            v.addWidget(etiqueta("Próximo horario"))
            cuando = "hoy" if inicio_dia(p[1]) == inicio_dia(t) else dia_corto(p[1])
            v.addWidget(QLabel(f"{p[0]['nombre']} · {cuando} a las {hora(p[1])}"))
            self.contenido.addWidget(f)

        r = a.motor.resumen_dia(inicio_dia(t), inicio_dia(t, 1), t)
        f, v = tarjeta()
        v.addWidget(etiqueta("Hoy"))
        if not r["minutos"] and not r["bloqueos"] and not r["pases"]:
            v.addWidget(sub("Todavía nada. Cuando uses un modo, aquí verás cuánto tiempo llevas."))
        for mid, mins in r["minutos"].items():
            v.addWidget(QLabel(f"{a.motor.nombre(mid)}:  {duracion(mins)}"))
        if r["bloqueos"]:
            v.addWidget(QLabel(f"Intentos bloqueados:  {sum(r['bloqueos'].values())}"))
            v.addWidget(sub(" · ".join(f"{k} ×{n}" for k, n in sorted(r["bloqueos"].items(), key=lambda x: -x[1]))))
        if r["pases"]:
            curso = r["pases"] - r["a_tiempo"] - r["tarde"]
            v.addWidget(QLabel(f"Pases:  {r['pases']}"))
            v.addWidget(sub(f"{r['a_tiempo']} a tiempo · {r['tarde']} tarde" + (f" · {curso} en curso" if curso else "")))
        self.contenido.addWidget(f)

        f, v = tarjeta()
        v.addWidget(etiqueta("Celular"))
        v.addWidget(sub(a.texto_sincro()))
        self.contenido.addWidget(f)


class PaginaModos(Pagina):
    def __init__(self, app):
        super().__init__(app, "Modos")
        self.subt.setText("Qué bloquea cada uno, sus horarios, su tecla y sus ventanas.")

    def refrescar(self):
        a = self.app
        limpiar(self.contenido)
        act = a.motor.activo()
        for m in a.motor.e["modos"]:
            f, v = tarjeta()
            fila = QHBoxLayout()
            n = QLabel(m["nombre"] + ("   · activo" if act and act["modo"]["id"] == m["id"] else ""))
            n.setStyleSheet("font-size: 13pt; font-weight: 600; background: transparent;")
            fila.addWidget(n, 1)
            b = QPushButton("Editar")
            b.clicked.connect(lambda _=False, mid=m["id"]: a.editar_modo(mid))
            fila.addWidget(b)
            v.addLayout(fila)
            if m["bloquea"]:
                partes = []
                if m["juegos"]:
                    partes.append("juegos y lanzadores")
                if m["programas"]:
                    partes.append(", ".join(etiqueta_programa(p) for p in m["programas"]))
                partes.append(f"{len(m['sitios'])} sitios")
                v.addWidget(sub("Bloquea: " + "; ".join(partes)))
            else:
                v.addWidget(sub("Sin bloqueos"))
            extras = []
            if m.get("tecla"):
                extras.append(f"Tecla {m['tecla']}")
            if m["ventanas"]:
                extras.append(f"{len(m['ventanas'])} ventanas guardadas")
            if extras:
                v.addWidget(sub(" · ".join(extras)))
            for h in m["horarios"]:
                v.addWidget(sub(texto_horario(h)))
            self.contenido.addWidget(f)
        b = QPushButton("Nuevo modo")
        b.clicked.connect(lambda: a.editar_modo(None))
        self.contenido.addWidget(b, 0, Qt.AlignLeft)
        self.contenido.addWidget(sub("Los modos Estudio, Concentración y Juego se llaman igual en el celular: "
                                     "al activarlos o salir en un equipo, el otro hace lo mismo."))


class PaginaRegistro(Pagina):
    def __init__(self, app):
        super().__init__(app, "Registro")
        self.subt.setText("Últimos 7 días en este PC")

    def refrescar(self):
        a = self.app
        limpiar(self.contenido)
        t = ahora()
        alguno = False
        for d in range(7):
            ini, fin = inicio_dia(t, -d), inicio_dia(t, -d + 1)
            r = a.motor.resumen_dia(ini, fin, t)
            lineas = []
            for ev in r["eventos"]:
                h = hora(ev["t"])
                if ev["tipo"] == "sesion":
                    lineas.append((ev["t"], f"{h}–{hora(ev['fin'])} · {a.motor.nombre(ev['modo'])} ({duracion((ev['fin'] - ev['t']) // 60_000)})"))
                elif ev["tipo"] == "pase":
                    est = {"a tiempo": "volviste a tiempo", "tarde": "Umbral lo cerró"}.get(ev["resultado"], "en curso")
                    lineas.append((ev["t"], f"{h} · {(ev['fin'] - ev['t']) // 60_000} min en {ev['etiqueta']} · {est}"))
                elif ev["tipo"] == "tarea":
                    lineas.append((ev["t"], f"{h} · {a.motor.nombre(ev['modo'])} para «{ev['etiqueta']}»"))
                elif ev["tipo"] == "salida":
                    lineas.append((ev["t"], f"{h} · Saliste de {a.motor.nombre(ev['modo'])} antes de tiempo"))
            if not r["minutos"] and not r["bloqueos"] and not lineas:
                continue
            alguno = True
            f, v = tarjeta()
            v.addWidget(etiqueta("Hoy" if d == 0 else "Ayer" if d == 1 else dia_corto(ini)))
            for mid, mins in r["minutos"].items():
                v.addWidget(QLabel(f"{a.motor.nombre(mid)}:  {duracion(mins)}"))
            if r["bloqueos"]:
                v.addWidget(QLabel(f"Intentos bloqueados:  {sum(r['bloqueos'].values())}"))
                v.addWidget(sub(" · ".join(f"{k} ×{n}" for k, n in sorted(r["bloqueos"].items(), key=lambda x: -x[1]))))
            for _, texto in sorted(lineas, reverse=True):
                v.addWidget(sub(texto))
            self.contenido.addWidget(f)
        if not alguno:
            f, v = tarjeta()
            v.addWidget(sub("Todavía no hay registro. Empieza un modo desde Hoy o con su tecla."))
            self.contenido.addWidget(f)


class PaginaAjustes(Pagina):
    def __init__(self, app):
        super().__init__(app, "Ajustes")
        self.diag = sub("")

    def refrescar(self):
        a = self.app
        aj = a.alm.ajustes
        limpiar(self.contenido)
        trabado = bool((x := a.motor.activo()) and x["modo"]["bloquea"])

        f, v = tarjeta()
        v.addWidget(etiqueta("Apariencia"))
        g = QGridLayout()
        estilo = QComboBox()
        for k, n in tema.ESTILOS.items():
            estilo.addItem(n, k)
        estilo.setCurrentIndex(list(tema.ESTILOS).index(aj["estilo"]) if aj["estilo"] in tema.ESTILOS else 0)
        modo = QComboBox()
        for k, n in tema.NOMBRES.items():
            modo.addItem(n, k)
        modo.setCurrentIndex(list(tema.NOMBRES).index(aj["tema"]) if aj["tema"] in tema.NOMBRES else 1)
        modo.currentIndexChanged.connect(lambda _: a.cambiar_apariencia(None, modo.currentData()))
        g.addWidget(QLabel("Estilo"), 0, 0)
        g.addWidget(estilo, 0, 1)
        g.addWidget(QLabel("Modo"), 1, 0)
        g.addWidget(modo, 1, 1)

        # Tono: solo con Sobrio
        lbl_tono = QLabel("Tono")
        tonos = QWidget()
        tonos.setObjectName("tonos")
        ft = QHBoxLayout(tonos)
        ft.setContentsMargins(0, 2, 0, 2)
        ft.setSpacing(6)
        self.botones_tono = []
        for k, n in tema.TONOS.items():
            b = QPushButton()
            b.setObjectName("tono")
            b.setCheckable(True)
            b.setToolTip(n)
            b.setAccessibleName(f"Tono {n}")
            b.setCursor(Qt.PointingHandCursor)
            b.setFixedSize(26, 26)
            b.setProperty("tono", k)
            b.clicked.connect(lambda _=False, k=k: (self._marcar_tono(k), a.cambiar_apariencia(None, None, k)))
            ft.addWidget(b)
            self.botones_tono.append(b)
        ft.addStretch()
        self._pintar_tonos()
        self._marcar_tono(aj.get("tono", tema.TONO_POR_DEFECTO))
        g.addWidget(lbl_tono, 2, 0)
        g.addWidget(tonos, 2, 1)

        def ver_tono(e):
            lbl_tono.setVisible(e == "sobrio")
            tonos.setVisible(e == "sobrio")
        ver_tono(aj["estilo"])
        estilo.currentIndexChanged.connect(lambda _: (ver_tono(estilo.currentData()),
                                                      a.cambiar_apariencia(estilo.currentData(), None)))

        mov = QComboBox()
        for k, n in movimiento.OPCIONES.items():
            mov.addItem(n, k)
        mov.setCurrentIndex(max(0, mov.findData(aj.get("movimiento", "sistema"))))
        mov.currentIndexChanged.connect(lambda _: a.cambiar_movimiento(mov.currentData()))
        g.addWidget(QLabel("Movimiento"), 3, 0)
        g.addWidget(mov, 3, 1)
        v.addLayout(g)
        v.addWidget(sub(movimiento.AYUDA))
        self.contenido.addWidget(f)

        f, v = tarjeta()
        v.addWidget(etiqueta("Freno"))
        g = QGridLayout()
        espera = QComboBox()
        for s, t in ((30, "30 s"), (60, "1 min"), (120, "2 min")):
            espera.addItem(t, s)
        espera.setCurrentIndex(max(0, espera.findData(aj["espera"])))
        pase = QComboBox()
        for m in (3, 5, 10):
            pase.addItem(f"{m} min", m)
        pase.setCurrentIndex(max(0, pase.findData(aj["minutos_pase"])))
        espera.setEnabled(not trabado)
        pase.setEnabled(not trabado)
        espera.currentIndexChanged.connect(lambda _: a.ajustar("espera", espera.currentData()))
        pase.currentIndexChanged.connect(lambda _: a.ajustar("minutos_pase", pase.currentData()))
        g.addWidget(QLabel("Espera antes de salir o abrir algo bloqueado"), 0, 0)
        g.addWidget(espera, 0, 1)
        g.addWidget(QLabel("Duración de «solo unos minutos»"), 1, 0)
        g.addWidget(pase, 1, 1)
        v.addLayout(g)
        if trabado:
            v.addWidget(sub("Con un modo de bloqueo activo, el freno no se puede cambiar."))
        self.contenido.addWidget(f)

        f, v = tarjeta()
        v.addWidget(etiqueta("Teclas"))
        fila = QHBoxLayout()
        fila.addWidget(QLabel("Salir del modo activo"))
        tecla = QKeySequenceEdit(QKeySequence(aj["tecla_salir"]))
        try:
            tecla.setMaximumSequenceLength(1)
        except AttributeError:
            pass
        tecla.editingFinished.connect(lambda: a.ajustar("tecla_salir", tecla.keySequence().toString(QKeySequence.PortableText), teclas=True))
        fila.addWidget(tecla)
        v.addLayout(fila)
        v.addWidget(sub("Las teclas de cada modo se cambian en Modos → Editar."))
        if a.teclas.fallidas:
            v.addWidget(sub("No se pudieron registrar (otro programa las usa): " + ", ".join(a.teclas.fallidas)))
        self.contenido.addWidget(f)

        f, v = tarjeta()
        v.addWidget(etiqueta("Celular"))
        s = aj["sincro"]
        activa = QCheckBox("Sincronizar modos con el celular (por ntfy, cifrado)")
        activa.setChecked(bool(s["activa"]))
        activa.toggled.connect(a.activar_sincro)
        v.addWidget(activa)
        if s["tema"] and s["clave"]:
            cod = sincro.codigo(s["tema"], s["clave"])
            fila = QHBoxLayout()
            l = QLabel()
            l.setPixmap(qr(cod, 180))
            fila.addWidget(l)
            col = QVBoxLayout()
            col.addWidget(sub("Código de enlace. En el celular: Umbral → Ajustes → Sincronización → Pegar código. "
                              "Puedes escanear este QR con la cámara o Google Lens y copiar el texto."))
            campo = QLineEdit(cod)
            campo.setReadOnly(True)
            col.addWidget(campo)
            fb = QHBoxLayout()
            bc = QPushButton("Copiar")
            bc.clicked.connect(lambda: QApplication.clipboard().setText(cod))
            bn = QPushButton("Generar código nuevo")
            bn.clicked.connect(a.nuevo_codigo)
            bp = QPushButton("Pegar código de otro equipo…")
            bp.clicked.connect(a.pegar_codigo)
            for b in (bc, bn, bp):
                fb.addWidget(b)
            fb.addStretch()
            col.addLayout(fb)
            col.addStretch()
            fila.addLayout(col, 1)
            v.addLayout(fila)
        else:
            fb = QHBoxLayout()
            bn = QPushButton("Crear código de enlace")
            bn.setObjectName("primario")
            bn.clicked.connect(a.nuevo_codigo)
            bp = QPushButton("Pegar código de otro equipo…")
            bp.clicked.connect(a.pegar_codigo)
            fb.addWidget(bn)
            fb.addWidget(bp)
            fb.addStretch()
            v.addLayout(fb)
        self.txt_sincro = sub(a.texto_sincro())
        v.addWidget(self.txt_sincro)
        self.contenido.addWidget(f)

        f, v = tarjeta()
        v.addWidget(etiqueta("Windows"))
        ini = QCheckBox("Abrir Umbral al iniciar Windows (en la bandeja)")
        ini.setChecked(win.inicio_con_windows())
        ini.toggled.connect(win.poner_inicio)
        v.addWidget(ini)
        v.addWidget(sub("Cerrar Umbral desde el Administrador de tareas quita el bloqueo. La app no lo impide: es un acuerdo contigo mismo."))
        self.contenido.addWidget(f)

        f, v = tarjeta()
        v.addWidget(etiqueta("Diagnóstico"))
        self.diag = sub("")
        v.addWidget(self.diag)
        self.contenido.addWidget(f)
        self.pintar_diag()

        f, v = tarjeta()
        v.addWidget(etiqueta("Acerca de"))
        v.addWidget(QLabel(f"Umbral {VERSION} para Windows"))
        self.contenido.addWidget(f)

    def _pintar_tonos(self):
        """Cada botón muestra el acento de su tono en el modo actual."""
        m = self.app.alm.ajustes["tema"]
        for b in self.botones_tono:
            c = tema.PALETAS[tema.clave(f"sobrio:{m}:{b.property('tono')}")]
            b.setStyleSheet(
                f"QPushButton#tono {{ background: {c['acento']}; border: 2px solid {c['acento']}; border-radius: 13px;"
                f" padding: 0; min-width: 0; }}"
                f"QPushButton#tono:checked {{ border: 3px solid {tema.color(self.app.apariencia(), 'texto')}; }}"
                f"QPushButton#tono:hover {{ border-color: {tema.color(self.app.apariencia(), 'texto')}; }}")

    def _marcar_tono(self, k):
        for b in self.botones_tono:
            b.setChecked(b.property("tono") == k)

    def pintar_diag(self):
        a = self.app
        if getattr(self, "txt_sincro", None) is not None:
            try:
                self.txt_sincro.setText(a.texto_sincro())
            except RuntimeError:
                self.txt_sincro = None
        hwnd, pid, exe, dom = a.delante
        b = a.bloqueo_actual()
        self.diag.setText(
            f"Al frente: {ntpath.basename(exe) or '—'}  ·  dominio: {dom or '—'}"
            f"{' (por el título)' if a.vigia.por_titulo else ''}\n"
            f"Título: {win.titulo(hwnd)[:80] or '—'}\n"
            f"Bloqueo calculado: {b[0] if b else '—'}  ·  capa visible: {'sí' if a.capa.isVisible() else 'no'}\n"
            f"Sincronización: {a.sinc.estado}")


# ---------------- aplicación ----------------

class Umbral(QObject):
    def __init__(self, qapp: QApplication, en_bandeja: bool):
        super().__init__()
        self.qapp = qapp
        self.alm = Almacen()
        self.motor = Motor(self.alm)
        self.puente = Puente()
        self.mov = movimiento.Movimiento(self.alm.ajustes.get("movimiento", "sistema"))
        self.delante = (0, 0, "", "")
        self.ultimo_modo = (self.motor.activo() or {}).get("modo", {}).get("id")

        self.capa = capa.Capa(self.apariencia())
        self.capa.volver.connect(self._capa_volver)
        self.capa.pase.connect(self._capa_pase)
        self.capa.salir.connect(self._capa_salir)

        self.sinc = sincro.Sincro(self.alm.ajustes, self.alm.guardar)
        self.sinc.al_recibir = self.puente.recibido.emit
        self.puente.recibido.connect(self._recibido)
        self.motor.al_publicar.append(self.sinc.publicar)
        self.motor.al_cambiar.append(self._cambio)

        self.teclas = win.Teclas(self.puente.tecla.emit)
        self.puente.tecla.connect(self._tecla)
        self.puente.foco.connect(self._foco)

        self._ventana()
        self._bandeja()
        self.aplicar_apariencia()
        self.registrar_teclas()
        self.sinc.iniciar()

        self.vigia = Vigia(self.puente)
        self.vigia.start()
        self.reloj = QTimer(self)
        self.reloj.timeout.connect(self._tic)
        self.reloj.start(4000)
        self.motor.revisar(forzar=True)
        if not en_bandeja:
            self.mostrar()

    # ---------- apariencia ----------
    def apariencia(self) -> str:
        aj = self.alm.ajustes
        return tema.nombre({"estilo": aj["estilo"], "tema": aj["tema"], "tono": aj.get("tono")})

    def aplicar_apariencia(self):
        n = self.apariencia()
        self.qapp.setStyleSheet(tema.hoja(n) + capa.extra(n))
        ic = icono(tema.color(n, "acento_txt"), tema.color(n, "acento"))
        self.qapp.setWindowIcon(ic)
        self.win.setWindowIcon(ic)
        self.bandeja.setIcon(ic)
        self.gato.setVisible(tema.con_gatos(n))
        if tema.con_gatos(n):
            self.gato.setPixmap(QPixmap(tema.gato()).scaledToWidth(150, Qt.SmoothTransformation))
        self.capa.apariencia = n
        p = self.paginas[3]
        if getattr(p, "botones_tono", None):
            try:
                p._pintar_tonos()
            except RuntimeError:  # la página se rehízo
                pass
        self.refrescar()

    def cambiar_apariencia(self, estilo, modo, tono=None):
        if estilo:
            self.alm.ajustes["estilo"] = estilo
        if modo:
            self.alm.ajustes["tema"] = modo
        if tono:
            self.alm.ajustes["tono"] = tono
        self.alm.guardar()
        QTimer.singleShot(0, lambda: self.mov.cambiar_tema(self.win, self.aplicar_apariencia))

    def cambiar_movimiento(self, valor):
        self.alm.ajustes["movimiento"] = valor
        self.alm.guardar()
        self.mov.ajuste = valor

    def ajustar(self, clave, valor, teclas=False):
        self.alm.ajustes[clave] = valor
        self.alm.guardar()
        if teclas:
            self.registrar_teclas()

    # ---------- ventana ----------
    def _ventana(self):
        w = VentanaPrincipal(self._cerrar_ventana)
        w.setWindowTitle("Umbral")
        w.resize(980, 720)
        central = QWidget()
        h = QHBoxLayout(central)
        h.setContentsMargins(0, 0, 0, 0)
        h.setSpacing(0)
        barra = QFrame()
        barra.setObjectName("barra")
        barra.setFixedWidth(210)
        bv = QVBoxLayout(barra)
        bv.setContentsMargins(10, 18, 10, 14)
        marca = QLabel("Umbral")
        marca.setObjectName("marca")
        bv.addWidget(marca)
        self.pila = QStackedWidget()
        self.paginas = [PaginaHoy(self), PaginaModos(self), PaginaRegistro(self), PaginaAjustes(self)]
        self.botones = []
        for i, (p, n) in enumerate(zip(self.paginas, ("Hoy", "Modos", "Registro", "Ajustes"))):
            self.pila.addWidget(p)
            b = QPushButton(n)
            b.setCheckable(True)
            b.clicked.connect(lambda _=False, i=i: self.ir(i))
            bv.addWidget(b)
            self.botones.append(b)
        bv.addStretch()
        self.gato = QLabel()
        self.gato.setObjectName("gato")
        self.gato.setAlignment(Qt.AlignCenter)
        bv.addWidget(self.gato)
        disp = QLabel(f"Windows · {VERSION}")
        disp.setObjectName("dispositivo")
        bv.addWidget(disp)
        h.addWidget(barra)
        h.addWidget(self.pila, 1)
        w.setCentralWidget(central)
        self.win = w
        self.ir(0)

    def ir(self, i):
        for j, b in enumerate(self.botones):
            b.setChecked(i == j)
        cambia = self.pila.currentIndex() != i
        self.pila.setCurrentIndex(i)
        self.paginas[i].refrescar()
        if cambia:
            self.mov.entrar(self.paginas[i])

    def refrescar(self):
        if self.win.isVisible():
            p = self.pila.currentWidget()
            if isinstance(p, PaginaAjustes):
                p.pintar_diag()  # no reconstruir: perdería lo que estás editando
            else:
                p.refrescar()
        self._menu()

    def mostrar(self):
        estaba = self.win.isVisible()
        self.win.show()
        self.win.raise_()
        self.win.activateWindow()
        self.ir(self.pila.currentIndex())
        if not estaba:
            self.mov.aparecer(self.win)

    def _cerrar_ventana(self):
        self.win.hide()
        if not self.alm.ajustes.get("aviso_bandeja"):
            self.alm.ajustes["aviso_bandeja"] = True
            self.alm.guardar()
            self.bandeja.showMessage("Umbral", "Umbral sigue en la bandeja. Ciérralo desde su menú.", QSystemTrayIcon.Information, 4000)

    # ---------- bandeja ----------
    def _bandeja(self):
        self.bandeja = QSystemTrayIcon()
        self.menu = QMenu()
        self.bandeja.setContextMenu(self.menu)
        self.bandeja.activated.connect(lambda r: self.mostrar() if r in (QSystemTrayIcon.Trigger, QSystemTrayIcon.DoubleClick) else None)
        self.bandeja.show()
        self._menu()

    def _menu(self):
        m = self.menu
        m.clear()
        act = self.motor.activo()
        titulo = QAction(f"Umbral · {act['modo']['nombre'] if act else 'sin modo'}", m)
        titulo.setEnabled(False)
        m.addAction(titulo)
        m.addSeparator()
        for modo in self.motor.e["modos"]:
            if act and act["modo"]["id"] == modo["id"]:
                continue
            a = QAction(f"Empezar {modo['nombre']}", m)
            a.triggered.connect(lambda _=False, mid=modo["id"]: self.cambiar_a(mid, None))
            m.addAction(a)
        if act:
            a = QAction(f"Salir de {act['modo']['nombre']}", m)
            a.triggered.connect(self.pedir_salir)
            m.addAction(a)
        m.addSeparator()
        a = QAction("Abrir Umbral", m)
        a.triggered.connect(self.mostrar)
        m.addAction(a)
        a = QAction("Cerrar Umbral", m)
        a.triggered.connect(self.cerrar)
        m.addAction(a)
        if act:
            hasta = "sin límite" if act["hasta"] is None else f"hasta las {hora(act['hasta'])}"
            self.bandeja.setToolTip(f"Umbral · {act['modo']['nombre']} · {hasta}")
        else:
            self.bandeja.setToolTip("Umbral · sin modo")

    def cerrar(self):
        act = self.motor.activo()
        if act and act["modo"]["bloquea"]:
            if not self._freno(f"¿Cerrar Umbral con {act['modo']['nombre']} activo?",
                               "Cerrar Umbral quita el bloqueo en este PC. Espera un momento.", "Cerrar"):
                return
        self.vigia.parar.set()
        self.teclas.detener()
        self.sinc.detener()
        self.bandeja.hide()
        self.qapp.quit()

    # ---------- modos ----------
    def _freno(self, titulo, texto, confirmar) -> bool:
        visible = self.win.isVisible()
        return capa.pedir_freno(self.win if visible else None, self.apariencia(), self.alm.ajustes["espera"],
                                titulo, texto, confirmar)

    def cambiar_a(self, mid: str, minutos):
        act = self.motor.activo()
        destino = self.alm.modo(mid)
        if not destino:
            return
        if act and act["modo"]["id"] == mid:
            self.bandeja.showMessage("Umbral", f"Ya estás en {destino['nombre']}", QSystemTrayIcon.Information, 2500)
            return
        if act and act["modo"]["bloquea"]:
            if not self._freno(f"¿Cambiar de {act['modo']['nombre']} a {destino['nombre']}?",
                               "Espera un momento. Si cuando termine todavía quieres, puedes hacerlo.", "Cambiar"):
                return
        self.motor.activar(mid, minutos)

    def pedir_salir(self):
        act = self.motor.activo()
        if not act:
            return
        if act["modo"]["bloquea"]:
            if not self._freno(f"¿Salir de {act['modo']['nombre']}?",
                               "Espera un momento. Si cuando termine todavía quieres salir, puedes hacerlo.", "Salir"):
                return
        self.motor.salir()

    def editar_modo(self, mid):
        act = self.motor.activo()
        if mid and act and act["modo"]["bloquea"] and act["modo"]["id"] == mid:
            if not self._freno(f"¿Editar {act['modo']['nombre']} mientras está activo?",
                               "Cambiar lo que bloquea un modo activo también es una salida. Espera un momento.", "Editar"):
                return
        modo = self.alm.modo(mid) if mid else None
        d = DialogoModo(self.win, modo, len(self.motor.e["modos"]) > 1)
        if d.exec() != QDialog.Accepted:
            return
        modos = self.motor.e["modos"]
        if d.eliminar:
            self.motor.e["modos"] = [m for m in modos if m["id"] != d.m["id"]]
            if (self.motor.e["manual"] or {}).get("modo") == d.m["id"]:
                self.motor.e["manual"] = None
        elif modo:
            self.motor.e["modos"] = [d.m if m["id"] == d.m["id"] else m for m in modos]
        else:
            modos.append(d.m)
        self.motor.revisar(forzar=True)
        self.registrar_teclas()

    def registrar_teclas(self):
        t = {f"modo:{m['id']}": m.get("tecla", "") for m in self.motor.e["modos"] if m.get("tecla")}
        if self.alm.ajustes.get("tecla_salir"):
            t["salir"] = self.alm.ajustes["tecla_salir"]
        self.teclas.registrar(t)

    def _tecla(self, etq: str):
        if etq == "salir":
            self.pedir_salir()
        elif etq.startswith("modo:"):
            self.cambiar_a(etq[5:], None)

    def _cambio(self):
        act = self.motor.activo()
        mid = act["modo"]["id"] if act else None
        if mid != self.ultimo_modo:
            self.ultimo_modo = mid
            if act and act["modo"]["ventanas"]:
                QTimer.singleShot(300, lambda v=act["modo"]["ventanas"]: Ordenador.ordenar(v))
            self.bandeja.showMessage("Umbral", f"{act['modo']['nombre']} activado" if act else "Sin modo activo",
                                     QSystemTrayIcon.Information, 2500)
            self.publicar_resumen(urgente=True)
        self.evaluar()
        self.refrescar()

    # ---------- bloqueo ----------
    def _foco(self, hwnd, pid, exe, dominio):
        if pid == os.getpid():
            return  # la capa o la ventana de Umbral
        self.delante = (hwnd, pid, exe, dominio)
        self.evaluar()

    def bloqueo_actual(self):
        act = self.motor.activo()
        if not act or not act["modo"]["bloquea"]:
            return None
        hwnd, pid, exe, dom = self.delante
        if not exe:
            return None
        m = act["modo"]
        base = ntpath.basename(exe).lower()
        if base in [p.lower() for p in m["programas"]] or (m["juegos"] and win.es_juego(exe)):
            clave = f"app:{base}"
            if self.motor.tiene_pase(clave):
                return None
            return clave, etiqueta_programa(exe), act, False
        if dom and base in win.NAVEGADORES:
            sitio = next((s for s in m["sitios"] if win.coincide(dom, s)), None)
            if sitio:
                clave = f"web:{sitio}"
                if self.motor.tiene_pase(clave):
                    return None
                return clave, sitio, act, True
        return None

    def evaluar(self):
        b = self.bloqueo_actual()
        if b is None:
            if self.capa.isVisible():
                self.capa.quitar()
            return
        clave, etq, act, web = b
        if self.capa.isVisible() and self.capa.clave == clave:
            return
        hwnd = self.delante[0]
        self.motor.registrar_bloqueo(act["modo"]["id"], etq)
        if not web:
            win.minimizar(hwnd)
        if act["hasta"] is None:
            hasta = f"Está bloqueado mientras sigas en {act['modo']['nombre']}."
        else:
            hasta = f"Está bloqueado hasta las {hora(act['hasta'])}."
        self.capa.mostrar(clave, etq, act["modo"]["nombre"], hasta, hwnd, web,
                          self.alm.ajustes["espera"], self.alm.ajustes["minutos_pase"], self.apariencia())

    def _capa_volver(self):
        if self.capa.web:
            win.minimizar(self.capa.hwnd)
        self.capa.quitar()

    def _capa_pase(self):
        clave, hwnd = self.capa.clave, self.capa.hwnd
        self.motor.dar_pase(clave, self.capa.nombre.text())
        self.capa.quitar()
        win.restaurar(hwnd)

    def _capa_salir(self):
        hwnd = self.capa.hwnd
        self.capa.quitar()
        self.motor.salir()
        win.restaurar(hwnd)

    def _tic(self):
        self.motor.revisar()
        self.publicar_resumen()
        t = ahora()
        hwnd, pid, exe, dom = self.delante
        base = ntpath.basename(exe).lower()
        for p in [x for x in self.motor.e["pases"] if x["hasta"] <= t]:
            if p["clave"].startswith("web:"):
                en_uso = bool(dom) and win.coincide(dom, p["clave"][4:])
            else:
                en_uso = p["clave"] == f"app:{base}"
            self.motor.cerrar_pase(p, "tarde" if en_uso else "a tiempo")
        self.evaluar()
        if self.win.isVisible():
            p = self.pila.currentWidget()
            if isinstance(p, PaginaAjustes):
                p.pintar_diag()
            elif isinstance(p, PaginaHoy):
                p.refrescar()

    # ---------- sincronización ----------
    def publicar_resumen(self, urgente: bool = False):
        """Resumen para la tarjeta de Inicio. Solo si cambió; como mucho cada 10 min (salvo cambio de modo)
        y al menos cada 3 h para que ntfy (que guarda ~12 h) siempre tenga uno."""
        if not self.sinc.lista():
            return
        import json
        msg = self.motor.resumen_para_inicio("PC")
        firma = json.dumps(msg, sort_keys=True)
        transcurrido = time.time() - getattr(self, "_ult_res", 0)
        if firma == getattr(self, "_firma_res", None) and transcurrido < 3 * 3600:
            return
        if not urgente and transcurrido < 600:
            return
        self._firma_res, self._ult_res = firma, time.time()
        self.motor._publicar(msg)

    def texto_sincro(self) -> str:
        s = self.alm.ajustes["sincro"]
        if not s["activa"]:
            return "Sincronización apagada. Actívala en Ajustes para que los modos se activen en los dos equipos."
        if not (s["tema"] and s["clave"]):
            return "Falta el código de enlace (Ajustes → Celular)."
        txt = f"Sincronización {self.sinc.estado}"
        if self.sinc.ultimo:
            txt += f" · último mensaje a las {hora(self.sinc.ultimo)}"
        return txt + "."

    def activar_sincro(self, si: bool):
        s = self.alm.ajustes["sincro"]
        s["activa"] = bool(si)
        if si and not (s["tema"] and s["clave"]):
            s["tema"], s["clave"] = sincro.nuevo_codigo()
        self.alm.guardar()
        self.sinc.iniciar()
        self.paginas[3].refrescar()

    def nuevo_codigo(self):
        s = self.alm.ajustes["sincro"]
        if s["tema"] and QMessageBox.question(self.win, "Umbral", "El celular tendrá que pegar el código nuevo. ¿Seguir?") != QMessageBox.Yes:
            return
        s["tema"], s["clave"] = sincro.nuevo_codigo()
        s["activa"] = True
        s["ultimo_id"] = ""
        self.alm.guardar()
        self.sinc.iniciar()
        self.paginas[3].refrescar()

    def pegar_codigo(self):
        texto, ok = QInputDialog.getText(self.win, "Umbral", "Código de enlace (umbral1|…|…):")
        if not ok:
            return
        r = sincro.leer_codigo(texto)
        if not r:
            QMessageBox.warning(self.win, "Umbral", "Ese código no parece de Umbral.")
            return
        s = self.alm.ajustes["sincro"]
        s["tema"], s["clave"] = r
        s["activa"] = True
        s["ultimo_id"] = ""
        self.alm.guardar()
        self.sinc.iniciar()
        self.paginas[3].refrescar()

    def _recibido(self, msg: dict):
        texto = self.motor.aplicar_remoto(msg)
        if texto:
            self.bandeja.showMessage("Umbral", texto, QSystemTrayIcon.Information, 3000)


def main():
    en_bandeja = "--bandeja" in sys.argv
    qapp = QApplication(sys.argv)
    qapp.setApplicationName("Umbral")
    qapp.setQuitOnLastWindowClosed(False)

    # Una sola instancia: si ya está abierto, lo trae al frente
    s = QLocalSocket()
    s.connectToServer(NOMBRE_SERVIDOR)
    if s.waitForConnected(300):
        s.write(b"mostrar")
        s.flush()
        s.waitForBytesWritten(300)
        return
    QLocalServer.removeServer(NOMBRE_SERVIDOR)
    servidor = QLocalServer()
    servidor.listen(NOMBRE_SERVIDOR)

    tema.cargar_fuentes()
    app = Umbral(qapp, en_bandeja)
    servidor.newConnection.connect(lambda: (servidor.nextPendingConnection(), app.mostrar()))
    qapp.exec()
