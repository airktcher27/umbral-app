"""La pantalla de bloqueo (a pantalla completa, siempre encima) y el freno de espera."""
from PySide6.QtCore import QEvent, QRectF, Qt, QTimer, Signal
from PySide6.QtGui import QColor, QGuiApplication, QPainter, QPen, QPixmap
from PySide6.QtWidgets import (QDialog, QHBoxLayout, QLabel, QPushButton, QStackedWidget, QVBoxLayout,
                               QWidget)

from . import tema


class Anillo(QWidget):
    """Cuenta regresiva circular."""

    def __init__(self, total: int):
        super().__init__()
        self.total = max(1, total)
        self.restante = total
        self.setFixedSize(190, 190)
        self.color = "#a9c29a"
        self.pista = "#2d3328"
        self.letra = "#ece8dd"
        self.fuente = "Fraunces"

    def paintEvent(self, _):
        p = QPainter(self)
        p.setRenderHint(QPainter.Antialiasing)
        r = QRectF(10, 10, self.width() - 20, self.height() - 20)
        pen = QPen(QColor(self.pista), 11)
        pen.setCapStyle(Qt.RoundCap)
        p.setPen(pen)
        p.drawEllipse(r)
        hecho = 1 - self.restante / self.total
        if hecho > 0:
            pen.setColor(QColor(self.color))
            p.setPen(pen)
            p.drawArc(r, 90 * 16, int(-hecho * 360 * 16))
        p.setPen(QColor(self.letra))
        f = p.font()
        f.setFamily(self.fuente)
        f.setPointSize(26)
        p.setFont(f)
        p.drawText(self.rect(), Qt.AlignCenter, f"{self.restante // 60}:{self.restante % 60:02d}")
        p.end()


class Freno(QWidget):
    """Espera antes de hacer algo. Si se oculta, la cuenta vuelve a empezar."""
    confirmado = Signal()
    cancelado = Signal()

    def __init__(self, apariencia: str, espera: int, titulo: str, texto: str, confirmar: str):
        super().__init__()
        self.espera = max(1, espera)
        self.texto_espera = texto
        lay = QVBoxLayout(self)
        lay.setAlignment(Qt.AlignCenter)
        lay.setSpacing(14)
        etq = QLabel("FRENO")
        etq.setObjectName("etiquetaGrande")
        etq.setAlignment(Qt.AlignCenter)
        t = QLabel(titulo)
        t.setObjectName("tituloCapa")
        t.setAlignment(Qt.AlignCenter)
        t.setWordWrap(True)
        self.anillo = Anillo(self.espera)
        self.anillo.color = tema.color(apariencia, "acento")
        self.anillo.pista = tema.color(apariencia, "superficie2")
        self.anillo.letra = tema.color(apariencia, "texto")
        self.anillo.fuente = tema.FORMA[apariencia.split(":")[0]]["titulos"].split(",")[0].strip('" ')
        self.texto = QLabel(texto)
        self.texto.setObjectName("sub")
        self.texto.setAlignment(Qt.AlignCenter)
        self.texto.setWordWrap(True)
        self.texto.setMaximumWidth(460)
        fila = QHBoxLayout()
        self.no = QPushButton("Mejor no")
        self.si = QPushButton(confirmar)
        self.si.setObjectName("primario")
        self.si.setEnabled(False)
        for b in (self.no, self.si):
            b.setMinimumWidth(170)
            b.setMinimumHeight(42)
            fila.addWidget(b)
        lay.addWidget(etq)
        lay.addWidget(t)
        lay.addWidget(self.anillo, 0, Qt.AlignCenter)
        lay.addWidget(self.texto, 0, Qt.AlignCenter)
        lay.addLayout(fila)
        self.no.clicked.connect(self.cancelado)
        self.si.clicked.connect(self.confirmado)
        self.reloj = QTimer(self)
        self.reloj.setInterval(1000)
        self.reloj.timeout.connect(self._tic)

    def _tic(self):
        if self.anillo.restante > 0:
            self.anillo.restante -= 1
            self.anillo.update()
        if self.anillo.restante == 0:
            self.reloj.stop()
            self.si.setEnabled(True)
            self.texto.setText("Listo. Si todavía lo quieres, sigue.")

    def reiniciar(self):
        self.anillo.restante = self.espera
        self.si.setEnabled(False)
        self.texto.setText(self.texto_espera)
        self.anillo.update()
        self.reloj.start()

    def showEvent(self, e):
        self.reiniciar()
        super().showEvent(e)

    def hideEvent(self, e):
        self.reloj.stop()
        super().hideEvent(e)


