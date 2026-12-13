# Umbral

Modos de estudio y juego con bloqueo de distracciones. Parte de las *Apps de Mateo*.

- **Fase 1 · celular (Android)**: hecha.
- **Fase 2 · programa para Windows** (carpeta `windows/`), sincronizado con el celular: hecha.
- **Fase 3 · conexiones**: hecha.
  - **Tarjeta en Inicio**: modo activo (y para qué tarea), tiempo de hoy por modo, intentos bloqueados y pases. El celular y el PC publican un resumen cifrado por ntfy (solo cuando cambia, como mucho cada 10 min) e Inicio lo lee.
  - **«Estudiar esto»** en las tareas de Semestre y en las notas de Notas: activa Estudio o Concentración en los dos equipos con el nombre de la tarea, que queda en el registro.
  - Las apps web usan `js/umbral.js` (el mismo archivo en las tres) y el código de enlace se pega una sola vez: lo comparten porque viven en el mismo sitio.

Modos que vienen de fábrica, con los mismos ids en los dos equipos:
**Estudio** (redes, YouTube, Steam y juegos), **Concentración** (lo de Estudio más Discord) y **Juego** (sin bloqueos).

## Qué hace (Android)

- **Modos** (Estudio, Juego y los que crees): cada uno con sus apps y sitios bloqueados y sus horarios.
- **Bloqueo de apps sin accesibilidad** (desde la 0.4.0): «Acceso a datos de uso» para saber qué app está al frente y «Mostrar sobre otras apps» para tapar lo bloqueado. Así las apps de bancos (Nu y otras) no se niegan a abrir.
- **Sitios, opcional**: si activas el servicio de accesibilidad «Umbral · sitios», lee la barra de direcciones de Chrome, Brave, Edge, Firefox, Samsung Internet, Opera, Vivaldi, Kiwi y DuckDuckGo. Mientras esté activo, algunos bancos se niegan a abrir.
- **Freno**: salir de un modo, cambiarlo, editarlo mientras está activo o abrir algo bloqueado exige esperar (1 minuto por defecto). Si sales de la pantalla, la cuenta vuelve a empezar.
- **«Solo 5 minutos»**: un pase con freno que queda en el registro, con si volviste a tiempo o Umbral tuvo que cerrarlo.
- **Registro** de los últimos 7 días: tiempo en cada modo, intentos bloqueados, pases y salidas antes de tiempo.
- **Widget**, **mosaico de ajustes rápidos** y aviso fijo con botón Salir.
- Los seis estilos del sistema de diseño (Sereno, Daylight, Panel, Gatitos, Tinta y Sobrio) en claro, oscuro y Negro. Sobrio tiene 12 tonos (Ajustes → Tono).
- **Movimiento** (desde la 0.5.0): Ajustes → Movimiento: Según el sistema, Completo, Suave o Apagado. Completo: los colores pasan de uno a otro al cambiar de estilo, las pestañas entran con un fundido y un leve desplazamiento, las tarjetas se hunden un poco al tocarlas. Suave: solo fundidos cortos. Apagado: nada se mueve. «Según el sistema» se apaga si Android tiene quitadas las animaciones.

Todo se queda en el celular. Solo usa internet si activas la sincronización con el PC.

## Windows (`windows/`)

Programa de bandeja en PySide6, con los mismos seis estilos (Sobrio con sus 12 tonos y barra lateral oscura).

- **Movimiento** (desde la 0.5.0): Ajustes → Movimiento, con las mismas cuatro opciones. Fundidos de 200 ms o menos al cambiar de página, al abrir la ventana y los diálogos, y al cambiar de estilo o tono. Nada espera a que terminen. La pantalla de bloqueo no lleva fundido: tapa al instante. «Según el sistema» se apaga si Windows tiene apagados los efectos de animación.

- **Teclas globales**: Ctrl+Alt+E (Estudio), Ctrl+Alt+C (Concentración), Ctrl+Alt+J (Juego), Ctrl+Alt+S (salir). Se cambian en Modos y Ajustes.
- **Bloqueo de programas y juegos**: minimiza el programa y lo tapa con la pantalla de bloqueo. «Bloquear juegos» reconoce Steam, Epic, Riot, Battle.net, EA, Ubisoft, GOG y Xbox, y todo lo que esté en sus carpetas de juegos.
- **Sitios**: lee la barra de direcciones de los navegadores de la familia Chrome (Chrome, Edge, Brave, Opera, Vivaldi, Thorium, Arc…) y Firefox (Firefox, Zen, Floorp, LibreWolf, Waterfox) con UI Automation, sin administrador. Si no puede leerla, reconoce el sitio por el título de la pestaña (YouTube, Instagram, TikTok, Reddit, Facebook, Twitch, X, Threads, Discord).
- **Ventanas por modo**: «Guardar disposición actual» en cada modo; al activarlo abre lo que falte y pone cada ventana en su sitio.
- **Freno, pases y registro**: iguales que en el celular.
- **Sincronización**: Ajustes → Celular. Crea un código `umbral1|tema|clave` y pégalo en el celular (Ajustes → Sincronización). Los mensajes van por ntfy.sh cifrados con AES-256-GCM (llave PBKDF2 de tu clave); solo se sincroniza activar y salir de un modo.

Instalar: ejecuta `windows\instalar.bat` (necesita Python 3.11–3.13). Crea el entorno, un acceso en el menú Inicio y el arranque con Windows en la bandeja. Para abrirlo a mano: `windows\Umbral.bat`.

## Instalar

1. Descarga `Umbral-x.y.z.apk` de [Releases](../../releases) en el celular e instálalo (permite instalar desde el navegador si lo pide).
2. Abre Umbral y sigue la tarjeta «Activa el bloqueo»: primero *Permitir configuración restringida* en la info de la app, luego activa **Umbral · bloqueo** en Accesibilidad.

## Compilar

GitHub Actions compila en cada push a `main` (el APK queda como artefacto) y publica una versión al crear una etiqueta `vX.Y.Z` que coincida con `versionName` en `app/build.gradle.kts`.
La llave de firma está en los secretos del repo (`UMBRAL_KEYSTORE`, `UMBRAL_KS_PASS`); sin ellos se firma con la de depuración, que cambia en cada compilación.

## Licencias

Fuentes bajo SIL Open Font License (ver `licencias/`; Plus Jakarta Sans para Sobrio). La paleta Sobrio viene de `diseno-apps` 1.0.0 (`windows/umbral/sobrio_qt.py` y `SobrioColores.kt`, copias sin editar). El gato es una ilustración de una colección de uso libre.
