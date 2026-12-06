# mario63-android — README técnico

**Qué es:** el fan-game *Super Mario 63* (SWF de Flash, 100 % AVM1/ActionScript 2)
empaquetado como app Android **offline**: un solo APK, el juego completo adentro,
sin internet y sin Adobe AIR.

**Qué no es:** este repo no es el juego como obra propia. Contiene el
empaquetado técnico para uso personal: el SWF original viaja **byte por byte
idéntico** (sha256 `ffce8a27cb0132f301a507304064e8e74fce9baae861dd8de0b70b1d7b90e743`)
y el pad táctil es nuestro. El juego original es de **runouw** / Newgrounds.
El repo es **privado** por esa razón (decisión documentada en `STATUS.md`).

---

## 1. Cabeza y cola: cómo corre el juego en el teléfono

```
APK (super-mario-63-ruffle-web.apk)
└── MainActivity.java            pantalla completa horizontal, inmersivo,
      │                          WebView sobre http://127.0.0.1:8765
      ├── LocalHttpServer.java   servidor HTTP local (loopback) que sirve
      │     └── assets/www/      los assets con los MIME correctos
      │           ├── index.html      página del pad + reproductor ruffle
      │           ├── ruffle/         ruffle.js + 2 wasm + licencias (sin tocar)
      │           └── super-mario-63.swf   el juego (15 MB, intacto)
      └── SaveBridge             puente JS→Java para espejar el guardado
```

La app es una Activity ordinaria. En vez de abrir el SWF con `file://` (que **no
puede** hacer streaming de WebAssembly ni sirve los MIME types que Ruffle pide),
arrancamos un servidor HTTP en el mismo teléfono atado a `127.0.0.1` y el WebView
carga `http://127.0.0.1:8765/index.html`. Ahí vive la página con el jugador
**ruffle-web 0.8.0** (motor Flash escrito en Rust → compilado a WebAssembly),
que es justo el intérprete AVM1/AS2 que a AIR Android le falta.

### Por qué no Adobe AIR (el primer intento, que se quedó en `app/`)

El perfil `mobileDevice` de AIR (obligatorio para APK) **no ejecuta
ActionScript 2**: en el teléfono no corría ni un `stop()`. El juego era 100 % AS2,
así que la línea de tiempo de 24 cuadros se veía toda amontonada (el bug
"todas las escenas a la vez" que reportó el usuario). Ruffle sí interpreta AVM1.
Evidencia completa: `reports/FIX-scenes.md`, decisión: `DECISIONS.md`.

---

## 2. Mapa de archivos

| archivo | rol |
|---|---|
| `app-web/src/com/rad/supmario63/MainActivity.java` | Activity: WebView full-screen landscape, modo inmersivo, pasa teclado físico/gamepad al juego, inyecta `SaveBridge` |
| `app-web/src/com/rad/supmario63/LocalHttpServer.java` | servidor estático loopback: responde con `text/javascript`, `application/wasm`, `application/x-shockwave-flash`, etc. **puerto fijo 8765** |
| `app-web/assets/www/index.html` | la página: reproductor Ruffle + todo el pad táctil (un archivo, sin dependencias) |
| `app-web/assets/www/ruffle/*` | ruffle-web 0.8.0 sin modificar: `ruffle.js`, los dos wasm oficiales, licencias |
| `app-web/assets/www/super-mario-63.swf` | el juego, byte-idéntico al original |
| `app-web/build.sh` | build de una sola pieza (ver §4) |
| `app-web/AndroidManifest.xml` | manifiesto; aquí vive la versión (versionCode/Name) |
| `app-web/res/drawable/ic_launcher.xml` | icono vectorial |
| `scripts/verify-webview-apk.sh` | verificación estructural del APK sin teléfono |
| `host-test/` | arnés que corre el `LocalHttpServer.java` **real** fuera del teléfono (ver §6) |
| `reports/` | los informes por bug/feature (FIX-scenes, FIX2, PAD-1.0.x) |
| `STATUS.md` | bitácora cronológica de todo el proyecto |
| `CONTRACT.md`, `DECISIONS.md` | el encargo original y las decisiones con evidencia |
| `app/` | el intento AIR **abandonado** (se queda como referencia, no se construye) |

