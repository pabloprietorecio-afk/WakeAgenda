# Android Auto (solo la radio)

WakeAgenda se declara como **app de medios** de Android Auto. En el coche aparece únicamente la radio; alarmas y agenda
no (Google no admite despertadores ni agendas como categoría de app de coche).

## Qué se ve en el coche
- **Favoritas** · **Emisoras de tu país** (España, Francia, Alemania e Italia tienen lista propia) · **Internacionales** (solo con Premium).
- Elegir una emisora la pone a sonar; pausa, parar y anterior/siguiente entre favoritas funcionan como en el aviso del móvil.
- Sin Premium no se muestran ni se pueden poner las internacionales.

## Dónde está
- `AndroidManifest.xml`: `PlaybackService` con las acciones `MediaLibraryService` y `android.media.browse.MediaBrowserService`, y el `meta-data` `com.google.android.gms.car.application`.
- `res/xml/automotive_app_desc.xml`: `<uses name="media" />`.
- `morning/PlaybackService.kt`: biblioteca (raíz, carpetas, emisoras) sobre la misma sesión de la radio.
- `morning/RadioLibrary.kt`: identificadores y paginado (con prueba unitaria).
- `morning/PlaybackHub.kt` (`LivePlayer.onSelect`) y `morning/RadioPlayer.kt` (`playFromCar`): la elección del coche llega a la radio.

## Cómo probarlo
1. En el móvil: Android Auto → ajustes → pulsar 10 veces en «Versión» → menú de desarrollador → «Iniciar servidor de unidad principal».
2. En el ordenador: Desktop Head Unit (SDK Manager → Android Auto Desktop Head Unit Emulator) con `adb forward tcp:5277 tcp:5277`.
3. En el desarrollador de Android Auto activar «Orígenes desconocidos» si la app no viene de Google Play.
4. Abrir WakeAgenda en la lista de medios de la unidad.

## Pendiente
- Carátulas de las emisoras en el coche (Android Auto exige `content://`, no vale `android.resource://`).
- Revisión de Google Play para apps de medios en el coche (requisitos de calidad propios).
