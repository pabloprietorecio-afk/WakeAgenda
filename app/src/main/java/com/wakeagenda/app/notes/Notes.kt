package com.wakeagenda.app.notes

import com.wakeagenda.app.data.local.NoteDao
import com.wakeagenda.app.data.local.NoteEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Nota sin fecha (un pósit): texto libre, color de la paleta [NoteColors] y si va fijada arriba. */
data class Note(
    val id: Long = 0,
    val text: String,
    val color: Int = 0,
    val pinned: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = createdAt,
)

/** Paleta de pósits: claros y planos, con un tono para el texto que se lee bien encima (también en modo oscuro). */
object NoteColors {
    /** Fondo ARGB de cada color (amarillo, rosa, verde, azul, naranja, lila). */
    val backgrounds: List<Long> = listOf(0xFFFFE680, 0xFFFFB8C9, 0xFFB9EDB0, 0xFFB5DBFF, 0xFFFFC98A, 0xFFD9C4FF)

    /** Tono algo más intenso de cada color: la esquina doblada y el borde del elegido. */
    val accents: List<Long> = listOf(0xFFF2C230, 0xFFF07FA0, 0xFF6FCB62, 0xFF62A9F0, 0xFFF59A3C, 0xFFA787F0)

    /** Texto sobre un pósit (siempre oscuro: el papel es claro en los dos modos). */
    const val INK: Long = 0xFF2B2A33

    val count: Int get() = backgrounds.size

    fun safe(index: Int): Int = index.mod(count)
}

fun NoteEntity.toNote() = Note(id, text, NoteColors.safe(color), pinned, createdAt, updatedAt)

fun Note.toEntity() = NoteEntity(id, text, NoteColors.safe(color), pinned, createdAt, updatedAt)

/** Notas guardadas en la base de datos de la app (no se sincronizan con ningún calendario: no llevan fecha). */
@Singleton
class NotesRepository @Inject constructor(private val dao: NoteDao) {

    val notes: Flow<List<Note>> = dao.observeAll().map { list -> list.map { it.toNote() } }

    /** Guarda una nota nueva con [text]; sin color dado, se van turnando los de la paleta. Devuelve la nota guardada. */
    suspend fun add(text: String, color: Int? = null): Note {
        val now = System.currentTimeMillis()
        val chosen = color ?: dao.count().mod(NoteColors.count)
        val note = Note(text = text.trim(), color = chosen, createdAt = now, updatedAt = now)
        return note.copy(id = dao.upsert(note.toEntity()))
    }

    /** Cambia una nota existente (texto, color o fijada); la fecha de cambio pasa a ser ahora. */
    suspend fun update(note: Note) {
        dao.upsert(note.copy(text = note.text.trim(), updatedAt = System.currentTimeMillis()).toEntity())
    }

    /** Vuelve a poner una nota tal cual estaba (para «Deshacer» tras borrarla). */
    suspend fun restore(note: Note) {
        dao.upsert(note.toEntity())
    }

    suspend fun delete(id: Long) = dao.delete(id)
}
