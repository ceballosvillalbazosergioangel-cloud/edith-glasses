# E.D.I.T.H. Glasses — app desde cero para los lentes Hey Cyan

App Android construida desde cero con interfaz limpia estilo Meta View:
tema claro, secciones (Devices, Galería, En vivo, Ajustes), barra
"Pregúntale a E.D.I.T.H...." con botón Talk.

## Qué hace (esta versión)

- **Interfaz estilo Meta View**: tema claro, pantalla Devices con tarjeta de
  los lentes (ilustración, nombre, estado Bluetooth), chips rápidos
  (Vista en vivo / Hablar / Galería), vista previa de la galería, barra
  inferior con "Pregúntale a E.D.I.T.H...." + botón Talk azul, y navegación
  inferior por secciones: Devices, Galería, En vivo, Ajustes.
- **Conversación de voz con E.D.I.T.H.**: botón Talk → graba con el
  micrófono que elijas → Gemini responde con la personalidad de E.D.I.T.H.
  (prompt incluido) → la respuesta se escucha por la bocina de los lentes
  (Bluetooth estándar) y también se muestra en pantalla. La barra de
  pregunta también acepta preguntas por texto.
- **Voz Aria (ElevenLabs)**: si pegas tu llave de ElevenLabs en Ajustes, la
  respuesta se genera con la voz Aria (multilingual, español natural) y se
  reproduce por la bocina de los lentes. Sin llave, usa la voz del sistema.
- **Vista en vivo (casi en vivo)**: pestaña En vivo → Conectar. La app se
  conecta a los lentes por Wi-Fi Direct, lee su servidor de medios
  (`/files/media.config`) y descarga la foto más reciente cada ~1.5 s para
  mostrarla en pantalla. Toma una foto con el botón de los lentes y aparece
  aquí en segundos. Botón "Guardar foto" para guardar el marco actual.
- **Rescate de medios**: desde la pestaña En vivo, "Descargar todos los
  medios a la galería" baja todas las fotos/videos de los lentes a
  DCIM/CyanBridge (protocolo Wi-Fi Direct HTTP documentado en CyanBridge).
- **Selector de micrófono** (Ajustes → Micrófono):
  - *Lentes / Bluetooth*: deja que Android use el micrófono de los lentes.
  - *Teléfono*: fuerza el micrófono integrado del celular.
  - *Externo (USB)*: usa un micrófono USB conectado; si no hay, regresa al del celular.
  - La bocina de los lentes sigue reproduciendo la respuesta.
- **Galería** (pestaña Galería): miniaturas de fotos y videos recientes del
  teléfono, incluidos los rescatados de los lentes. Toca uno para abrirlo.
- **Conectividad** (Ajustes → Conectividad): estado del audio Bluetooth
  (A2DP/HEADSET), dispositivos emparejados y acceso directo a los ajustes
  de Bluetooth.
- **Ajustes de cámara** (Ajustes → Cámara): calidad de foto (Instantánea →
  Detallada) y duración de video (15 s → 12 min). Se guardan en el teléfono.
- **Auto-descarga tras grabar** (Ajustes → Descargas): interruptor que guarda
  tu preferencia.
- **Llaves**: Gemini y ElevenLabs se capturan en Ajustes → Acerca de (se
  guardan solo en el teléfono). Sin llave de Gemini, la app te avisa antes de grabar.
- **Firma estable**: el APK se firma con una llave propia
  (`keystore/edith-glasses.p12`), así las actualizaciones se instalan encima
  de la versión anterior sin desinstalar.

## Límites honestos (importante)

- **Esta VM no tiene Java ni Android SDK**, así que ninguna app Android se puede
  compilar aquí — ni esta ni el fork de CyanBridge. El APK se arma en la nube
  con GitHub Actions (ver abajo).
- **Vista en vivo = casi en vivo, no video continuo.** Los lentes Hey Cyan no
  transmiten video en vivo: capturan foto/video y lo sirven por Wi-Fi Direct
  (confirmado en la documentación de CyanBridge: la vista previa en vivo solo
  existe para Mentra Live / TuneBuds / EyeVue). Esta app descarga la última
  captura cada ~1.5 s y la muestra; es lo más cercano a "ver lo que ve la
  cámara" que el hardware permite sin grabar ni descargar manualmente.
- **Modo transferencia**: para conectar por Wi-Fi Direct, los lentes deben
  estar en modo transferencia. Entrar a ese modo usa el protocolo BLE del SDK
  del fabricante (el que usa CyanBridge); esta app desde cero no incluye ese
  SDK, así que detecta el servidor de medios cuando ya está activo — ábrelo
  desde CyanBridge o la app oficial Hey Cyan y luego toca Conectar aquí.
