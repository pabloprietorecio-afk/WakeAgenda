# Asistente IA de WakeAgenda («Pídeme lo que quieras»)

Escribes o dictas una petición; Claude contesta (buscando en la web si hace falta) y propone **alarmas, eventos, avisos o «vigilar una fecha»**. Nada se guarda solo: cada propuesta es una tarjeta con «Guardar / Descartar».

## Arquitectura
- `assistant_spec.json` (assets): contrato único (modelo, prompts, herramientas) que leen la app y el Worker.
- Núcleo Kotlin puro (`AssistantSpec`, `AssistantParser`, `AssistantService`): sin Android, con pruebas unitarias.
- Capa Android: `AssistantConfig`, `AssistantRepository`, `AssistantExecutor`, `WatchStore` + `WatchCheckWorker` (vigilantes diarios), `AssistantViewModel`, `AssistantActivity`.
- `worker/` (Cloudflare Worker): guarda la clave de Anthropic como secreto y limita 10 peticiones/min por IP. **La clave nunca va en la app.**
- Entradas: Ajustes → «Asistente IA», y el micrófono cuando la app no entiende lo dicho (antes iba a Google).

## Puesta en marcha
1. Secrets del repo: `CLOUDFLARE_API_TOKEN`, `CLOUDFLARE_ACCOUNT_ID`, `ANTHROPIC_API_KEY`.
2. Ejecuta el workflow **worker** (Actions); al final imprime la URL.
3. Crea la Variable del repo `AI_ENDPOINT` con esa URL y vuelve a compilar la app.
4. Para probar sin Worker: en un APK *debug*, ⚙ en la pantalla del asistente → pegar clave (solo se guarda en el móvil).

## Límites y puntos sin verificar
- Gratis: 5 preguntas/día con Haiku 5.5; Premium: 40/día con Sonnet 5.5 (`model` / `model_premium` del contrato). El Worker no comprueba Premium.
- El tipo de herramienta `web_search_20250305` **no se pudo verificar** contra la documentación; si la API lo rechaza (HTTP 400) la app reintenta sin búsqueda web.
- Coste por pregunta: sin medir.
- Un vigilante se revisa como mucho cada 6 días y se abandona a los 425.


## Conversación, abrir cosas de la app y avisos inteligentes (v2)

- **Conversación:** la app manda los últimos 8 turnos del chat (`history`), así se puede seguir hablando («¿y mañana?»). El asistente responde a cualquier pregunta, no solo de la app.
- **`open_in_app`:** abre la TV (con canal), la radio (con emisora; suena directamente), pódcasts, noticias, tiempo, Trivial, notas, agenda, alarmas, rutas o búsquedas cercanas. Sin hora se abre al momento; con `at` se programa una alarma exacta (`ScheduledOpens`) que a esa hora lanza una notificación a pantalla completa (la radio empieza a sonar sola).
- **`smart_alert`:** la app comprueba algo más adelante y avisa solo si se cumple. `check=web` llama a `POST /comprobar` (Haiku + búsqueda web, herramienta `report_check`: `met`, `settled`, `summary`); `check=rain` mira la previsión del lugar del usuario, sin IA. Hasta 8 comprobaciones repartidas entre `from` y `until` (máx. 7 días, entre 30 min y 6 h de separación). Al cumplirse puede crear un evento y la notificación lleva «Compartir» (WhatsApp u otra app: la app nunca envía mensajes sola). Límite: 3 avisos activos (10 con Premium). Coste aproximado: 1 céntimo por comprobación web.
