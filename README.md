# Panda Clone (Android)

Aplicación nativa Android en Kotlin y Jetpack Compose diseñada para gestionar múltiples instancias independientes de aplicaciones instaladas mediante aislamiento nativo de perfiles de Android (`DevicePolicyManager` Perfil de Trabajo DPC, Espacio Privado de Android 15–17 y Usuarios secundarios), optimizada para Google Pixel 8 Pro y Android 17.

## Compilar y descargar el APK desde GitHub Actions

1. Sube este proyecto a un repositorio de GitHub en la rama `main` o `master`.
2. El workflow `.github/workflows/build-apk.yml` (**Build Panda Clone APK**) se ejecuta automáticamente en cada `push` o `pull_request`, y también de forma manual desde la pestaña **Actions → Build Panda Clone APK → Run workflow**.
3. Al finalizar, descarga el APK instalable desde la sección **Artifacts → `PandaClone-APK`** (`PandaClone-debug.apk`).
4. *(Opcional)* Si configuras los secretos `KEYSTORE_BASE64`, `STORE_PASSWORD` y `KEY_PASSWORD` en **Settings → Secrets and variables → Actions** de tu repositorio, el mismo flujo generará también `PandaClone-Release-APK`.

## Compilar en Android Studio

1. Abre el proyecto en Android Studio con JDK 21.
2. Ejecuta **Build → Build Bundle(s) / APK(s) → Build APK(s)** o `./gradlew :app:assembleDebug`.

## Nota sobre archivos binarios (.b64)

Los iconos, fuentes y librerías binarias (`.png`, `.ttf`, `.jar`, `.a`, `.aar`) se subieron codificados como archivos `.b64` porque la subida inicial solo aceptaba texto. El workflow de Actions los restaura automáticamente antes de compilar. Si clonas el repo para Android Studio, ejecuta primero `python3 tools/restore_binaries.py`.