- **La resolución del video la fija el firmware de los lentes**; no hay comando
  para cambiarla. La calidad de foto sí se puede subir (Detallada).
- **La batería de los lentes** no se puede leer sin el protocolo BLE; la
  tarjeta de los lentes solo muestra el estado Bluetooth estándar.
- **El disparador confiable** para hablar sigue siendo el botón físico de los
  lentes; el "hey cyan" lo maneja la app oficial.
- **La IA es la réplica** (personalidad E.D.I.T.H.), porque E.D.I.T.H. no tiene
  API. La voz Aria requiere tu propia llave de ElevenLabs (gratis con límite
  de caracteres); sin llave se usa la voz del sistema.
- La salida de audio sigue la ruta por defecto de Android: con los lentes
  conectados como audífonos Bluetooth, la respuesta sale por su bocina.
- **Nota de seguridad**: la llave de firma del APK y su contraseña viven en
  `keystore/` y `gradle.properties` dentro del proyecto. Es una app personal
  sideloaded; si el repo se hace público, cualquiera con esa llave podría
  firmar actualizaciones. Guárdala bien y no la compartas.

## Cómo compilar (en tu PC)

1. Instala Android Studio (incluye el JDK y el SDK).
2. Abre la carpeta `edith-glasses-app/` en Android Studio.
3. Espera a que Gradle sincronice (descarga las dependencias).
4. Conecta tu realme por USB con depuración USB activada, o usa un emulador.
5. Pulsa Run (▶). El APK se instala directo en el teléfono.
   - Para generar el APK sin instalar: `JAVA_HOME=/opt/android-studio/jbr ./gradlew assembleDebug`
     (en Windows usa la ruta del JBR de tu instalación) y queda en
     `app/build/outputs/apk/debug/`.

## Cómo compilar SIN PC (desde el teléfono, con GitHub Actions)

GitHub compila el APK en su nube gratis. Solo necesitas una cuenta de GitHub
(gratis) y tu teléfono con navegador.

1. Entra a [github.com](https://github.com) en Chrome (no en la app) y crea un
   repositorio nuevo, por ejemplo `edith-glasses`.
2. En el repo: **Add file → Upload files** y sube el archivo
   `edith-glasses-app.zip` a la raíz del repo. Commit.
3. Crea el archivo de compilación: **Add file → Create new file**, en el nombre
   escribe `.github/workflows/build-apk.yml` y pega el contenido del archivo
   `.github/workflows/build-apk.yml` de este proyecto (está comentado arriba).
   Commit.
4. Ve a la pestaña **Actions** del repo. Se lanza sola la compilación (o dale a
   **Run workflow**). Tarda unos minutos.
5. Cuando termine (palomita verde), entra a la ejecución → sección
   **Artifacts** → descarga `edith-glasses-debug` (es un zip).
6. Descomprime el zip en el teléfono e instala el `app-debug.apk`
   (permite "instalar apps desconocidas" una vez).

El APK generado es de depuración: está firmado con la llave de depuración de
GitHub, se instala normal en tu realme.

## Cómo usarla

1. Abre la app → Ajustes → **Acerca de** → pega tu llave de Gemini (gratis en
   Google AI Studio) y guarda.
2. Ajustes → **Micrófono** → elige *Teléfono* si el de los lentes se escucha mal.
3. Conecta los lentes por Bluetooth.
4. Toca el botón **Talk**, habla, y la respuesta sale por la bocina de los lentes.
5. Para la vista en vivo: pestaña **En vivo** → activa el modo transferencia
   desde CyanBridge o la app oficial → **Conectar**. Toma fotos con el botón
   de los lentes y aparecerán en pantalla casi al instante.

## Estructura

| Archivo | Qué es |
|---|---|
| `app/src/main/java/com/edith/glasses/MainActivity.kt` | Permisos y entrada |
| `app/src/main/java/com/edith/glasses/ui/EdithApp.kt` | Toda la interfaz (pantallas y navegación) |
| `app/src/main/java/com/edith/glasses/media/GlassesLink.kt` | Wi-Fi Direct + HTTP: vista en vivo y rescate de medios |
| `app/src/main/java/com/edith/glasses/audio/Settings.kt` | Preferencias y resolución de micrófono |
| `app/src/main/java/com/edith/glasses/audio/VoiceAssistant.kt` | Graba, pregunta a Gemini, habla la respuesta |
| `app/src/main/java/com/edith/glasses/ai/GeminiClient.kt` | Llamada a Gemini + prompt de E.D.I.T.H. |
| `app/src/main/java/com/edith/glasses/ai/ElevenLabsClient.kt` | Voz Aria vía ElevenLabs (MP3) |
| `keystore/edith-glasses.p12` | Llave de firma estable para actualizar sin desinstalar |