---

## 3. El pad táctil (el corazón de la app)

El SWF no trae ni una línea de código táctil: lee **teclado**. La página dibuja
los controles y dispara `KeyboardEvent`s reales sobre el elemento
`ruffle-player`, con los *virtual key codes* que el juego consulta con
`Key.isDown(...)`.

### Cómo dispara teclas un botón

Cada botón es un `<div class="btn">` con atributos `data-key`, `data-key2`,
`data-key3` (un botón puede mandar hasta 3 teclas a la vez). `keysOf()` las lee;
`press()` manda `keydown` de todas y las guarda por `pointerId`; el
`pointerup`/`pointercancel` se escuchan **a nivel ventana** (seguridad
anti-teclas-pegadas de la v1.0.6): si el dedo se sale del botón, la tecla igual
se suelta. Cada evento lleva `key` y `code` (`KeyC`, `ShiftLeft`, `ArrowUp`…)
para que Ruffle las mapee igual en cualquier WebView.

### Mapa completo de controles (verificado contra el AS2 del juego)

Todo se verificó leyendo el código descompilado del SWF
(`evidence/gen3_ffdec/export/scripts/`), no se adivinó:

| control | teclas que manda | qué hace en el juego | fuente en el AS2 |
|---|---|---|---|
| **A JUMP** | `C`(67) + `Space`(32) + `ArrowUp`(38) | saltar; `ArrowUp` es la misma tecla del stick arriba: front-flip con velocidad, puertas, mirar arriba | `frame_2/DoAction_2.as:214`, `DefineSprite_1105/frame_1/DoAction.as:175` |
| **FLUDD** | `C`(67) + `Space`(32) | rociar — **cada tobera (H flotar / R cohete / T turbo) vive en la tecla de salto**, por eso va pegada a JUMP | `frame_4/DoAction.as:133/664/755` |
| **▼ DOWN** | `ArrowDown`(40) | la tecla abajo que el joystick dejó de mandar en v1.0.13; `_root.KeyDOWN()`, y el scroll de vista la lee | `frame_2/DoAction_2.as:118-133`, `frame_5/DoAction.as:235` |
| **B SPIN** | `X`(88) | giro | `frame_4/DoAction.as:648` |
| **⇧ NOZZLE** | `Shift`(16) | cambiar tobera FLUDD (edge-triggered) | `frame_4/DoAction.as:55` |
| **USE** | `Z`(90) | hablar / leer letreros / saltar texto | `DefineSprite_1013_CodedSign:8` y otros |
| **MENU** | `P`(80) | pausa | `frame_2/DoAction_2.as:246` |
| **+ / −** | `=`(187) / `-`(189) | zoom de cámara | `frame_2/DoAction_2.as:222/230` |

**Joystick flotante** (mitad izquierda): aparece donde tocas; la perilla sigue al
dedo 1:1 con radio máximo 56 px, zona muerta 24 px, umbral por eje 0.22 para
diagonales, y manda flechas 37/38/39/40 (8 direcciones digitales). Desde
**v1.0.13 la dirección "abajo" manda ninguna tecla** (pedido del usuario): la
perilla se sigue moviendo, no llega `ArrowDown`. Desde **v1.0.14** el "abajo" se
recupera con el botón **▼ DOWN** del arco.

**Diseño del arco (v1.0.14):** rejilla de dos columnas colgada del borde
inferior derecho, agrupada por frecuencia de uso — calientes abajo
(FLUDD | A JUMP), templadas al medio (▼ DOWN | B SPIN), frías arriba
(⇧ NOZZLE | USE). El pulgar **abanica** desde el rincón en vez de recorrer la
diagonal larga de v1.0.12. Sin traslapes en layout grande ni en ≤620 px
(verificado numéricamente), y arregla de paso un roce de 2 px que traía v1.0.12.

**Chip HIDE** (arriba a la izquierda, siempre visible): es la única forma de
esconder todo lo táctil; al esconder suelta también las teclas que estén
presionadas (no queda Mario caminando detrás de la cortina). El doble toque
sobre el juego se eliminó en v1.0.12 porque escondía los controles sin avisar.

