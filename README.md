# Sonify — música gratis y legal en Android

App de música para Android que reproduce música gratuita y legal,
con reproducción en segundo plano y envío a bocinas con Google Cast.

## Qué hace

- Música legal y gratuita desde **Audius** y **Jamendo**.
- Audio de YouTube con el extractor de NewPipe, directo desde el teléfono.
- Reproducción en segundo plano: sigue sonando con la pantalla apagada,
  con controles en la notificación.
- **Google Cast**: manda el audio a Google Home / Nest / Chromecast.
- Cuentas con **Supabase Auth** (inicio de sesión, historial y sesión).
- Interfaz en Jetpack Compose con Material 3.

## Stack

- **Kotlin** + **Jetpack Compose** (Material 3), minSdk 24 / targetSdk 34
- **Media3 ExoPlayer** para reproducción y sesión de medios
- **Retrofit + Gson** para las APIs, **Coil** para imágenes
- **Supabase** para autenticación y datos
- **GitHub Actions**: compila el APK debug en cada push a `main`

## Cómo compilar

1. Clona el repo y ábrelo en Android Studio.
2. Las claves de API (YouTube, Jamendo, Audius) son opcionales y se leen
   de variables de entorno o de `local.properties` — nunca van en el código.
   Sin ellas, la app usa Audius sin clave.
3. `./gradlew assembleDebug` — el APK queda en
   `app/build/outputs/apk/debug/`.

## Autor

Luis Miguel Adrián Sánchez Guzmán (Zapopan, México).
Proyecto personal construido con Claude como asistente de programación.
