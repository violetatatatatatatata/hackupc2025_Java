# MIRDA — comunicación Bluetooth

Aplicación Android desarrollada en HackUPC 2025 para descubrir dispositivos cercanos y enviar mensajes de texto entre dos teléfonos usando Bluetooth Classic (RFCOMM). Es un prototipo de comunicación directa de corto alcance.

## Estado y alcance

La app incluye descubrimiento de dispositivos, modo anfitrión, conexión cliente-anfitrión y mensajería bidireccional mientras la conexión está abierta. Ambos teléfonos deben tener la app instalada y estar dentro del alcance Bluetooth.

La conexión es **directa y de un salto**: un teléfono actúa como anfitrión y el otro se conecta como cliente. No hay reenvío de mensajes entre teléfonos, encaminamiento, descubrimiento distribuido ni recuperación de la red. Por tanto, **no implementa una meshnet ni una red mesh**. “P2P” describe aquí la comunicación directa entre dos teléfonos; no implica una malla.

El alcance depende de los teléfonos, la versión de Bluetooth, obstáculos e interferencias. No existe una distancia garantizada. La lista puede mostrar dispositivos BLE o dispositivos emparejados que no acepten la conexión RFCOMM de esta app; para conectarse se necesita un teléfono compatible con la app y su servicio Bluetooth.

## Requisitos

- Linux x86_64 (los pasos también sirven para otros sistemas con ajustes de rutas).
- JDK 21 de 64 bits. En Android Studio, configura **Settings → Build, Execution, Deployment → Build Tools → Gradle → Gradle JDK** para usar JDK 21.
- Android SDK Platform 35 y Android SDK Build-Tools 35.0.0.
- Android Studio para sincronizar, instalar SDK y ejecutar en un dispositivo.
- Dos teléfonos Android con Bluetooth para probar la conexión real. Un emulador sirve para abrir la app, pero no para validar el enlace Bluetooth entre teléfonos.

El proyecto configura Android Gradle Plugin 9.5.3 con Gradle 9.6.0 mediante el wrapper. La app tiene `minSdk 24` (Android 7.0), `targetSdk 35` y usa compatibilidad de código Java 11. Gradle se ejecuta con JDK 21.

## Dependencias de la aplicación

Las dependencias están declaradas en `gradle/libs.versions.toml` y `app/build.gradle.kts`:

| Dependencia | Versión | Uso |
| --- | --- | --- |
| AndroidX AppCompat | 1.6.1 | Compatibilidad de Activities y temas |
| Material Components | 1.10.0 | Componentes y estilo de interfaz |
| AndroidX Activity | 1.10.1 | Infraestructura de Activities |
| ConstraintLayout | 2.1.4 | Diseño de pantallas |
| JUnit | 4.13.2 | Pruebas JVM |
| AndroidX Test JUnit | 1.2.1 | Pruebas instrumentadas |
| Espresso Core | 3.6.1 | Pruebas de interfaz |

El wrapper descarga Gradle y Gradle resuelve los plugins y bibliotecas en la primera sincronización/compilación. No hace falta instalar estas bibliotecas manualmente.

## Abrir y ejecutar en Android Studio

1. Clona el repositorio y ábrelo en Android Studio:

   ```bash
   git clone https://github.com/violetatatatatatatata/hackupc2025_Java.git
   cd hackupc2025_Java
   ```

2. En **Settings → Build Tools → Gradle**, selecciona JDK 21 como **Gradle JDK**.
3. Acepta la sincronización de Gradle e instala Android SDK Platform 35 y Build-Tools 35.0.0 si Android Studio los solicita.
4. Conecta un teléfono Android con la depuración USB activada, o inicia un emulador. Selecciona la configuración `app` y pulsa **Run**.
5. Para comunicación Bluetooth, instala y abre la app en ambos teléfonos, concede los permisos Bluetooth y activa Bluetooth.

### Conectar dos teléfonos

1. En el teléfono que recibirá la conexión, pulsa **Host this device** y acepta que el dispositivo sea visible. La app espera una conexión entrante.
2. En el otro teléfono, pulsa **Scan for Devices**. La búsqueda combina descubrimiento Bluetooth Classic, escaneo BLE y dispositivos emparejados.
3. Selecciona el teléfono anfitrión cuando aparezca en la lista. Si Android solicita emparejamiento o permisos, acéptalos en ambos teléfonos.
4. Cuando la app indique que están conectados, escribe un mensaje y pulsa enviar. Los mensajes se transmiten por el socket RFCOMM usando UTF-8 y delimitación por salto de línea.

La visibilidad del anfitrión es temporal y la búsqueda también finaliza tras un periodo limitado. Si no aparece, comprueba que el anfitrión siga esperando, repite el escaneo y confirma que ambos teléfonos estén cerca. Android puede ocultar la dirección MAC local; no es necesaria para seleccionar el anfitrión desde la lista.

## Compilar e instalar desde Linux

Desde la raíz del proyecto:

```bash
bash gradlew assembleDebug
```

El APK de depuración se genera en:

```
app/build/outputs/apk/debug/app-debug.apk
```

Para instalarlo en un teléfono conectado con Android Platform-Tools disponible:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

También se puede compilar indicando JDK 21 explícitamente (ajusta la ruta si tu distribución usa otra):

```bash
JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 \
PATH=/usr/lib/jvm/java-21-openjdk-amd64/bin:$PATH \
bash gradlew assembleDebug
```

## Estructura principal

- `app/src/main/java/com/example/mirda2/`: Activities y lógica Bluetooth.
- `app/src/main/res/layout/`: layouts de la interfaz.
- `app/src/main/res/logo.png`: imagen fuente del icono de la app; Gradle la copia a los recursos generados durante la compilación.

## Limitaciones conocidas

- Solo permite una conexión directa entre anfitrión y cliente; no retransmite datos a otros teléfonos.
- El alcance real cambia según el hardware y el entorno.
- BLE sirve para descubrir anuncios; la mensajería implementada utiliza Bluetooth Classic RFCOMM. Encontrar un dispositivo BLE no garantiza que acepte esta conexión.
- Android restringe qué información de Bluetooth puede consultar una app. La MAC local puede aparecer oculta y el permiso `neverForLocation` puede hacer que Android filtre ciertos resultados BLE.
- La conexión depende de que ambos dispositivos tengan Bluetooth habilitado, concedan los permisos requeridos y mantengan la app en el estado necesario para alojar o conectarse.
- No está diseñada ni garantizada como servicio de emergencia.