Teclado físico o gamepad conectado: funciona y es la opción más fiel.

---

## 4. El build: sin Gradle, sin AndroidX, sin NDK

`sh app-web/build.sh [salida.apk]` (~1 minuto), ocho pasos:

1. **keytool**: crea el keystore `third_party/mario63-keystore.p12` si no existe
   (CN=Rad, RSA-2048, alias `supmario63`); la contraseña se lee del archivo
   **gitignored** `third_party/mario63-keystore.pass`.
2. **aapt2 compile**: recursos (`res/`).
3. **aapt2 link**: manifiesto + recursos + **assets canónicos** (`-A` deja las
   entradas como `assets/www/...`, que es donde el `AssetManager` las busca).
   *Aquí se aprende la lección de la v1.0.4: meter `www/*` sin el prefijo
   `assets/` hacía que en el teléfono todo diera 404 mientras en host funcionaba.*
4. **javac** contra `android.jar` (Java 17, bytecode Java 8). Java 27 **no**
   sirve (las herramientas del SDK lo rechazan).
5. **d8**: clases → `classes.dex`.
6. **aapt2 add**: mete el dex en el APK (STORED, alineado a página).
7. **zipalign**: alineación 4 bytes.
8. **apksigner**: firma v1 + v2 + v3.

Requisitos en la máquina: `env/android-sdk` (cmdline-tools,
platforms/android-34, build-tools/34.0.0) y `/usr/lib/jvm/java-17-openjdk`.
Nada de eso está versionado (`.gitignore` lo excluye; se re-obtiene con el script
de `env/`). Como **no hay código nativo**, el mismo APK corre en arm64, armv7 y
x86_64.

Detalle de versiones: `app-web/AndroidManifest.xml` **declara**
`versionCode`/`versionName`; `aapt2 link` no pisa un manifiesto que ya los trae
(por eso la v1.0.11 salió como 111 por error de proceso).

---

## 5. El servidor local y el guardado

**Puerto fijo 8765** (con fallback 8766-8772). Antes era aleatorio: el origen
`127.0.0.1:PUERTO` cambiaba en cada arranque, y como Ruffle guarda la partida
en `localStorage` **por origen**, el guardado se perdía al cerrar la app
(bug de la v1.0.11). Con puerto fijo el origen es estable.

Doble capa de persistencia: Ruffle guarda solo (SharedObject "SuperMarioSunshine128SavedFile"
→ localStorage), y `SaveBridge` (Java) espeja ese JSON al almacenamiento privado
de la app — snapshot cada 8 s y en `onPause`, y restaura antes de arrancar el juego.

---

## 6. Verificación sin teléfono (porque nunca hubo uno conectado)

1. **Estructural** — `sh scripts/verify-webview-apk.sh`: integridad zip,
   manifiesto (versión correcta), firma v1+v2+v3, zipalign, las 8 entradas de
   `assets/www/`, y que el **SWF siga teniendo sha256 `ffce8a27…`**.
2. **Servidor real fuera del teléfono** — `host-test/` corre el
   `LocalHttpServer.java` **de verdad** (con clases `android.util.Log` y
   `android.content.res.AssetManager` falsas) sobre un directorio de assets:
   ```
   cd host-test
   JAVA_HOME=/usr/lib/jvm/java-17-openjdk java -cp out com.rad.supmario63.HostServerMain <root-de-assets> 3600000
   ```
