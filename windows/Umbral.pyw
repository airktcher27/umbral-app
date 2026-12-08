"""Umbral para Windows. Ábrelo con Umbral.bat o desde el menú Inicio."""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

from umbral.ventana import main  # noqa: E402

if __name__ == "__main__":
    main()
