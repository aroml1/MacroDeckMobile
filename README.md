# MacroDeck Mobile — prototipo 0.4.0

Aplicación Android tipo Stream Deck que intenta presentar el teléfono como teclado Bluetooth HID estándar. El objetivo es controlar Windows 10/11 sin instalar software en el PC.

## Novedades de 0.4.0
- Envío de teclas de teclado HID y secuencias de pasos.
- Controles multimedia HID Consumer Control: reproducir/pausar, detener, pista siguiente/anterior, silenciar y volumen.
- Emparejamiento separado del registro HID: primero registrar, después emparejar desde Windows y volver a pulsar Conectar para enlazar el host emparejado.
- Exportación e importación de perfiles mediante archivos JSON usando el selector de documentos de Android.
- Pomodoro con enfoque de 25 min, descansos de 5 min y descanso largo de 15 min cada cuatro ciclos.
- Persistencia local de macros y perfiles.

## Requisitos de compilación
- Android Studio reciente.
- JDK 17.
- Android SDK Platform 35 y Build Tools correspondientes.
- Gradle 8.9 o compatible con Android Gradle Plugin 8.7.3.
- `minSdk 28` (Android 9); `targetSdk 35`.

## Instalar y probar
1. Descomprime el ZIP.
2. Abre la carpeta `MacroDeckMobile` desde Android Studio.
3. Acepta la sincronización de Gradle.
4. Conecta un teléfono Android físico y pulsa Run, o usa Build > Build Bundle(s) / APK(s) > Build APK(s).
5. En la aplicación, pulsa **Conectar** y concede los permisos Bluetooth solicitados.
6. En Windows 11, abre **Configuración > Bluetooth y dispositivos > Agregar dispositivo > Bluetooth** y selecciona `MacroDeck Keyboard` si aparece.
7. Una vez emparejado, vuelve a MacroDeck y pulsa **Conectar** otra vez para solicitar la conexión al host emparejado.
8. Prueba primero Copiar/Pegar en un campo de texto y después los controles multimedia.

## Limitaciones importantes
- Este proyecto es código fuente. No se ha podido compilar ni probar en un teléfono físico en este entorno; por tanto, todavía no se entrega como APK validado.
- `BluetoothHidDevice` está disponible desde Android 9 (API 28), pero el fabricante puede no exponer el perfil HID de dispositivo. La versión de Android por sí sola no garantiza compatibilidad.
- La conexión requiere que el teléfono y el PC admitan el perfil Bluetooth HID. Algunos teléfonos solo actúan como host/central Bluetooth y no como dispositivo HID.
- Windows puede mostrar nombres de dispositivos distintos o no descubrir el teléfono si el firmware no anuncia el perfil correctamente.
- La app envía teclas y reportes multimedia estándar. No puede acceder directamente al portapapeles de Windows, ejecutar APIs internas de Outlook/WhatsApp ni garantizar acciones dentro de una aplicación que no tenga el foco.
- Ctrl+C y Ctrl+V funcionan como teclas; no equivalen a leer o modificar el portapapeles desde Android.
- Los atajos dependen de la aplicación activa, su versión, el idioma y la distribución del teclado.
- Las secuencias actuales son pasos de combinaciones de teclas predefinidas, con pausas breves. No incluyen escritura arbitraria de texto.
- No se incluye conexión por Wi-Fi ni servicio auxiliar para Windows.

## Compatibilidad objetivo
- Android 9–16: instalación prevista; HID depende del fabricante y debe probarse por modelo.
- Android 8 o anterior: no compatible con el enfoque HID estándar de esta versión.
- Windows 10/11: no requiere software auxiliar si el emparejamiento Bluetooth HID se realiza correctamente.

## Diagnóstico recomendado
Para reportar una prueba, anotar:
- Marca y modelo exacto del teléfono.
- Versión de Android.
- Si aparece `MacroDeck Keyboard` en el listado Bluetooth de Windows.
- Si el emparejamiento termina correctamente.
- Texto exacto del estado mostrado por la app.
- Si Copiar/Pegar y los controles multimedia funcionan.
