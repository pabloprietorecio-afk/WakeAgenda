# WakeAgenda

Despertador inteligente + agenda con previsión del tiempo. Android nativo (Kotlin, Jetpack Compose, Material 3).

## Estado (v0.1.0)

> **Compila en GitHub Actions** (`.github/workflows/build-apk.yml`) y pasan las 11 pruebas unitarias
> (próxima activación de alarma y generador de preguntas). El APK debug se publica como artefacto
> de cada ejecución.
> **Lo que NO está probado**: el comportamiento en un móvil real (sonido con pantalla bloqueada,
> servicio en primer plano en Android 14-16, Doze, ahorro de batería de cada fabricante) ni la UI.

### Hecho
- **Despertador**: crear/editar/borrar alarmas (hora, nombre, sonido, volumen, vibración, repetición
  única/diaria/lun-vie/fin de semana/personalizada), programación con `AlarmManager.setAlarmClock`,
  reprogramación tras reinicio, servicio en primer plano con sonido + vibración, pantalla a pantalla
  completa sin botón atrás, **3 preguntas obligatorias** (acierte o falle), progreso 1/3–3/3,
  animación de éxito, **suspender 3 min fijos**, suspensión automática si nadie responde en 15 min.
- **Preguntas**: generador determinista por día y alarma (cálculo y secuencias procedurales + bancos de
  cultura general, curiosidades y lógica). Cambian cada día.
- **Agenda**: eventos con título, fecha, hora, ubicación, descripción y categoría; recordatorios
  (5/15/30 min, 1 h, 1 día, personalizado); consulta de tiempo (temperatura, lluvia, cielo) al elegir
  ubicación y fecha, con consejos tipo «Posibilidad de lluvia del 70 %».
- **Diseño**: tema claro/oscuro con la paleta de la especificación, botones de ≥72 dp, tarjetas
  «glass» ligeras, microanimaciones, transiciones entre pantallas.

### Fase 1 (rama `fase-1-uso-y-alarma`, **sin compilar ni probar aún**)
- Alarmas: pulsación larga para seleccionar varias y eliminarlas; hora que se puede escribir con el teclado;
  volumen progresivo (30 s, activable por alarma); botón «Prueba ahora».
- Pantalla de inicio: hora actual bajo el icono de usuario.
- Eventos: hora más ancha y con más contraste; icono del tiempo y temperatura a la hora exacta del evento
  (lista, inicio y ficha), renovados en segundo plano cada 3 h. La base de datos pasa a la versión 3.

### Publicidad y Premium (rama `Publi`, **sin compilar ni probar aún**)
Banner en Alarmas/Agenda, nativo en Ideas, intersticial ocasional al guardar, consentimiento RGPD y compra única «Sin anuncios». Detalle y pasos previos a publicar: [`docs/PUBLICIDAD.md`](docs/PUBLICIDAD.md).

### Pendiente (según la especificación)
- Ideas de regalo (cumpleaños) y sugerencias para aniversarios (restaurantes, escapadas…).
- IA opcional, sincronización en la nube, estadísticas de sueño.
- Banco de preguntas grande (hoy ~35 de banco; los ciclos sin repetición son cortos). Pasar a JSON en `assets`.
- Fuente Inter, icono de la app, pantallas específicas para tablet, accesibilidad (TalkBack, tamaños de texto).
- Política de privacidad y ficha de Play Store. Tests de UI.

## Riesgos a validar antes de publicar
1. **Open-Meteo gratuito es solo no comercial**: una app con anuncios o Premium cuenta como comercial.
   Contratar su plan de pago o cambiar de proveedor (`weather/WeatherService.kt` está aislado).
2. **Servicio en primer plano desde la alarma** (Android 14–16): probar en dispositivos reales que
   arranca `mediaPlayback` al disparar `setAlarmClock`, con la pantalla bloqueada y en Doze.
3. **Notificación a pantalla completa** (Android 14+): puede requerir activación manual (hay un aviso
   en la pantalla de alarmas). Revisar en Play Console la declaración de `USE_FULL_SCREEN_INTENT` y
   `FOREGROUND_SERVICE_MEDIA_PLAYBACK`.
4. **«No se puede apagar» tiene límites**: el usuario siempre puede forzar el cierre, apagar el móvil o
   quitar volumen/energía. No prometerlo como garantía absoluta en la ficha de Play.
5. **Fabricantes (Xiaomi, Samsung, Huawei…)** pueden matar procesos por ahorro de batería: probar y
   guiar al usuario con ajustes de excepción.
