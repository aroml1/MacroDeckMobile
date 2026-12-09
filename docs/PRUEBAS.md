# Plan de pruebas de MacroDeck 0.4.0

## A. Compilación
- [ ] Abrir el proyecto en Android Studio con JDK 17.
- [ ] Sincronizar Gradle.
- [ ] Ejecutar `assembleDebug`.
- [ ] Confirmar que se genera `app/build/outputs/apk/debug/app-debug.apk`.

## B. Instalación y permisos
- [ ] Instalar en un teléfono Android 9 o posterior.
- [ ] Abrir la app sin cierres inesperados.
- [ ] Conceder permisos Bluetooth en Android 12+.
- [ ] Comprobar el mensaje si Bluetooth está apagado.

## C. Bluetooth HID
- [ ] Pulsar Conectar y comprobar si el sistema registra `MacroDeck Keyboard`.
- [ ] Buscar el teléfono desde Windows 11 > Bluetooth y dispositivos > Agregar dispositivo.
- [ ] Emparejarlo.
- [ ] Volver a la app y pulsar Conectar otra vez.
- [ ] Comprobar el estado `Conectado a Windows`.
- [ ] Probar Ctrl+C, Ctrl+V y Alt+Tab.

## D. Multimedia
- [ ] Probar reproducir/pausar.
- [ ] Probar silenciar y volumen +/-.
- [ ] Probar pista siguiente/anterior con una app multimedia compatible.

## E. Macros y perfiles
- [ ] Crear, editar y eliminar una macro.
- [ ] Añadir varios pasos a una secuencia.
- [ ] Cambiar de página y comprobar persistencia al reiniciar.
- [ ] Exportar un perfil JSON.
- [ ] Borrar o cambiar macros y volver a importar el JSON.

## F. Pomodoro
- [ ] Iniciar, pausar y reanudar.
- [ ] Reiniciar.
- [ ] Seleccionar 25, 5 y 15 minutos.
- [ ] Dejar que un ciclo termine y comprobar la transición automática.

## Criterio de aceptación
La versión no se considera lista para uso general hasta que se compile y se pruebe en al menos un teléfono real y en Windows 11. La compatibilidad por marca/modelo debe documentarse a partir de pruebas, no inferirse solo de la versión de Android.
