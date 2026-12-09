# Compilar MacroDeck en la nube (sin instalar nada en Windows)

Este proyecto incluye un flujo de GitHub Actions para compilar el APK en los servidores de GitHub.

## Pasos
1. Entra en https://github.com y crea una cuenta si no tienes una.
2. Crea un repositorio nuevo, por ejemplo `MacroDeckMobile`.
3. Descomprime este ZIP y sube **el contenido de la carpeta `MacroDeckMobile`** al repositorio (no la carpeta contenedora duplicada).
4. En GitHub abre la pestaña **Actions**. Si GitHub solicita habilitar workflows, acepta.
5. Selecciona **Build MacroDeck APK** y pulsa **Run workflow**. También se ejecuta al subir cambios a `main`.
6. Cuando termine, abre la ejecución y descarga el artefacto `MacroDeck-debug-apk`.
7. Dentro del ZIP descargado estará `app-debug.apk`.

No se instala Android Studio, SDK, Java ni ningún programa en tu Windows: la compilación ocurre en GitHub.

## Importante
- Este flujo genera un APK de depuración para pruebas, no una versión final firmada para distribución.
- El APK todavía debe probarse en un teléfono físico. La disponibilidad de Bluetooth HID depende del fabricante y del firmware.
- Windows no requiere instalar un programa auxiliar.
