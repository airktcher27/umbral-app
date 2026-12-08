# Umbral

Modos de estudio y juego con bloqueo de distracciones. Parte de las *Apps de Mateo*.

- **Fase 1 · celular (Android)**: esta versión.
- Fase 2 · programa para Windows (teclas, ventanas, bloqueo de apps y sitios), sincronizado con el celular.
- Fase 3 · conexiones con Semestre e Inicio.

## Qué hace (Android)

- **Modos** (Estudio, Juego y los que crees): cada uno con sus apps y sitios bloqueados y sus horarios.
- **Bloqueo** con el servicio de accesibilidad: si abres algo bloqueado, Umbral te manda al inicio y muestra la pantalla de bloqueo. Los sitios se reconocen leyendo la barra de direcciones de Chrome, Brave, Edge, Firefox, Samsung Internet, Opera, Vivaldi, Kiwi y DuckDuckGo.
- **Freno**: salir de un modo, cambiarlo, editarlo mientras está activo o abrir algo bloqueado exige esperar (1 minuto por defecto). Si sales de la pantalla, la cuenta vuelve a empezar.
- **«Solo 5 minutos»**: un pase con freno que queda en el registro, con si volviste a tiempo o Umbral tuvo que cerrarlo.
- **Registro** de los últimos 7 días: tiempo en cada modo, intentos bloqueados, pases y salidas antes de tiempo.
- **Widget**, **mosaico de ajustes rápidos** y aviso fijo con botón Salir.
- Los cinco estilos del sistema de diseño (Sereno, Daylight, Panel, Gatitos y Tinta) en claro, oscuro y Negro.

Todo se queda en el celular; la app no usa internet.

## Instalar

1. Descarga `Umbral-x.y.z.apk` de [Releases](../../releases) en el celular e instálalo (permite instalar desde el navegador si lo pide).
2. Abre Umbral y sigue la tarjeta «Activa el bloqueo»: primero *Permitir configuración restringida* en la info de la app, luego activa **Umbral · bloqueo** en Accesibilidad.

## Compilar

GitHub Actions compila en cada push a `main` (el APK queda como artefacto) y publica una versión al crear una etiqueta `vX.Y.Z` que coincida con `versionName` en `app/build.gradle.kts`.
La llave de firma está en los secretos del repo (`UMBRAL_KEYSTORE`, `UMBRAL_KS_PASS`); sin ellos se firma con la de depuración, que cambia en cada compilación.

## Licencias

Fuentes bajo SIL Open Font License (ver `licencias/`). El gato es una ilustración de una colección de uso libre.
