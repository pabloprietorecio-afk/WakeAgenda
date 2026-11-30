package com.wakeagenda.app.assistant

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class AssistantTest {
    private val zone = ZoneId.of("Europe/Madrid")

    /** Sábado 21/11/2026, 23:18. */
    private val now = ZonedDateTime.of(2026, 11, 21, 23, 18, 0, 0, zone)
    private val local: LocalDateTime = now.toLocalDateTime()

    private fun specFile(): File =
        listOf("src/main/assets/assistant_spec.json", "app/src/main/assets/assistant_spec.json")
            .map { File(it) }.first { it.exists() }

    private val spec = AssistantSpec.parse(specFile().readText())

    private fun json(text: String) = JSONObject(text)

    private fun toolUse(name: String, input: String) = """{"type":"tool_use","id":"t","name":"$name","input":$input}"""

    private fun reply(vararg blocks: String) = json("""{"content":[${blocks.joinToString(",")}],"stop_reason":"end_turn"}""")

    private fun text(t: String) = """{"type":"text","text":${JSONObject.quote(t)}}"""

    // ---------- Contrato ----------

    @Test fun `la peticion lleva fecha, idioma, pais y herramientas`() {
        val body = spec.askBody(AssistantRequest("¿dónde veo Maverick?", now, "es", "ES"), search = true)
        assertEquals("claude-haiku-5-5", body.getString("model"))
        val premiumBody = spec.askBody(AssistantRequest("¿dónde veo Maverick?", now, "es", "ES", premium = true), search = true)
        assertEquals("claude-sonnet-5-5", premiumBody.getString("model"))
        val system = body.getString("system")
        assertTrue(system.contains("2026-11-21"))
        assertTrue(system.contains("sábado"))
        assertTrue(system.contains("23:18"))
        assertTrue(system.contains("Europe/Madrid"))
        assertTrue(system.contains("español"))
        assertTrue(system.contains("ES"))
        assertFalse(system.contains("{"))
        val names = toolNames(body)
        assertEquals(listOf("web_search", "create_alarm", "create_event", "create_reminder", "watch_date", "open_in_app", "smart_alert"), names)
        val search = body.getJSONArray("tools").getJSONObject(0)
        assertEquals("ES", search.getJSONObject("user_location").getString("country"))
        assertEquals("Europe/Madrid", search.getJSONObject("user_location").getString("timezone"))
        val message = body.getJSONArray("messages").getJSONObject(0)
        assertEquals("user", message.getString("role"))
        assertEquals("¿dónde veo Maverick?", message.getString("content"))
    }

    @Test fun `sin busqueda no se ofrece web_search y sin pais no hay ubicacion`() {
        val body = spec.askBody(AssistantRequest("hola", now, "en", null), search = false)
        assertEquals(listOf("create_alarm", "create_event", "create_reminder", "watch_date", "open_in_app", "smart_alert"), toolNames(body))
        assertTrue(body.getString("system").contains("English"))
        assertTrue(body.getString("system").contains("desconocido"))
        val withSearch = spec.askBody(AssistantRequest("hola", now, "en", ""), search = true)
        assertFalse(withSearch.getJSONArray("tools").getJSONObject(0).has("user_location"))
    }

    @Test fun `la peticion de vigilancia lleva el tema y report_date`() {
        val body = spec.watchBody(WatchRequest("fecha de las elecciones generales", now, "es", "ES"), search = true)
        assertEquals(listOf("web_search", "report_date"), toolNames(body))
        assertTrue(body.getString("system").contains("«fecha de las elecciones generales»"))
    }

    private fun toolNames(body: JSONObject): List<String> {
        val tools = body.getJSONArray("tools")
        return (0 until tools.length()).map { tools.getJSONObject(it).getString("name") }
    }

    // ---------- Parser: acciones ----------

    @Test fun `alarma de una vez con dia`() {
        val r = AssistantParser.parseReply(
            reply(toolUse("create_alarm", """{"time":"07:00","date":"2026-11-22","label":"  Gimnasio  "}""")), local,
        )
        assertEquals(
            listOf<AssistantAction>(AssistantAction.CreateAlarm(7, 0, LocalDate.of(2026, 11, 22), AssistantRepeat.ONCE, 0, "Gimnasio")),
            r.actions,
        )
        assertEquals(0, r.dropped)
    }

    @Test fun `alarma personalizada de lunes y miercoles`() {
        val r = AssistantParser.parseReply(
            reply(toolUse("create_alarm", """{"time":"6:45","repeat":"custom","days":[1,3,9,0]}""")), local,
        )
        assertEquals(AssistantAction.CreateAlarm(6, 45, null, AssistantRepeat.CUSTOM, 0b101, ""), r.actions.single())
    }

    @Test fun `campos null de la herramienta cuentan como ausentes`() {
        val r = AssistantParser.parseReply(
            reply(toolUse("create_alarm", """{"time":"07:00","date":null,"label":null,"repeat":null}""")), local,
        )
        assertEquals(AssistantAction.CreateAlarm(7, 0, null, AssistantRepeat.ONCE, 0, ""), r.actions.single())
    }

    @Test fun `alarma repetida no lleva dia fijo y la personalizada sin dias se descarta`() {
        val daily = AssistantParser.parseReply(
            reply(toolUse("create_alarm", """{"time":"07:00","date":"2026-12-01","repeat":"weekdays"}""")), local,
        )
        assertNull((daily.actions.single() as AssistantAction.CreateAlarm).date)
        val bad = AssistantParser.parseReply(reply(toolUse("create_alarm", """{"time":"07:00","repeat":"custom","days":[]}""")), local)
        assertTrue(bad.actions.isEmpty())
        assertEquals(1, bad.dropped)
    }

    @Test fun `se descartan alarmas con hora o dia no validos o ya pasados`() {
        val r = AssistantParser.parseReply(
            reply(
                toolUse("create_alarm", """{"time":"25:00"}"""),
                toolUse("create_alarm", """{"time":"7h"}"""),
                toolUse("create_alarm", """{"time":"07:00","date":"2026-11-20"}"""),
                toolUse("create_alarm", """{"time":"23:00","date":"2026-11-21"}"""),
                toolUse("create_alarm", """{"time":"07:00","date":"ayer"}"""),
            ),
            local,
        )
        assertTrue(r.actions.isEmpty())
        assertEquals(5, r.dropped)
    }

    @Test fun `evento de todo el dia con aviso una semana antes`() {
        val r = AssistantParser.parseReply(
            reply(toolUse("create_event", """{"title":"Elecciones","date":"2027-05-23","remind_before_minutes":[10080],"category":"personal"}""")),
            local,
        )
        assertEquals(
            AssistantAction.CreateEvent("Elecciones", LocalDate.of(2027, 5, 23), null, 60, "", listOf(10080), AssistantCategory.PERSONAL),
            r.actions.single(),
        )
    }

    @Test fun `evento con hora, lugar, avisos ordenados y categoria desconocida`() {
        val r = AssistantParser.parseReply(
            reply(
                toolUse(
                    "create_event",
                    """{"title":"Reunión","date":"2026-11-23","time":"10:30","duration_minutes":9999,"location":"Oficina","remind_before_minutes":[15,1440,15,-3,99999],"category":"nada"}""",
                ),
            ),
            local,
        )
        assertEquals(
            AssistantAction.CreateEvent("Reunión", LocalDate.of(2026, 11, 23), LocalTime.of(10, 30), 1440, "Oficina", listOf(1440, 15), AssistantCategory.PERSONAL),
            r.actions.single(),
        )
    }

    @Test fun `evento sin avisos indicados usa 15 minutos y con lista vacia no avisa`() {
        val a = AssistantParser.parseReply(reply(toolUse("create_event", """{"title":"A","date":"2026-11-30"}""")), local)
        assertEquals(listOf(15), (a.actions.single() as AssistantAction.CreateEvent).remindBeforeMinutes)
        val b = AssistantParser.parseReply(reply(toolUse("create_event", """{"title":"B","date":"2026-11-30","remind_before_minutes":[]}""")), local)
        assertEquals(emptyList<Int>(), (b.actions.single() as AssistantAction.CreateEvent).remindBeforeMinutes)
    }

    @Test fun `se descartan eventos pasados o sin titulo`() {
        val r = AssistantParser.parseReply(
            reply(
                toolUse("create_event", """{"title":"Viejo","date":"2026-11-20"}"""),
                toolUse("create_event", """{"title":"   ","date":"2026-11-30"}"""),
                toolUse("create_event", """{"title":"Hoy temprano","date":"2026-11-21","time":"09:00"}"""),
                toolUse("create_event", """{"title":"Hoy tarde","date":"2026-11-21"}"""),
            ),
            local,
        )
        // El de «hoy» de todo el día sí vale; los otros tres no.
        assertEquals(listOf("Hoy tarde"), r.actions.map { (it as AssistantAction.CreateEvent).title })
        assertEquals(3, r.dropped)
    }

    @Test fun `aviso puntual`() {
        val r = AssistantParser.parseReply(
            reply(toolUse("create_reminder", """{"at":"2026-11-22T18:30","text":"Llamar a mamá"}""")), local,
        )
        assertEquals(AssistantAction.CreateReminder(LocalDateTime.of(2026, 11, 22, 18, 30), "Llamar a mamá"), r.actions.single())
        val past = AssistantParser.parseReply(reply(toolUse("create_reminder", """{"at":"2026-11-21T10:00","text":"x"}""")), local)
        assertTrue(past.actions.isEmpty())
        val garbage = AssistantParser.parseReply(reply(toolUse("create_reminder", """{"at":"mañana","text":"x"}""")), local)
        assertEquals(1, garbage.dropped)
    }

    @Test fun `vigilar fecha`() {
        val r = AssistantParser.parseReply(
            reply(toolUse("watch_date", """{"topic":"fecha de las elecciones generales","event_title":"Elecciones generales","remind_before_days":7}""")),
            local,
        )
        assertEquals(AssistantAction.WatchDate("fecha de las elecciones generales", "Elecciones generales", 7), r.actions.single())
        val clamped = AssistantParser.parseReply(reply(toolUse("watch_date", """{"topic":"t","event_title":"e","remind_before_days":900}""")), local)
        assertEquals(60, (clamped.actions.single() as AssistantAction.WatchDate).remindBeforeDays)
    }

    @Test fun `herramienta desconocida o sin entrada se descarta y hay un maximo de acciones`() {
        val r = AssistantParser.parseReply(
            reply(
                toolUse("borrar_todo", """{"x":1}"""),
                """{"type":"tool_use","id":"t","name":"create_alarm"}""",
            ),
            local,
        )
        assertTrue(r.actions.isEmpty())
        assertEquals(2, r.dropped)
        val many = (1..6).map { toolUse("create_reminder", """{"at":"2026-11-22T1$it:00","text":"r$it"}""") }
        val capped = AssistantParser.parseReply(reply(*many.toTypedArray()), local)
        assertEquals(AssistantParser.MAX_ACTIONS, capped.actions.size)
        assertEquals(2, capped.dropped)
    }

    // ---------- Parser: texto y fuentes ----------

    @Test fun `con busqueda web solo cuenta el texto posterior al ultimo resultado`() {
        val r = AssistantParser.parseReply(
            json(
                """{"content":[
                  {"type":"text","text":"Voy a buscarlo."},
                  {"type":"server_tool_use","id":"s","name":"web_search","input":{"query":"maverick"}},
                  {"type":"web_search_tool_result","tool_use_id":"s","content":[
                     {"type":"web_search_result","title":"Dónde ver Maverick","url":"https://www.justwatch.com/es/pelicula/top-gun-maverick","encrypted_content":"xx"},
                     {"type":"web_search_result","title":"Insegura","url":"http://ejemplo.com/a"}]},
                  {"type":"text","text":"Está en Movistar Plus+ ","citations":[{"type":"web_search_result_location","url":"https://www.justwatch.com/es/pelicula/top-gun-maverick","title":"JustWatch"}]},
                  {"type":"text","text":"y en alquiler."}
                ],"stop_reason":"end_turn"}""",
            ),
            local,
        )
        assertEquals("Está en Movistar Plus+ y en alquiler.", r.text)
        // Dedupe por URL (gana la primera vista) y fuera el enlace http.
        assertEquals(listOf(Source("Dónde ver Maverick", "https://www.justwatch.com/es/pelicula/top-gun-maverick")), r.sources)
    }

    @Test fun `sin busqueda se junta todo el texto y se limpia`() {
        val r = AssistantParser.parseReply(
            reply(text("  Te propongo\n esta   alarma. "), toolUse("create_alarm", """{"time":"07:00"}""")), local,
        )
        assertEquals("Te propongo esta alarma.", r.text)
        assertEquals(1, r.actions.size)
    }

    @Test fun `una fuente sin titulo enseña el dominio y los enlaces raros se descartan`() {
        val r = AssistantParser.parseReply(
            json(
                """{"content":[
                  {"type":"web_search_tool_result","content":[
                    {"type":"web_search_result","title":"","url":"https://www.boe.es/x"},
                    {"type":"web_search_result","title":"mal","url":"https://a b.com"},
                    {"type":"web_search_result","title":"js","url":"javascript:alert(1)"}]},
                  {"type":"text","text":"ok"}]}""",
            ),
            local,
        )
        assertEquals(listOf(Source("boe.es", "https://www.boe.es/x")), r.sources)
    }

    // ---------- Parser: vigilancia ----------

    private fun report(input: String) = reply(toolUse("report_date", input))

    @Test fun `vigilancia con fecha confirmada`() {
        val o = AssistantParser.parseWatch(report("""{"found":true,"date":"2027-05-23","note":"Según el BOE."}"""), local)
        assertTrue(o.found)
        assertEquals(LocalDate.of(2027, 5, 23), o.date)
        assertEquals("Según el BOE.", o.note)
    }

    @Test fun `vigilancia sin fecha, con fecha pasada o sin informe no cuenta como encontrada`() {
        assertFalse(AssistantParser.parseWatch(report("""{"found":false,"note":"Aún no hay."}"""), local).found)
        assertFalse(AssistantParser.parseWatch(report("""{"found":true,"date":"2026-01-01","note":"vieja"}"""), local).found)
        assertFalse(AssistantParser.parseWatch(report("""{"found":true,"date":"pronto","note":"?"}"""), local).found)
        assertFalse(AssistantParser.parseWatch(reply(text("no sé")), local).found)
    }

    // ---------- Servicio ----------

    private class Fake(private vararg val replies: HttpReply) : AssistantTransport {
        val urls = mutableListOf<String>()
        val headers = mutableListOf<Map<String, String>>()
        val bodies = mutableListOf<JSONObject>()
        override fun post(url: String, headers: Map<String, String>, body: String, timeoutMs: Int): HttpReply {
            urls.add(url)
            this.headers.add(headers)
            bodies.add(JSONObject(body))
            return replies[minOf(urls.size - 1, replies.size - 1)]
        }
    }

    private val okAlarm = HttpReply(200, reply(text("Te propongo una alarma."), toolUse("create_alarm", """{"time":"07:00"}""")).toString())
    private val request = AssistantRequest("despiértame a las 7", now, "es", "ES")

    @Test fun `modo servidor manda solo texto, fecha, idioma y pais`() {
        val fake = Fake(okAlarm)
        val outcome = AssistantService(fake, spec).ask(AssistantEndpoint.Server("https://srv.example"), request)
        assertEquals("https://srv.example/asistente", fake.urls.single())
        val sent = fake.bodies.single()
        assertEquals("despiértame a las 7", sent.getString("text"))
        assertEquals("es", sent.getString("language"))
        assertEquals("ES", sent.getString("country"))
        assertEquals("Europe/Madrid", sent.getString("zone"))
        assertEquals("2026-11-21T23:18:00+01:00", sent.getString("now"))
        assertFalse(sent.has("system"))
        assertFalse(fake.headers.single().containsKey("x-api-key"))
        val result = (outcome as AssistantOutcome.Success).value
        assertEquals("Te propongo una alarma.", result.text)
        assertEquals(1, result.actions.size)
    }

    @Test fun `modo directo usa la clave y la version de la API`() {
        val fake = Fake(okAlarm)
        val outcome = AssistantService(fake, spec).ask(AssistantEndpoint.Direct("sk-test"), request)
        assertEquals(AssistantService.ANTHROPIC_URL, fake.urls.single())
        assertEquals("sk-test", fake.headers.single()["x-api-key"])
        assertEquals("2023-06-01", fake.headers.single()["anthropic-version"])
        assertTrue(toolNames(fake.bodies.single()).contains("web_search"))
        assertTrue(outcome is AssistantOutcome.Success)
    }

    @Test fun `si la API rechaza la busqueda se repite sin ella`() {
        val fake = Fake(HttpReply(400, """{"error":{"message":"tool not supported"}}"""), okAlarm)
        val outcome = AssistantService(fake, spec).ask(AssistantEndpoint.Direct("k"), request)
        assertEquals(2, fake.urls.size)
        assertFalse(toolNames(fake.bodies[1]).contains("web_search"))
        assertTrue(outcome is AssistantOutcome.Success)
    }

    @Test fun `un 400 que persiste sin busqueda es un fallo del servidor`() {
        val fake = Fake(HttpReply(400, """{"error":{"message":"bad"}}"""))
        val outcome = AssistantService(fake, spec).ask(AssistantEndpoint.Direct("k"), request)
        assertEquals(2, fake.urls.size)
        val failure = outcome as AssistantOutcome.Failure
        assertEquals(FailureKind.SERVER, failure.kind)
        assertTrue(failure.detail.startsWith("400"))
    }

    @Test fun `pause_turn continua y junta el contenido`() {
        val first = HttpReply(
            200,
            """{"content":[{"type":"text","text":"Buscando."},{"type":"server_tool_use","id":"s","name":"web_search","input":{"query":"q"}}],"stop_reason":"pause_turn"}""",
        )
        val second = HttpReply(
            200,
            """{"content":[{"type":"web_search_tool_result","tool_use_id":"s","content":[{"type":"web_search_result","title":"T","url":"https://t.es/x"}]},{"type":"text","text":"Resultado final."}],"stop_reason":"end_turn"}""",
        )
        val fake = Fake(first, second)
        val outcome = AssistantService(fake, spec).ask(AssistantEndpoint.Direct("k"), request)
        assertEquals(2, fake.urls.size)
        val messages = fake.bodies[1].getJSONArray("messages")
        assertEquals(2, messages.length())
        assertEquals("assistant", messages.getJSONObject(1).getString("role"))
        val result = (outcome as AssistantOutcome.Success).value
        assertEquals("Resultado final.", result.text)
        assertEquals(listOf(Source("T", "https://t.es/x")), result.sources)
    }

    @Test fun `pause_turn no se repite sin fin`() {
        val pause = HttpReply(200, """{"content":[{"type":"text","text":"."}],"stop_reason":"pause_turn"}""")
        val fake = Fake(pause)
        val outcome = AssistantService(fake, spec).ask(AssistantEndpoint.Direct("k"), request)
        assertEquals(1 + AssistantService.MAX_CONTINUATIONS, fake.urls.size)
        assertTrue(outcome is AssistantOutcome.Success)
    }

    @Test fun `errores de red y de la API`() {
        fun kind(reply: HttpReply): FailureKind =
            (AssistantService(Fake(reply), spec).ask(AssistantEndpoint.Server("https://s"), request) as AssistantOutcome.Failure).kind
        assertEquals(FailureKind.OFFLINE, kind(HttpReply(0, "timeout")))
        assertEquals(FailureKind.UNAUTHORIZED, kind(HttpReply(401, "{}")))
        assertEquals(FailureKind.UNAUTHORIZED, kind(HttpReply(403, "{}")))
        assertEquals(FailureKind.RATE_LIMITED, kind(HttpReply(429, """{"error":"demasiadas peticiones"}""")))
        assertEquals(FailureKind.SERVER, kind(HttpReply(502, """{"error":"api 500"}""")))
        assertEquals(FailureKind.BAD_RESPONSE, kind(HttpReply(200, "no es json")))
    }

    @Test fun `sin configurar no se llama a nada`() {
        val fake = Fake(okAlarm)
        val service = AssistantService(fake, spec)
        assertEquals(FailureKind.NOT_CONFIGURED, (service.ask(AssistantEndpoint.None, request) as AssistantOutcome.Failure).kind)
        assertEquals(
            FailureKind.NOT_CONFIGURED,
            (service.checkWatch(AssistantEndpoint.None, WatchRequest("t", now, "es", null)) as AssistantOutcome.Failure).kind,
        )
        assertTrue(fake.urls.isEmpty())
    }

    @Test fun `vigilancia por servidor y directa`() {
        val found = HttpReply(200, report("""{"found":true,"date":"2027-05-23","note":"BOE"}""").toString())
        val server = Fake(found)
        val a = AssistantService(server, spec).checkWatch(AssistantEndpoint.Server("https://srv"), WatchRequest("elecciones", now, "es", "ES"))
        assertEquals("https://srv/vigilante", server.urls.single())
        assertEquals("elecciones", server.bodies.single().getString("topic"))
        assertTrue((a as AssistantOutcome.Success).value.found)
        val direct = Fake(found)
        val b = AssistantService(direct, spec).checkWatch(AssistantEndpoint.Direct("k"), WatchRequest("elecciones", now, "es", "ES"))
        assertEquals(listOf("web_search", "report_date"), toolNames(direct.bodies.single()))
        assertEquals(LocalDate.of(2027, 5, 23), (b as AssistantOutcome.Success).value.date)
    }

    // ---------- Avisos inteligentes, abrir cosas y conversación ----------

    @Test fun `aviso inteligente de Bitcoin con ventana de comprobacion`() {
        val a = AssistantParser.parseAction(
            "smart_alert",
            json("""{"check":"web","topic":"precio de Bitcoin en dólares","condition":"supera 80000 dólares","from":"2026-11-22T08:00","until":"2026-11-22T23:00","message":"Bitcoin supera 80.000 $"}"""),
            local,
        ) as AssistantAction.SmartAlert
        assertEquals(SmartCheck.WEB, a.check)
        assertEquals(LocalDateTime.of(2026, 11, 22, 8, 0), a.from)
        assertEquals(LocalDateTime.of(2026, 11, 22, 23, 0), a.until)
        assertNull(a.event)
    }

    @Test fun `aviso de lluvia, desde ahora y con evento y compartir`() {
        val rain = AssistantParser.parseAction(
            "smart_alert", json("""{"check":"rain","topic":"","from":"2026-11-22T08:15","message":"Coge el paraguas"}"""), local,
        ) as AssistantAction.SmartAlert
        assertEquals(SmartCheck.RAIN, rain.check)
        assertEquals(rain.from, rain.until)
        val match = AssistantParser.parseAction(
            "smart_alert",
            json("""{"check":"web","topic":"partido del Real Madrid","condition":"se ha suspendido","from":"2026-11-21T20:00","until":"2026-11-22T21:00","message":"Partido suspendido","event":{"title":"Cena","date":"2026-11-22","time":"21:00"},"share_with":"grupo Futboleros"}"""),
            local,
        ) as AssistantAction.SmartAlert
        // «Desde ahora»: la primera comprobación, en un minuto.
        assertEquals(local.plusMinutes(1).withSecond(0), match.from)
        assertEquals("Cena", match.event?.title)
        assertEquals("grupo Futboleros", match.shareWith)
        // Ya pasado, sin tema o con un evento mal formado: se descarta.
        assertNull(AssistantParser.parseAction("smart_alert", json("""{"check":"web","topic":"x","from":"2026-11-20T08:00","message":"m"}"""), local))
        assertNull(AssistantParser.parseAction("smart_alert", json("""{"check":"web","topic":"","from":"2026-11-22T08:00","message":"m"}"""), local))
        assertNull(AssistantParser.parseAction("smart_alert", json("""{"check":"web","topic":"x","from":"2026-11-22T08:00","message":"m","event":{"title":""}}"""), local))
    }

    @Test fun `abrir La 1 manana a las 7 o la radio ya`() {
        val tv = AssistantParser.parseAction("open_in_app", json("""{"target":"tv","value":"La 1","at":"2026-11-22T07:00"}"""), local) as AssistantAction.OpenInApp
        assertEquals(AppTarget.TV, tv.target)
        assertEquals(LocalDateTime.of(2026, 11, 22, 7, 0), tv.at)
        val radio = AssistantParser.parseAction("open_in_app", json("""{"target":"RADIO","value":"Cadena SER"}"""), local) as AssistantAction.OpenInApp
        assertNull(radio.at)
        assertNull(AssistantParser.parseAction("open_in_app", json("""{"target":"navigate"}"""), local))
        assertNull(AssistantParser.parseAction("open_in_app", json("""{"target":"tv","at":"2026-11-20T07:00"}"""), local))
        assertNull(AssistantParser.parseAction("open_in_app", json("""{"target":"cocina"}"""), local))
    }

    @Test fun `resultado de una comprobacion`() {
        val r = AssistantParser.parseCheck(reply(toolUse("report_check", """{"met":true,"settled":false,"summary":"Bitcoin cotiza a 81.200 $ (CoinDesk, 10:05)."}""")))
        assertTrue(r.met)
        assertFalse(r.settled)
        assertTrue(r.summary.contains("81.200"))
        assertFalse(AssistantParser.parseCheck(reply(text("no sé"))).met)
    }

    @Test fun `la comprobacion lleva la condicion y report_check`() {
        val body = spec.checkBody(CheckRequest("precio de Bitcoin", "supera 80000", now, "es", "ES"), search = true)
        assertEquals(listOf("web_search", "report_check"), toolNames(body))
        assertTrue(body.getString("system").contains("supera 80000"))
        assertFalse(body.getString("system").contains("{condition}"))
        assertEquals("claude-haiku-5-5", body.getString("model"))
    }

    @Test fun `la conversacion sigue con historial alternado y acabado en el asistente`() {
        val history = listOf(Turn(false, "hola"), Turn(true, "¿qué tiempo hace?"), Turn(true, "en Madrid"), Turn(false, "Soleado"), Turn(true, "sin respuesta"))
        val body = spec.askBody(AssistantRequest("¿y mañana?", now, "es", "ES", history = history), search = false)
        val messages = body.getJSONArray("messages")
        assertEquals(3, messages.length())
        assertEquals("user", messages.getJSONObject(0).getString("role"))
        assertEquals("¿qué tiempo hace?\nen Madrid", messages.getJSONObject(0).getString("content"))
        assertEquals("assistant", messages.getJSONObject(1).getString("role"))
        assertEquals("¿y mañana?", messages.getJSONObject(2).getString("content"))
    }

    @Test fun `reparto de comprobaciones y lluvia`() {
        val h = 3_600_000L
        assertEquals(0L, SmartAlertLogic.step(0, 0))
        assertEquals(30 * 60_000L, SmartAlertLogic.step(0, h))
        assertEquals(6 * h, SmartAlertLogic.step(0, 7 * 24 * h))
        val alert = StoredSmartAlert(1, SmartCheck.WEB, "t", "c", 0, 15 * h, "m", null, "", nextAt = 0, checks = 1)
        assertEquals(15 * h / 7, SmartAlertLogic.nextAfter(alert, 0))
        assertNull(SmartAlertLogic.nextAfter(alert.copy(checks = SmartAlertLogic.MAX_CHECKS), 0))
        assertNull(SmartAlertLogic.nextAfter(alert.copy(nextAt = 15 * h), 15 * h))
        val day = LocalDateTime.of(2026, 11, 22, 8, 15)
        fun hour(hh: Int, code: Int, pct: Int = 0) = com.wakeagenda.app.weather.HourSample(day.withHour(hh).withMinute(0), 10.0, code, pct, 0.0, 0.0, 50, 0.0, true)
        assertTrue(SmartAlertLogic.isRainy(listOf(hour(9, 3), hour(17, 61)), day))
        assertTrue(SmartAlertLogic.isRainy(listOf(hour(12, 3, pct = 70)), day))
        assertFalse(SmartAlertLogic.isRainy(listOf(hour(6, 63), hour(12, 2)), day))
    }

    @Test fun `la radio se encuentra por su nombre`() {
        assertEquals("Cadena SER", AppOpener.findStation("la SER", emptyList(), "ES")?.name)
        assertNull(AppOpener.findStation("", emptyList(), "ES"))
    }

    @Test fun `el resumen se corta en una frase completa`() {
        val long = "El escrutinio no es definitivo. Según 29n.voto, PP 132 escaños, PSOE 116, Vox 52; el escrutinio oficial empieza el 4 de diciembre. Un medio habla de escaños distintos y de otras cosas que no caben."
        val cut = AssistantText.cutAtSentence(long, 160)
        assertTrue(cut.endsWith("diciembre."))
        assertEquals("El escrutinio no es definitivo.", AssistantText.firstSentence(long))
        assertTrue(AssistantText.cutAtSentence("una frase larga sin puntos que hay que cortar por algún sitio razonable", 30).endsWith("…"))
    }
}
