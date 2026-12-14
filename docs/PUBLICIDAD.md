# Publicidad y Premium (rama `Publi`)

## Qué hace la app
| Dónde | Anuncio | Archivo |
|---|---|---|
| Pestañas **Alarmas** y **Agenda** | Banner 320×50 sobre la barra inferior (el espacio solo se reserva si el anuncio carga) | `ads/AdViews.kt`, `ui/navigation/AppNav.kt` |
| Pestaña **Ideas** | Anuncio nativo en forma de tarjeta, tras la 2.ª categoría | `ads/AdViews.kt`, `ui/ideas/IdeasScreen.kt` |
| Al guardar alarma/evento | Intersticial: como máximo 1 cada 3 guardados y con 5 min de separación mínima | `ads/AdsManager.kt` |
| **Trivial** | Intersticial cada 5 preguntas respondidas, al pulsar «Siguiente»/«Ver resultado» (la pregunta siguiente aparece al cerrarlo). Mínimo 45 s entre intersticiales; el recuento sigue entre rondas | `ads/AdsManager.kt`, `ui/trivia/TriviaScreen.kt` |
| Ventana de búsqueda de dirección (crear/editar evento) | Banner al pie de la ventana, con la etiqueta «Publicidad» y separado del teclado | `ui/agenda/AddressSearchOverlay.kt` |
| **Alarma sonando / aviso de evento** | **Nunca** (son otras Activity que no usan anuncios) | — |

- **Premium («Sin anuncios»)**: compra única con Google Play Billing, producto `premium_sin_anuncios`. Pantalla en *Más > WakeAgenda Premium* (`ui/premium/PremiumScreen.kt`).
- **Consentimiento RGPD**: SDK UMP de Google (`ads/ConsentManager.kt`). Se muestra al abrir la app donde la ley lo exige; *Más > Privacidad y anuncios* permite cambiarlo.
- Sin consentimiento, o siendo Premium, **no se inicia ni se pide ningún anuncio**.

## Antes de publicar (pasos tuyos, no se pueden hacer desde el código)
1. **AdMob** (admob.google.com): crea la cuenta, registra la app Android `com.wakeagenda.app` y crea 3 bloques de anuncios: Banner, Intersticial y Nativo avanzado.
2. **AdMob > Privacidad y mensajes**: crea y publica el mensaje de consentimiento europeo (RGPD). Sin él, en Europa no se mostrarán anuncios.
3. **GitHub > Settings > Secrets and variables > Actions**: crea `ADMOB_APP_ID`, `ADMOB_BANNER_ID`, `ADMOB_INTERSTITIAL_ID`, `ADMOB_NATIVE_ID` con los IDs reales (formato `ca-app-pub-…`). Sin ellos la app usa los IDs de PRUEBA de Google (el workflow `build-aab.yml` avisa).
4. **Play Console > Monetizar > Productos > Productos de un solo pago**: crea el producto con ID exacto `premium_sin_anuncios`, ponle precio y actívalo. Hay que subir antes un AAB a una pista de pruebas para poder probar compras.
5. **Play Console > Contenido de la app**: declara «La app contiene anuncios», el **ID de publicidad** (la app lo usa para anuncios) y actualiza el formulario de **Seguridad de los datos** (AdMob recoge ID de publicidad y datos de uso/dispositivo) y la **política de privacidad**.
6. Vincula AdMob con la ficha de Play Store (AdMob > Aplicaciones > Ver todas las apps).

## Cómo probar
- Debug y CI usan IDs de prueba: los anuncios son de ejemplo y pulsarlos no es un problema.
- **Nunca pulses tus propios anuncios reales**: AdMob puede suspender la cuenta.
- Para ver el formulario RGPD fuera de Europa hay que añadir un `ConsentDebugSettings` con `DEBUG_GEOGRAPHY_EEA` y el hash de tu móvil (aparece en el logcat).
- Compras de prueba: añade tu correo en Play Console > Configuración > Pruebas de licencia.

## Notas técnicas
- Google Mobile Ads SDK **23.6.0**: se eligió por compatibilidad con Kotlin 2.0.21 (las 24.1+ exigen Kotlin 2.1). Google indica que este SDK está en modo mantenimiento y recomienda migrar al «GMA Next-Gen SDK» en el futuro.
- Billing Library **8.3.0** (Google exige la 8 o superior en nuevas apps y actualizaciones desde el 31/08/2026, con prórroga posible hasta el 01/11/2026).
- El estado Premium se guarda en el móvil y se revalida con Google Play en cada arranque (los reembolsos se detectan al reconectar). No hay servidor propio: para un producto de solo «quitar anuncios» es suficiente.

## Analytics y señal post-instalación

Firebase Analytics registra `first_open` (automático), `primera_alarma`/`alarma_guardada` al guardar
una alarma y `ad_impression` con valor y moneda en banner, nativo, intersticial y app-open, para que
Google Ads pueda optimizar a activación y no solo a instalaciones. Consent Mode denegado por defecto;
se concede según el consentimiento UMP. Puesta en marcha (registrar la app en Firebase, descargar
`google-services.json`, vincular AdMob/Play/Google Ads y actualizar Seguridad de los datos):
ver `docs/ANALYTICS.md`.
