"""Movimiento suave (diseno-apps 1.0): fundidos cortos que nunca bloquean.

Ajuste «movimiento»: "sistema" (según Windows), "completo", "suave" o "apagado".
- Completo: fundido al cambiar de página, al abrir la ventana y los diálogos, y al cambiar de estilo o tono.
- Suave: los mismos fundidos, más cortos.
- Apagado: nada se mueve.
«Según el sistema» queda en Apagado si Windows tiene apagadas las animaciones
(Configuración → Accesibilidad → Efectos visuales → Efectos de animación), y en Completo si no.

Todo cambia de inmediato; el fundido solo se pinta encima, así que nada espera a que termine.
La pantalla de bloqueo no lleva fundido: tapa al instante.
"""
import sys

from PySide6.QtCore import QEasingCurve, QObject, QPropertyAnimation, Qt
from PySide6.QtWidgets import QGraphicsOpacityEffect, QLabel, QWidget

OPCIONES = {"sistema": "Según el sistema", "completo": "Completo", "suave": "Suave", "apagado": "Apagado"}
AYUDA = "Suave deja solo fundidos cortos. Apagado quita todo el movimiento de Umbral en este equipo."

# Duraciones en ms (máximo 200)
_DUR = {"completo": {"pagina": 180, "ventana": 160, "tema": 200},
        "suave": {"pagina": 110, "ventana": 100, "tema": 140}}


def animaciones_del_sistema() -> bool:
    """False si Windows tiene apagados los efectos de animación."""
    if sys.platform != "win32":
        return True
    try:
        import ctypes
        valor = ctypes.c_bool(True)
        SPI_GETCLIENTAREAANIMATION = 0x1042
        if ctypes.windll.user32.SystemParametersInfoW(SPI_GETCLIENTAREAANIMATION, 0, ctypes.byref(valor), 0):
            return bool(valor.value)
    except (AttributeError, OSError):
        pass
    return True


_actual = None  # el Movimiento del programa, para los diálogos


def aparecer(ventana: QWidget) -> None:
    """Fundido de un diálogo al abrirse (si el programa ya creó su Movimiento)."""
    if _actual is not None:
        _actual.aparecer(ventana)


class Movimiento(QObject):
    """Lleva el nivel actual y hace los fundidos. Uno solo para todo el programa."""

    def __init__(self, ajuste: str = "sistema"):
        super().__init__()
        global _actual
        self.ajuste = ajuste if ajuste in OPCIONES else "sistema"
        self._vivas: set[QPropertyAnimation] = set()
        _actual = self

    @property
    def nivel(self) -> str:
        if self.ajuste == "sistema":
            return "completo" if animaciones_del_sistema() else "apagado"
        return self.ajuste

    def _dur(self, que: str) -> int:
        return _DUR.get(self.nivel, {}).get(que, 0)

    def _animar(self, objetivo, propiedad: bytes, desde: float, hasta: float, ms: int, al_terminar=None):
        an = QPropertyAnimation(objetivo, propiedad, self)
        an.setDuration(ms)
        an.setStartValue(desde)
        an.setEndValue(hasta)
        an.setEasingCurve(QEasingCurve.OutCubic)
        self._vivas.add(an)

        def fin():
            self._vivas.discard(an)
            if al_terminar:
                try:
                    al_terminar()
                except RuntimeError:  # el widget ya no existe
                    pass
        an.finished.connect(fin)
        an.start()
        return an

    def entrar(self, w: QWidget) -> None:
        """Fundido de entrada de una página (ya visible). Al terminar quita el efecto para no gastar."""
        ms = self._dur("pagina")
        if not ms or not w.isVisible():
            return
        ef = QGraphicsOpacityEffect(w)
        ef.setOpacity(0.0)
        w.setGraphicsEffect(ef)

        def quitar():
            if w.graphicsEffect() is ef:
                w.setGraphicsEffect(None)
        self._animar(ef, b"opacity", 0.0, 1.0, ms, quitar)

    def aparecer(self, ventana: QWidget) -> None:
        """Fundido al abrir una ventana o diálogo. Llamar justo después de show()."""
        ms = self._dur("ventana")
        if not ms:
            ventana.setWindowOpacity(1.0)
            return
        ventana.setWindowOpacity(0.0)
        self._animar(ventana, b"windowOpacity", 0.0, 1.0, ms, lambda: ventana.setWindowOpacity(1.0))

    def cambiar_tema(self, ventana: QWidget, aplicar) -> None:
        """Aplica el estilo nuevo al instante y funde encima una foto del anterior."""
        ms = self._dur("tema")
        if not ms or not ventana.isVisible():
            aplicar()
            return
        foto = ventana.grab()
        aplicar()
        capa = QLabel(ventana)
        capa.setAttribute(Qt.WA_TransparentForMouseEvents)
        capa.setPixmap(foto)
        capa.setGeometry(ventana.rect())
        capa.show()
        capa.raise_()
        ef = QGraphicsOpacityEffect(capa)
        ef.setOpacity(1.0)
        capa.setGraphicsEffect(ef)
        self._animar(ef, b"opacity", 1.0, 0.0, ms, capa.deleteLater)
