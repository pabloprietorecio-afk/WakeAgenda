# Firebase Analytics y señal post-instalación (rama `analytics-eventos`)

Objetivo: que Google Ads deje de optimizar solo a instalaciones y reciba activación y valor:
`first_open` (automático), `primera_alarma` (una vez por instalación), `alarma_guardada` y
`ad_impression` con valor y moneda desde `onPaidEvent` en banner, nativo, intersticial y app-open.
Sin `google-services.json` todo es un no-op y la app compila y funciona igual.

## Lo que falta y no se puede hacer desde el código

1. **Registrar la app en Firebase** con la cuenta propietaria (`pablo.prieto.recio@gmail.com`):
   crear un proyecto Firebase para WakeAgenda (o usar uno existente de esa cuenta) con Google
   Analytics activado, añadir la app Android `com.wakeagenda.app` y descargar `google-services.json`
   a `app/google-services.json`. Al existir el archivo, el plugin `com.google.gms.google-services`
   se aplica solo (está condicionado en `app/build.gradle.kts`). No se ha inventado ningún archivo.
2. **Vincular consolas**: AdMob ↔ Firebase (app WakeAgenda), Google Play ↔ Firebase (para
   `in_app_purchase` de Premium) y la propiedad GA4 ↔ la cuenta de Google Ads, con etiquetado
   automático. Marcar como eventos clave `primera_alarma`, `ad_impression` e `in_app_purchase` y
   crear las conversiones en Google Ads como secundarias hasta ver volumen (24-48 h de propagación).
3. **Play Console**: actualizar Seguridad de los datos (Analytics recoge ID de publicidad, datos de
   uso e interacciones; compartidos con Google para medición) antes de publicar la versión con esto.
   La política de privacidad del repo (`docs/privacy.html`) ya lo menciona; hay que republicarla
   donde esté alojada.

## Consentimiento

Consent Mode denegado por defecto en el manifiesto. `ConsentManager` concede Analytics y
publicidad solo fuera del EEE (consentimiento no requerido) o si el usuario aceptó la finalidad 1
del TCF en el formulario UMP; si cambia su elección en Más > Privacidad y anuncios, se reaplica.
Nunca se envía contenido de alarmas ni de agenda, solo nombres de evento y valor del anuncio.

## Verificación pendiente

- Compilar con el `google-services.json` real y comprobar en DebugView de Firebase que llegan
  `first_open`, `primera_alarma` y `ad_impression` con valor, en móvil real, aceptando y rechazando
  el consentimiento.
- Nueva versión en Play necesaria para que la señal exista en producción; esta rama no la sube.