class DialogoFreno(QDialog):
    """El freno en una ventana propia (salir de un modo, cambiarlo, editarlo, cerrar Umbral)."""

    def __init__(self, padre, apariencia: str, espera: int, titulo: str, texto: str, confirmar: str):
        super().__init__(padre)
        self.setWindowTitle("Umbral · freno")
        self.setWindowFlag(Qt.WindowStaysOnTopHint, True)
        self.setMinimumSize(560, 520)
        lay = QVBoxLayout(self)
        self.freno = Freno(apariencia, espera, titulo, texto, confirmar)
        lay.addWidget(self.freno)
        self.freno.confirmado.connect(self.accept)
        self.freno.cancelado.connect(self.reject)

    def changeEvent(self, e):
        # Si te vas a otra ventana, la espera vuelve a empezar (igual que en el celular)
        if e.type() == QEvent.ActivationChange and not self.isActiveWindow() and self.isVisible():
            self.freno.reiniciar()
        super().changeEvent(e)


def pedir_freno(padre, apariencia, espera, titulo, texto, confirmar) -> bool:
    d = DialogoFreno(padre, apariencia, espera, titulo, texto, confirmar)
    d.raise_()
    d.activateWindow()
    return d.exec() == QDialog.Accepted


class Capa(QWidget):
    """Tapa el programa o la página bloqueada. Botones: volver, solo unos minutos, salir del modo."""
    volver = Signal()
    pase = Signal()
    salir = Signal()

    def __init__(self, apariencia: str):
        super().__init__(None, Qt.FramelessWindowHint | Qt.WindowStaysOnTopHint | Qt.Tool)
        self.setObjectName("capa")
        self.setAttribute(Qt.WA_StyledBackground, True)
        self.apariencia = apariencia
        self.clave = None
        self.hwnd = 0
        self.web = False
        self.pila = QStackedWidget()
        lay = QVBoxLayout(self)
        lay.addWidget(self.pila)

        hoja = QWidget()
        v = QVBoxLayout(hoja)
        v.setAlignment(Qt.AlignCenter)
        v.setSpacing(12)
        self.gato = QLabel()
        self.gato.setAlignment(Qt.AlignCenter)
        self.modo = QLabel()
        self.modo.setObjectName("etiquetaGrande")
        self.modo.setAlignment(Qt.AlignCenter)
        self.nombre = QLabel()
        self.nombre.setObjectName("tituloGrande")
        self.nombre.setAlignment(Qt.AlignCenter)
        self.hasta = QLabel()
        self.hasta.setObjectName("sub")
        self.hasta.setAlignment(Qt.AlignCenter)
        self.b_volver = QPushButton("Volver a lo mío")
        self.b_volver.setObjectName("primario")
        self.b_pase = QPushButton("Solo 5 minutos")
        self.b_salir = QPushButton("Salir del modo")
        self.b_salir.setObjectName("peligro")
        for w in (self.gato, self.modo, self.nombre, self.hasta):
            v.addWidget(w)
        v.addSpacing(26)
        for b in (self.b_volver, self.b_pase, self.b_salir):
            b.setFixedWidth(380)
            b.setMinimumHeight(46)
            v.addWidget(b, 0, Qt.AlignCenter)
        self.pila.addWidget(hoja)

        self.b_volver.clicked.connect(self.volver)
        self.b_pase.clicked.connect(lambda: self._freno("pase"))
        self.b_salir.clicked.connect(lambda: self._freno("salir"))
        self._freno_w = None
        self.espera = 60
        self.minutos = 5
        self.nombre_modo = ""

    def _freno(self, que: str):
        if que == "pase":
            titulo = f"¿{self.minutos} minutos en {self.nombre.text()}?"
            texto = "Espera un momento. Al terminar el pase, Umbral lo vuelve a tapar y anota si volviste a tiempo."
            conf = "Abrir"
        else:
            titulo = f"¿Salir de {self.nombre_modo}?"
            texto = "Espera un momento. Si cuando termine todavía quieres salir, puedes hacerlo."
            conf = "Salir"
        if self._freno_w:
            self.pila.removeWidget(self._freno_w)
            self._freno_w.deleteLater()
        f = Freno(self.apariencia, self.espera, titulo, texto, conf)
        f.cancelado.connect(lambda: self.pila.setCurrentIndex(0))
        f.confirmado.connect(self.pase if que == "pase" else self.salir)
        self._freno_w = f
        self.pila.addWidget(f)
        self.pila.setCurrentWidget(f)

    def mostrar(self, clave, etiqueta, nombre_modo, hasta_txt, hwnd, web, espera, minutos, apariencia):
        nueva = clave != self.clave or not self.isVisible()
        self.clave, self.hwnd, self.web = clave, hwnd, web
        self.espera, self.minutos, self.nombre_modo = espera, minutos, nombre_modo
        self.apariencia = apariencia
        if not nueva:
            return
        self.setStyleSheet(tema.hoja(apariencia) + extra(apariencia))
        self.modo.setText(f"MODO {nombre_modo.upper()}")
        self.nombre.setText(etiqueta)
        self.hasta.setText(hasta_txt)
        self.b_pase.setText(f"Solo {minutos} minutos")
        self.b_salir.setText(f"Salir de {nombre_modo}")
        if tema.con_gatos(apariencia):
            self.gato.setPixmap(QPixmap(tema.gato()).scaledToHeight(150, Qt.SmoothTransformation))
            self.gato.show()
        else:
            self.gato.hide()
        self.pila.setCurrentIndex(0)
        pantalla = None
        from . import win
        r = win.rect(hwnd) if hwnd else None
        if r:
            from PySide6.QtCore import QPoint
            pantalla = QGuiApplication.screenAt(QPoint((r[0] + r[2]) // 2, (r[1] + r[3]) // 2))
        pantalla = pantalla or QGuiApplication.primaryScreen()
        self.setGeometry(pantalla.geometry())
        self.show()
        self.raise_()
        self.activateWindow()

    def quitar(self):
        self.clave = None
        self.hwnd = 0
        if self._freno_w:
            self.pila.setCurrentIndex(0)
        self.hide()


def _clave(apariencia: str) -> str:
    e, _, m = apariencia.partition(":")
    return f"{e if e in tema.ESTILOS else 'sereno'}:{m if m in tema.NOMBRES else 'oscuro'}"


EXTRA_QSS = """
#capa {{ background: {fondo}; }}
#tituloGrande {{ font-family: {titulos}; font-weight: {peso_titulos}; font-size: 40pt; }}
#tituloCapa {{ font-family: {titulos}; font-weight: {peso_titulos}; font-size: 22pt; }}
#etiquetaGrande, #etiqueta {{ color: {sec}; font-size: 8.5pt; letter-spacing: 3px; font-weight: 600; background: transparent; }}
#cifra {{ font-family: {titulos}; font-weight: {peso_titulos}; font-size: 30pt; background: transparent; }}
#destacada {{ background: {acento}; border-radius: {radio}px; }}
#destacada QLabel {{ background: transparent; color: {acento_txt}; }}
#destacada QPushButton {{ background: transparent; color: {acento_txt}; border: 1.5px solid {acento_txt}; border-radius: {radio_control}px; }}
#destacada QPushButton#primario {{ background: {acento_txt}; color: {acento}; border: none; border-radius: {radio_control}px; padding: 8px 16px; }}
#destacada QComboBox {{ background: transparent; color: {acento_txt}; border: 1.5px solid {acento_txt}; }}
QPushButton#peligro {{ color: {error}; border: 1.5px solid {error}; background: transparent; }}
#aviso {{ background: {sel}; border-radius: {radio}px; }}
#aviso QLabel {{ background: transparent; }}
"""


def extra(apariencia: str) -> str:
    c = _clave(apariencia)
    return EXTRA_QSS.format(**tema.PALETAS[c], **tema.FORMA[c.split(":")[0]])