6. Los recordatorios de agenda usan alarma **no exacta** (pueden retrasarse unos minutos en Doze).
7. Las «alertas meteorológicas» oficiales no se obtienen de la API; los avisos son reglas sobre la previsión.
8. Versiones de librerías: stack conservador (AGP 8.13, Kotlin 2.0.21, Compose BOM 2024.10.01).
   Actualizar desde Android Studio. `targetSdk = 36` (requisito de Play desde el 31/08/2026).

## Compilar
- **En GitHub**: cada push a `main` (o *Run workflow*) genera el artefacto `WakeAgenda-debug`.
- **En local**: abrir en Android Studio (JDK 17).

## Publicar en Google Play (AAB firmado)
1. Una sola vez, crear en GitHub (*Settings > Secrets and variables > Actions*) estos secretos:
   `RELEASE_KEYSTORE_BASE64` (keystore en base64: `base64 -w0 wakeagenda-release.jks`),
   `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS` y `RELEASE_KEY_PASSWORD`.
   Opcional: `PLACES_API_KEY`.
2. Subir el `versionName` en `app/build.gradle.kts` si procede (el `versionCode` sube solo con cada ejecución).
3. *Actions > Build WakeAgenda AAB > Run workflow* (o crear una etiqueta `v0.1.0`).
4. Descargar `WakeAgenda-release-aab` y subirlo a Play Console. Guardar `WakeAgenda-release-mapping`
   (mapping de R8) y subirlo también para leer los fallos desofuscados.
- Opción *sin_firma*: compila el AAB sin firmar solo para validar R8; no sirve para Play.
- La keystore de release **no se sube nunca al repo**. Guardar copia segura y activar *Play App Signing*.
- Las compilaciones debug usan `app/wakeagenda-debug.keystore` (pública, solo para actualizar el APK de pruebas encima).
2. El wrapper (`gradlew`) ya está incluido y apunta a Gradle 8.13.
3. Sync, ejecutar `./gradlew test` y después `./gradlew assembleDebug`.

## Arquitectura
`domain` (modelos, repositorios, casos de uso) · `data` (Room) · `alarm` (programación, servicio,
reto) · `agenda` (recordatorios) · `weather` · `ui` (Compose, navegación, tema) · `di` (Hilt).

## Fase 2 · Mañana, voz y vista

- **Agenda** con vistas Día / Semana / Mes / Año.
- **Perfil**: avatar (emojis por categorías o foto de la galería) y «Mi ciudad» (búsqueda o GPS).
- **Tras apagar la alarma**: resumen del día (tiempo en tu ciudad + primer evento). En las alarmas programadas entre las 5:00 y las 11:00 (cualquier día), además, la voz dice buenos días con una frase diaria y pregunta si quieres oír las noticias (titulares por RSS, solo España; únicamente el feed de El Mundo está verificado).
- **Cabecera de Inicio** con cielo animado según el tiempo (estrellas, nubes, rayos de sol, lluvia, nieve, niebla, hojas con viento).
- **Bombilla** con la sugerencia del día: un lugar real cercano a tu ciudad según el día de la semana.
- Pendiente de comprobar en un móvil real: volumen de la voz, comportamiento con la pantalla bloqueada y Doze.

## Fase 3 · XP, Trivial e importación (sin anuncios ni Premium, aparcados)

- **XP y niveles**: cada acierto en el reto de la alarma da 10 XP. Nivel n a partir de 50·n·(n−1) XP.
- **Estadísticas** (Más → Estadísticas y nivel): nivel, XP, % de aciertos y barras por categoría.
- **Trivial** (Más → Trivial): rondas de 10 preguntas por categoría o mezcla; acertar suma 10 puntos a la categoría, fallar resta 5 (sin bajar de 0). En la alarma fallar no resta.
- **Banco de preguntas** ampliado (≈370 de banco + cálculo y lógica generados). Las preguntas mostradas (alarma y Trivial) no se repiten durante 7 días mientras queden otras.
- **Importar calendario del móvil** (Más → Importar calendario del móvil): lee los calendarios del teléfono (Google, Outlook/Hotmail… los que estén añadidos en los ajustes). Solo lectura, una vez al pulsar; reimportar no duplica.
- Base de datos en versión 4 (migración 3→4).
- Pendiente: AdMob (banner + intersticial tras apagar la alarma), `isPremiumUser` y Google Play Billing.

## Fase 5 · Banco de preguntas (5.600+ generadas + las escritas a mano)
- Fuente: **Wikidata** (licencia CC0), consultada con `tools/build_question_bank.py` desde GitHub Actions
  (workflow «Generar banco de preguntas»). Resultado: `app/src/main/assets/questions_es.tsv`, que la app carga al arrancar y mezcla con las preguntas escritas a mano.
