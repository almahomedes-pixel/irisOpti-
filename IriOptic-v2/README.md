# IriOptic v2

Lanzador de Minecraft Bedrock con motor de shaders (libSphynix.so), zoom, medidores de FPS/CPU/GPU,
menú nuevo y visor del registro del motor. Reconstrucción limpia en Kotlin.

## Qué cambió respecto a la primera reconstrucción
* **Versiones exactas** de todas las librerías: salen del META-INF del APK original (Compose 1.10.4, activity 1.11.0,
  lifecycle 2.9.4, fragment 1.8.9, material 1.13.0, OkHttp 5.1.0, games-v2 22.0.0...), así que existen en Maven.
* `build.sh` compila y, si falla, imprime solo los errores y deja `build.log`.
* `tools/doctor.sh` comprueba Java, SDK, wrapper, libs nativas y el jar del juego antes de compilar.
* `tools/extract-game-classes.sh` más robusto (3 fuentes para dex2jar y verificación de clases clave).
* Workflow de **GitHub Actions** (`.github/workflows/build.yml`) para compilar sin Codespaces y bajar el APK.
* Nuevo: aviso si tu Minecraft no es una versión que el motor menciona (1.26.52 / 1.26.62), y visor/compartir del
  registro del motor en la pantalla de inicio.
* Menú de shaders rediseñado (tu imagen de referencia) + FPS/CPU/GPU/temperatura/RAM + HUD en el juego.

## Compilar (Codespaces)
```bash
./setup.sh                                          # SDK 36 + wrapper (una vez)
tools/extract-game-classes.sh /ruta/IriOptic_1_0.apk
./build.sh                                          # genera IriOptic-debug.apk
```

## Compilar (GitHub Actions, sin terminal)
1. Repo **privado**. Sube todo el proyecto + `IriOptic_1_0.apk` en la raíz.
2. Pestaña Actions → «Build APK» → Run workflow.
3. Al terminar, descarga el artefacto `apk-y-log`.

## Reglas que no se pueden romper
* Código en el paquete `io.sphynix.client` con esos nombres: `libSphynix.so` exporta `Java_io_sphynix_client_...`.
* `applicationId`/`namespace` = `io.irioptic.app` (el motor usa ese nombre). Desinstala la IriOptic anterior antes
  de instalar esta (firma distinta).
* Sin R8/minify.

## Errores típicos
| Error | Causa | Solución |
|---|---|---|
| `Unresolved reference: mojang` | falta `app/libs/game-classes.jar` | `tools/extract-game-classes.sh` |
| `Could not resolve ...` | sin red o repo bloqueado | reintentar; comprobar red del Codespace |
| `Duplicate class ...` | una librería está dos veces | pásame la línea y quito una |
| `SDK location not found` | falta local.properties | `./setup.sh` |
| `Unsupported class file major version` | Java < 17 | usar JDK 17 |

## Límites conocidos
* Compilado a mano sin poder ejecutar Gradle: pásame `build.log` (o las primeras líneas de error) si algo falla.
* Las órdenes `toggle`, `pack-select`, `rescan`... del menú salen de textos de libSphynix.so, sin verificar. El menú
  avisa si el motor no cambió nada. El botón «Gestor» abre la UI nativa del motor (esa sí funciona).
* La carga de la GPU suele ser «N/D» en Android 10 (el sistema bloquea sysfs).
* El ratón OTG avanzado (`nativeSetOtgMouseEnabled`/`nativeSubmitOtgLookDelta`) no está conectado: se desconocen
  sus tipos de parámetros.
