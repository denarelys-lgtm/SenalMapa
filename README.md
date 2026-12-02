# SeñalMapa

Aplicación Android nativa para registrar y visualizar mediciones de cobertura celular georreferenciadas, incluso cuando no hay conectividad de datos.

## Requisitos

- JDK 17
- Android SDK Platform 35
- Android SDK Build-Tools
- Conexión a Internet en la primera compilación para descargar Gradle y dependencias
- Android 8.0 (API 26) o superior para ejecutar la app

## Compilar

Linux/macOS:

```bash
chmod +x gradlew
./gradlew test
./gradlew assembleDebug
```

Windows:

```bat
gradlew.bat test
gradlew.bat assembleDebug
```

APK:

`app/build/outputs/apk/debug/app-debug.apk`

## GitHub Actions

El workflow `.github/workflows/build.yml` compila con JDK 17, ejecuta pruebas unitarias y publica `SenalMapa-debug` como Artifact.

## Funcionalidades

- Mapa OpenStreetMap mediante OSMDroid.
- Persistencia local con Room.
- Registro GPS mediante Fused Location Provider y fallback a LocationManager.
- Foreground Service de ubicación con notificación persistente.
- Lectura de estado de servicio y señal mediante TelephonyCallback (Android 12+) y PhoneStateListener (versiones anteriores).
- Marcadores verdes, amarillos y rojos.
- Exportación CSV y JSON mediante el menú Compartir.
- Filtros de precisión GPS y distancia mínima entre puntos.

## Uso sin conexión

Los registros y su consulta local funcionan sin Internet. Los mosaicos del mapa solo estarán disponibles sin conexión si ya fueron descargados y permanecen en la caché. La app no descarga mapas masivos automáticamente. Para un uso responsable, respeta la política de uso de teselas de OpenStreetMap y considera un proveedor de mapas offline si necesitas cobertura cartográfica completa.

## Limitaciones de Android y de los módems

La API pública de Android no expone todos los parámetros en todos los dispositivos, operadores o versiones. RSRP/RSRQ/SINR pueden no estar disponibles, especialmente en 2G/3G o en determinados módems. La aplicación marca como "Sin señal" la ausencia de servicio o de una medición utilizable; no inventa valores.

La app no puede detectar directamente el estado eléctrico de una radiobase ni identificar con certeza qué torre está apagada. Los puntos representan mediciones realizadas por el teléfono en su ubicación y hora.

Para registrar en segundo plano, inicia el rastreo mientras la actividad está visible y concede los permisos solicitados. Algunos fabricantes aplican restricciones adicionales de batería; configura la app como no restringida si el sistema interrumpe el servicio.

## Privacidad

Los puntos se almacenan en la base de datos privada de la aplicación. No se envían a un servidor. La exportación solo ocurre cuando el usuario la solicita mediante el selector de compartir.

## Licencias y servicios

- OpenStreetMap: datos © OpenStreetMap contributors.
- OSMDroid: biblioteca de código abierto.
- Las dependencias Android/Google Play Services se resuelven desde Google Maven y Maven Central.
