# IA diaria de WakeAgenda

Contenido generado con Claude **una vez para todos** (el coste no crece con los usuarios) y personalizado **en el móvil**.

## Qué hace
| Función | Dónde | Modelo | Quién |
|---|---|---|---|
| Noticias del día resumidas y con tema (6 idiomas) | «Tu mañana», Noticias de Inicio | Haiku 5.5 | Todos |
| Preguntas de actualidad para la alarma (caducan a los 21 días) | Banco de preguntas | Haiku 5.5 + revisión | Todos |
| Temas de noticias (♥ / ocultar) y aprendizaje por noticias abiertas | Ajustes → Temas de noticias | — (en el móvil) | Todos |
| Avisos de mal tiempo para eventos con lugar (30 h) | Notificación | — (previsión de la agenda) | Todos |
| Ideas de regalo a medida | Ocio → Ideas | Sonnet 5.5 | Premium |
| Asistente «Pídeme lo que quieras» | Ajustes → Asistente IA | Haiku 5.5 (gratis, 5/día) · Sonnet 5.5 (Premium, 40/día) | Todos |
| Bandera «Reportar» en todo contenido IA | Noticias, regalos, asistente | — | Todos |

## Servidor (worker/)
- `src/daily.js`: tarea programada (wrangler.toml): 04:30 UTC español, inglés, francés, alemán e italiano; 20:00 UTC japonés.
  Lee las portadas RSS (las mismas que la app), Claude escribe noticias y preguntas citando el número de la noticia; el enlace
  y el medio los pone el código, nunca el modelo. Una segunda llamada revisa las preguntas y descarta las dudosas.
- Se guarda en el almacén KV `wakeagenda-diario` (lo crea el despliegue). `GET /diario?lang=es` lo sirve.
- `POST /diario/generar` (clave interna que crea cada despliegue) lo genera al momento.
- `POST /regalos` (Premium) y `POST /reportar` (claves `report:` del KV, 180 días).

## App
- `daily/DailyRepository.kt`: descarga el lote (cada 4 h con red, y al abrir noticias si no hay); copia guardada sin conexión.
- `daily/InterestProfile.kt`: gustos en el móvil; nada sale del teléfono.
- `alarm/BankInstaller.kt`: suma las preguntas del lote al banco de la alarma.
- `weather/WeatherWarnings.kt`: tormenta, lluvia fuerte, nieve o lluvia helada en la hora de un evento → un aviso.
- Sin `AI_ENDPOINT` todo sigue como antes (RSS y banco fijo).

## Coste estimado (sin medir)
Lote diario con Haiku: céntimos al mes. Regalos y asistente Premium con Sonnet: según uso, con topes diarios.
Pon un límite de gasto mensual en la consola de Anthropic.

## Pendiente / sin verificar
- Las portadas RSS fuera de España no están todas comprobadas desde el servidor; si una falla se salta.
- Avisos oficiales (AEMET/MeteoAlarm) no incluidos: se usa la previsión que ya tiene cada evento.
- El servidor no puede comprobar quién es Premium: lo dice la app; el límite por IP frena el abuso.
