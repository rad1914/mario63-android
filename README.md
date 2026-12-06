# mario63-android — Super Mario 63 (SWF) corriendo offline en Android

El fan-game **Super Mario 63** (SWF de Flash, AVM1/ActionScript 2) empaquetado como app
Android nativa que corre **sin internet**: un solo APK, el juego completo adentro.

- **Paquete:** `com.rad.supmario63` · actividad `MainActivity`
- **Motor:** [ruffle-web 0.8.0](https://ruffle.rs) (motor Flash en Rust → WebAssembly) dentro de un `WebView`, con teclado en pantalla
- **El SWF viaja idéntico, byte por byte** (sha256 `ffce8a27cb0132f301a507304064e8e74fce9baae861dd8de0b70b1d7b90e743`)
- **Sin Gradle, sin AndroidX, sin NDK:** `aapt2 → javac → d8 → zipalign → apksigner` (todo en `env/android-sdk`, Java 17)
- **Sin archivos nativos** → el mismo APK sirve para arm64/armv7/x86_64

## Construir

```sh
cd app-web
sh build.sh            # -> ../artifacts/super-mario-63-ruffle-web.apk  (~1 min)
sh ../scripts/verify-webview-apk.sh   # verificación estructural (exit 0)
```

Requisitos en la máquina: Java 17 (`/usr/lib/jvm/java-17-openjdk`) y
`env/android-sdk` (cmdline-tools, platforms/android-34, build-tools/34.0.0), que
**no** está versionado (ver `.gitignore`).

## Controles

Teclado físico/gamepad: flechas, **C**/Espacio salto, **X** giro, **Z** FLUDD, **P** pausa, `+`/`-` zoom.
El juego no trae código táctil, así que la app dibuja un pad en pantalla
(revamp v1.0.5): d-pad cruzado a la izquierda, clúster A JUMP / B SPIN / C FLUDD
a la derecha, MENU y zoom arriba, con *multi-touch* por puntero (d-pad + salto a
la vez), haptics y toggle del pad.

## Por qué NO Adobe AIR (que fue el primer intento)

El juego es 100% ActionScript 2 y el perfil `mobileDevice` de AIR (obligatorio
para APK) **no ejecuta AS2**: en el teléfono no corría ni un `stop()`, ni la
navegación de escenas, y la línea de tiempo de 24 cuadros se veía toda amontonada.
Decisión completa con evidencia: `DECISIONS.md`.

## Estado honesto

Verificado: estructura del APK (firmas v1+v2+v3, zipalign, SWF intacto), pruebas
de red del servidor local, captura en Chromium real (motor hermano del WebView)
mostrando la pantalla de carga del juego. **NO verificado: juego en dispositivo
real** — nunca hubo un teléfono conectado a esta máquina; la validación final es
del usuario.

## Documentación

| archivo | contenido |
|---|---|
| **`README-TECNICO.md`** | **README técnico detallado: arquitectura, pad, build, servidor, guardado, verificación, publicación, seguridad, límites** |
| `reports/FINAL.md` | reporte final consolidado |
| `reports/FIX-scenes.md` | por qué AIR no servía (bug "todas las escenas a la vez") |
| `reports/FIX2-http-headers.md` | bug de cabeceras HTTP del servidor local |
| `CONTRACT.md` | el trabajo original: objetivo, ambiente, rutas evaluadas |
| `DECISIONS.md` | decisiones con evidencia (AIR rechazado, Ruffle elegido, empaquetado canónico) |
| `STATUS.md` | bitácora cronológica |
| `evidence/` | capturas y análisis (los crudos grandes van en `.gitignore`) |
| `host-test/` | arnés que corre el `LocalHttpServer.java` REAL fuera del teléfono |

Créditos del juego: **runouw** / Newgrounds (fan-game). Este repo solo contiene
el empaquetado técnico para uso personal, no el juego original como obra propia.