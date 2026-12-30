# Pro Player — guía del proyecto

Reproductor propio de vídeo y música para el móvil (Xiaomi Redmi 13 Pro 5G) y la pantalla del coche (Junsun V9). Pedido por Francisco el 30-dic-2026: «que reproduzca todos los formatos de audio y vídeo».

- **Repositorio (previsto):** https://github.com/ProApks/pro-player
- **Descarga (cuando se publique):** https://github.com/ProApks/pro-player/releases/tag/ultima → `ProPlayer.apk`
- **Estado (30-dic-2026):** código terminado, **sin compilar ni publicar**: falta que Francisco cree el repo. La interfaz está probada en navegador (393×873, 873×393 y 1280×720) y el Java está revisado con tipos simulados, pero **no se ha probado en ningún aparato**.

## 1. Qué hace
| Pestaña | Funciones |
|---|---|
| **Vídeos** | Miniaturas, carpetas, buscar, ordenar y «Seguir viendo» (recuerda dónde ibas en archivos de más de 5 min) |
| **Música** | Canciones, álbumes, artistas y favoritas; aleatorio |
| **Carpetas** | Memoria, SD y USB; elegir archivos a mano (también Drive); abrir un enlace (http, rtsp, .m3u, .m3u8) |
| **Ajustes** | Qué hacer al salir de un vídeo, tamaño de subtítulos, chip de vídeo sí/no, ecualizador, volumen hasta 200 %, 6 colores, actualización |

**Reproductor:** ⏮ −10 ⏯ +10 ⏭, pistas de audio y subtítulos (y cargar un .srt), retraso de audio y subtítulos, formato de imagen, velocidad 0,5–3×, solo audio, ventanita (Android 8+), bloquear, apagado automático, repetir y aleatorio.
**Gestos en el vídeo:** un toque = botones; doble toque a los lados = 10 s; doble toque en el centro = pausa; deslizar a los lados = avanzar; arriba/abajo a la derecha = volumen, a la izquierda = brillo.
**Volante y auriculares:** MediaSession de Android. Si Pro Maps habla, baja el volumen; si llaman, pausa y luego sigue; si se pone Pro Radio, se para.

## 2. Formatos
Motor **libVLC 3.6.5** (`org.videolan.android:libvlc-all`, licencia LGPL 2.1): trae sus propios decodificadores. Las extensiones que salen en Carpetas están en `Library.java` (`VIDEO` y `AUDIO`).
**No puede con:** archivos con DRM (Netflix, Prime, descargas de Spotify…) ni archivos dañados. Un 4K HEVC/AV1 puede ir a tirones en la Junsun (Snapdragon 625): es límite del chip.

## 3. Cómo está hecho
| Archivo | Qué contiene |
|---|---|
| `Player.java` | El reproductor (uno para toda la app): cola, abrir, pistas, ecualizador, foco de audio, posición guardada |
| `PlayerService.java` | Segundo plano, notificación y mandos |
| `Library.java` | Biblioteca de Android, carpetas y USB, miniaturas |
| `MainActivity.java` | Vídeo (`VLCVideoLayout`) debajo y WebView transparente encima; puente `Android.*`; ventanita; permisos |
| `Updater.java` / `InstallReceiver.java` | Actualizaciones desde la release «ultima» (receptor no accesible para otras apps) |
| `assets/` | `index.html`, `style.css`, `app.js` (interfaz), letra DM Sans (OFL) |

Paquete `es.proplayer.app`, minSdk 23, targetSdk 34, solo ARM (arm64 y armv7).
**Firma:** `app/pro-player.jks`, alias `proplayer`, contraseña `proplayer2026`. **No cambiarla nunca.**

## 4. Publicar una versión nueva
Escribir las novedades en `CAMBIOS.txt`, commit y push a `main`. GitHub Actions compila, firma y publica `ProPlayer.apk` + `version.txt` en «ultima». La versión se numera sola (`1.0.<nº>`).

## 5. Decisiones
- **libVLC y no Media3** (lo que usa Pro Radio): Media3 depende de los decodificadores de cada aparato y no abre AVI/DivX, WMA, RMVB, APE…
- **Permisos:** solo lectura de vídeo y música. «Acceso a todos los archivos» es opcional (pestaña Carpetas en Android 11+). Sin acceso a notificaciones ni accesibilidad (Play Protect).
- **Código Pro:** no lo lleva en la primera versión.
- **Vídeo en marcha:** la app no sabe si el coche se mueve. Para conducir está «Solo audio».

## 6. Ideas pendientes (no pedidas)
Listas de reproducción propias, Código Pro (favoritas y por dónde ibas), carpetas de red (SMB/DLNA), carátula y título en la tarjeta Música de Pro Inicio, manejo con mando para el stick de TV.