- Cada pregunta sale de un hecho de un solo valor en Wikidata, con artículo en Wikipedia en español, y con distractores de la misma clase (países con países, años cercanos…).
- Revisión: se auditó a mano una muestra aleatoria de 150 preguntas (`tools/question_report.md`). Lo dudoso se descartó con `tools/filter_question_bank.py`
  (deportes de personajes, descubridores, sedes de empresa, origen de platos, ríos de ciudades, etc.). **No se ha verificado cada pregunta una a una**: el contraste es Wikidata + filtros automáticos + muestra revisada.
- Lugares cercanos: Nominatim (OpenStreetMap) como fuente principal; la «i» del sitio sugerido usa Wikipedia (es) o una frase genérica.

## Fase 6 · Televisión en Ideas
- Categoría «Televisión» en la pestaña Ideas: sugiere películas, series y programas de hoy (de ahora hasta las 3:00 de la madrugada).
- Fuente: guía EPG de **TDTChannels** (`https://www.tdtchannels.com/epg/TV.json`, ~0,5 MB comprimido, se renueva varias veces al día). Condiciones de uso no claras (el repositorio indica licencia Apache-2.0/MIT y pide mostrar el origen): **revisar antes de monetizar la app**. La app muestra la atribución.
- Limitaciones verificadas: la guía no incluye Antena 3, laSexta ni otros canales de Atresmedia; las etiquetas de género son escasas y a veces dudosas (hay informativos etiquetados como documental). Se filtran informativos, infantiles, deportes y teletienda.
- Solo canales nacionales: La 1, La 2, Cuatro, Telecinco, FDF, Energy, Divinity, Be Mad, DMAX y 13 TV.

## Widgets de la pantalla de inicio (rama `fase-widgets`)

Tres widgets con Jetpack Glance (1.1.1), con el estilo plano de la app y los colores de su tema (en «Automático» siguen el modo claro u oscuro del móvil):

- **Próxima alarma** (2 × 1 a 2 × 2): hora, día («Hoy», «Mañana», «Mié 11») y repetición, con «+» para crear otra. Mientras suena una alarma pasa a naranja con «Responder», que lleva a las preguntas: desde el widget **no se puede apagar ni posponer**. Sin alarmas, invita a crear la primera.
- **Mi día** (4 × 2 a 4 × 4). En anchos de 320 dp o más (el tamaño habitual de 4 columnas): a la izquierda, la hora en grande (se actualiza sola cada minuto) y, debajo y más pequeños, el icono del tiempo con la máxima y la mínima, y la fecha; a la derecha, los tres botones redondos —Noticias, Tiempo y Trivial—: Noticias y Tiempo abren su ventana en una emergente translúcida sobre la pantalla de inicio, sin abrir la app, y Trivial abre la pestaña de la app; la hora va en negrita, y debajo la próxima alarma y la agenda de hoy. Si suena la radio o está puesta la TV, la hora, el tiempo y la fecha suben y, abajo a la izquierda, aparece un bloque con el nombre, la onda de sonido ondulando, parar/reproducir y, en la radio, una papelera que la para del todo y quita el bloque; alarma y agenda no se tocan. De fondo lleva el paisaje de la app (ciudad, pueblo, costa…) con el cielo de la hora y del tiempo de hoy, quieto —un widget no puede animar un dibujo— y se vuelve a dibujar con cada actualización del tiempo o cambio de hora o de tema. En anchos menores se usa el diseño estrecho con cabecera. El tiempo se renueva cada 3 h con WorkManager (MET Norway).
- **Pregunta del día** (4 × 2 a 4 × 3): una pregunta al día del banco de la alarma (sin cálculo ni lógica), con tres respuestas que se contestan en el widget. Al responder se marca la buena y, en el tamaño grande, el tutor cuenta algo del tema (Wikipedia). «Más» abre el Trivial. La pregunta se apunta en el historial para que la alarma y el Trivial no la repitan.

Detalles: sin anuncios en los widgets (la política de Google Play prohíbe anuncios fuera de la app); esquinas del sistema; toques de 44 dp o más; contraste de 4,5:1 comprobado en una prueba unitaria para todos los temas; vista previa en el selector y nombres/descripciones en los seis idiomas. Se repintan al cambiar alarmas o agenda, al pasar cada alarma, al acabar cada evento, a medianoche, al sonar y apagarse una alarma y al salir de la app.