3. **Regresión en Chromium real** — `host-test/site/www/test-stuck.html`
   (se copia junto a los assets) prueba la página real contra el servidor real:
   pega eventos de puntero sintéticos y comprueba qué teclas salen. **51/51**
   casos: teclas por botón (K1-K8), joystick (S1-S10, incluido "abajo
   desactivado" y "arriba sigue vivo"), toggle HIDE (T1-T7dbl). Chromium headless:
   ```
   chromium --headless=new --disable-gpu --no-sandbox \
     --dump-dom --virtual-time-budget=15000 http://127.0.0.1:8765/test-stuck.html
   ```
4. **Rebuild reproducible**: cada release pasa build → verify → capturas.

Límite honesto: **la validación final es en dispositivo real**, que no existió
en esta máquina. Chromium es el motor hermano del WebView, no el mismo.

---

## 7. Publicar una versión nueva

```sh
# 1. subir versionName/versionCode en app-web/AndroidManifest.xml
# 2. construir y verificar
sh app-web/build.sh && sh scripts/verify-webview-apk.sh
# 3. commit + push a los DOS remotos (GitLab origin + GitHub)
git push origin main && git push github main
# 4. subir el APK a gofile (guest)
SRV=$(curl -s https://api.gofile.io/servers | python3 -c "import sys,json;print(json.load(sys.stdin)['data']['servers'][0]['name'])")
curl -F "file=@artifacts/super-mario-63-ruffle-web.apk" "https://$SRV.gofile.io/contents/uploadfile"
# 5. anotar en STATUS.md (línea nueva) y commitear
```

GitHub además tiene release con el APK adjunto: recrear el release tras un
force-push de historia (ver §8).

---

## 8. Seguridad (auditoría del 2026-12-05)

* Credenciales **nunca** en el repo: `.gitlab-credentials.env`,
  `.github-credentials.env` y `third_party/mario63-keystore.pass` están en
  `.gitignore` (regla `*.env`) y nunca se committearon.
* Ese día se hizo auditoría de secretos en todos los repos de la máquina y se
  **purificó el historial** de este repo (tokens de evidencia de gofile y la
  contraseña del keystore) con `git filter-repo --replace-text`; force-push a
  GitLab y GitHub, y release recreado y verificado por sha256.
* La rama `main` de GitLab es **protegida**; el force-push se hizo abriendo
  `allow_force_push` temporalmente y cerrándolo después.
* Cronología y hallazgos: `STATUS.md` líneas 59-62.

---

## 9. Historial de versiones

| versión | qué trajo |
|---|---|
| 1.0.1 (gen 3) | el arreglo grande: se abandona AIR, se construye con Ruffle-web en WebView |
| 1.0.2 (FIX2) | cabecera HTTP correcta en `LocalHttpServer` (faltaba la línea en blanco final) |
| 1.0.3 (FIX3) | diagnóstico: log de cada request + autoprueba de assets antes de cargar |
| 1.0.4 (FIX4) | la raíz real: empaquetar assets como `assets/www/*` (canónico) |
| 1.0.5 | rediseño de controles + empaquetado canónico en `build.sh` |
| 1.0.6 | anti-teclas-pegadas (tracking de punteros a nivel ventana), status fijo, cursor circular |
| 1.0.7 | joystick circular **flotante** reemplaza al d-pad |
| 1.0.8 | un chip esconde TODO lo táctil (botones + stick + cursor) |
| 1.0.9 | diff del usuario: safe-area, botones vidrio, tintes, pastilla de status |
| 1.0.10 | A manda C **y** Space (el juego acepta cualquiera para saltar) |
| 1.0.11 | **el guardado por fin persiste**: puerto fijo + espejo a almacenamiento privado |
| 1.0.12 | revamp del pad: etiquetas corregidas (Z no era FLUDD), FLUDD real al lado de JUMP, ⇧ NOZZLE, sin doble-toque-esconder |
| 1.0.13 | el joystick ya no manda "abajo" (pedido del usuario) |
| 1.0.14 | botón **▼ DOWN** + arco reordenado en rejilla cómoda |

---

## 10. Límites conocidos (dichos claro)

* **Sin validación en teléfono real** — nunca hubo uno conectado; la prueba
  visual del juego en dispositivo sigue pendiente y es del usuario.
* Ruffle no es AVM1 perfecto: algunos `attachMovie` con nombres de linkage
  (`5-1Puddle`, `6-6Water`…) loggean "non-registered character", así que
  algunos props de nivel pueden faltar. Título, nivel de atracción y navegación
  de escenas sí se observaron corriendo.
* A manda `ArrowUp`, y en los **menús** del juego esa tecla también mueve la
  selección hacia arriba (riesgo abierto desde v1.0.12).
* 15 MB de SWF + 30 MB de wasm en un WebView es un costo real de memoria en
  teléfonos de gama baja.
</content>