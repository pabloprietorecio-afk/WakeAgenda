package com.wakeagenda.app.domain.model

import com.wakeagenda.app.i18n.tr
import java.text.Normalizer

/** Tipo de evento que se reconoce por palabras del título para sugerir una descripción. */
enum class DescriptionFamily { BIRTHDAY, MEAL, HEALTH, MEETING, TRAVEL }

/**
 * Descripción por defecto de un evento según su título. Se reconocen algunas palabras en español e inglés (sin tildes
 * ni mayúsculas); si no hay ninguna, se propone un texto genérico con el título. El texto sugerido sale en el idioma
 * de la app.
 */
object DescriptionSuggestion {

    private val keywords: List<Pair<DescriptionFamily, List<String>>> = listOf(
        DescriptionFamily.BIRTHDAY to listOf("cumple", "birthday", "bday"),
        DescriptionFamily.MEAL to listOf("comida", "cena", "almuerzo", "desayuno", "restaurante", "lunch", "dinner", "breakfast", "brunch"),
        DescriptionFamily.HEALTH to listOf("medico", "doctor", "dentista", "revision", "hospital", "analitica", "fisio", "dentist", "checkup"),
        DescriptionFamily.MEETING to listOf("reunion", "junta", "meeting", "videollamada", "llamada", "call", "entrevista", "interview"),
        DescriptionFamily.TRAVEL to listOf("viaje", "vuelo", "tren", "aeropuerto", "flight", "trip", "train", "airport"),
    )

    private fun normalize(text: String): String =
        Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")

    /** Tipo reconocido en el [title], o null si no encaja con ninguno. */
    fun familyOf(title: String): DescriptionFamily? {
        val t = normalize(title)
        if (t.isBlank()) return null
        return keywords.firstOrNull { (_, words) -> words.any { it in t } }?.first
    }

    /** Descripción sugerida; vacía si el título está en blanco. */
    fun suggest(title: String): String {
        val clean = title.trim()
        if (clean.isEmpty()) return ""
        return when (familyOf(clean)) {
            DescriptionFamily.BIRTHDAY -> tr(
                "Felicitar y llevar un regalo.",
                "Send wishes and bring a gift.",
                "Souhaiter bon anniversaire et apporter un cadeau.",
                "Gratulieren und ein Geschenk mitbringen.",
                "Fare gli auguri e portare un regalo.",
                "お祝いの言葉を送り、プレゼントを持っていきましょう。",
            )
            DescriptionFamily.MEAL -> tr(
                "Confirmar la reserva y la hora con los asistentes.",
                "Confirm the booking and the time with everyone.",
                "Confirmer la réservation et l’heure avec les participants.",
                "Reservierung und Uhrzeit mit allen bestätigen.",
                "Confermare la prenotazione e l’orario con i partecipanti.",
                "予約と時間をみんなに確認しましょう。",
            )
            DescriptionFamily.HEALTH -> tr(
                "Llevar la tarjeta sanitaria y los informes anteriores.",
                "Bring the health card and previous reports.",
                "Apporter la carte de santé et les comptes rendus précédents.",
                "Gesundheitskarte und frühere Befunde mitnehmen.",
                "Portare la tessera sanitaria e i referti precedenti.",
                "保険証とこれまでの検査結果を持っていきましょう。",
            )
            DescriptionFamily.MEETING -> tr(
                "Preparar los puntos a tratar y el enlace de la reunión.",
                "Prepare the topics to discuss and the meeting link.",
                "Préparer les points à aborder et le lien de la réunion.",
                "Gesprächspunkte und Meeting-Link vorbereiten.",
                "Preparare i punti da trattare e il link della riunione.",
                "話し合う議題と会議のリンクを準備しましょう。",
            )
            DescriptionFamily.TRAVEL -> tr(
                "Revisar documentación, billetes y equipaje.",
                "Check documents, tickets and luggage.",
                "Vérifier les papiers, les billets et les bagages.",
                "Dokumente, Tickets und Gepäck prüfen.",
                "Controllare documenti, biglietti e bagagli.",
                "書類、チケット、荷物を確認しましょう。",
            )
            null -> tr(
                "Notas sobre «$clean».",
                "Notes about “$clean”.",
                "Notes sur « $clean ».",
                "Notizen zu „$clean“.",
                "Note su «$clean».",
                "「${clean}」についてのメモ。",
            )
        }
    }
}
