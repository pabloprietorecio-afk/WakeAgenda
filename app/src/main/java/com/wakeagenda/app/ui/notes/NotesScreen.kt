package com.wakeagenda.app.ui.notes

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.StickyNote2
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.notes.Note
import com.wakeagenda.app.notes.NoteColors
import com.wakeagenda.app.notes.NotesRepository
import com.wakeagenda.app.ui.components.BigButton
import com.wakeagenda.app.ui.components.ButtonStyle
import com.wakeagenda.app.ui.components.DictationButton
import com.wakeagenda.app.ui.components.IconBadge
import com.wakeagenda.app.ui.theme.Amber
import com.wakeagenda.app.ui.theme.AmberSoft
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class NotesViewModel @Inject constructor(private val repository: NotesRepository) : ViewModel() {
    /** null mientras se leen por primera vez (para no enseñar «sin notas» un instante). */
    val notes: StateFlow<List<Note>?> = repository.notes.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun add(text: String, color: Int) {
        if (text.isBlank()) return
        viewModelScope.launch { repository.add(text, color) }
    }

    fun update(note: Note) {
        if (note.text.isBlank()) return
        viewModelScope.launch { repository.update(note) }
    }

    fun togglePin(note: Note) = update(note.copy(pinned = !note.pinned))

    fun delete(note: Note) {
        viewModelScope.launch { repository.delete(note.id) }
    }

    fun restore(note: Note) {
        viewModelScope.launch { repository.restore(note) }
    }
}

private fun Long.asColor() = Color(this)

/**
 * Notas sin fecha, como pósits de colores: lo que hay que recordar «algún día» (la lista de la compra, una idea, un
 * número). Se escriben aquí o se dictan («apunta comprar pilas»: sin fecha va a notas; con fecha, a la agenda).
 * Tocar un pósit lo abre para cambiarlo, fijarlo arriba, cambiarle el color o borrarlo (con «Deshacer»).
 */
@Composable
fun NotesScreen(onBack: () -> Unit, viewModel: NotesViewModel = hiltViewModel()) {
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("wakeagenda_prefs", android.content.Context.MODE_PRIVATE) }
    // Vista de dos columnas (pósits) o de una (lista); se recuerda la elegida.
    var listView by remember { mutableStateOf(prefs.getBoolean(PREF_LIST_VIEW, false)) }
    /** Nota abierta en el editor: null = ninguna; con id 0 = nueva. */
    var editing by remember { mutableStateOf<Note?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val deleteWithUndo: (Note) -> Unit = { note ->
        viewModel.delete(note)
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(
                message = tr("Nota borrada", "Note deleted", "Note supprimée", "Notiz gelöscht", "Nota eliminata", "メモを削除しました"),
                actionLabel = tr("Deshacer", "Undo", "Annuler", "Rückgängig", "Annulla", "元に戻す"),
                duration = SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed) viewModel.restore(note)
        }
    }

    editing?.let { note ->
        NoteEditorDialog(
            initial = note,
            onSave = { saved ->
                editing = null
                if (saved.id == 0L) viewModel.add(saved.text, saved.color) else viewModel.update(saved)
            },
            onDelete = if (note.id != 0L) ({ editing = null; deleteWithUndo(note) }) else null,
            onDismiss = { editing = null },
        )
    }

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 16.dp),
        ) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.size(52.dp)) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = tr("Volver", "Back", "Retour", "Zurück", "Indietro", "戻る"),
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
                Column(Modifier.weight(1f).padding(start = 4.dp)) {
                    Text(
                        tr("Notas", "Notes", "Notes", "Notizen", "Note", "メモ"),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        countText(notes?.size ?: 0),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                // Pósits en dos columnas o lista a todo el ancho.
                Surface(
                    onClick = {
                        listView = !listView
                        prefs.edit().putBoolean(PREF_LIST_VIEW, listView).apply()
                    },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface,
                    contentColor = Amber,
                    shadowElevation = 4.dp,
                    modifier = Modifier.size(48.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            if (listView) Icons.Rounded.GridView else Icons.Rounded.ViewAgenda,
                            contentDescription = if (listView) tr("Ver como pósits", "Show as sticky notes", "Afficher en post-it", "Als Haftnotizen zeigen", "Mostra come post-it", "付箋で表示")
                            else tr("Ver como lista", "Show as a list", "Afficher en liste", "Als Liste zeigen", "Mostra come elenco", "リストで表示"),
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }
            }

            val shown = notes
            when {
                shown == null -> Spacer(Modifier.weight(1f))
                shown.isEmpty() -> EmptyNotes(Modifier.weight(1f).fillMaxWidth())
                else -> LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Fixed(if (listView) 1 else 2),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalItemSpacing = 12.dp,
                ) {
                    items(shown, key = { it.id }) { note ->
                        StickyNote(
                            note = note,
                            wide = listView,
                            onClick = { editing = note },
                            onTogglePin = { viewModel.togglePin(note) },
                        )
                    }
                }
            }

            // «Nueva nota» y, al lado, el micrófono para dictarla («apunta comprar pilas»).
            Row(
                Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BigButton(
                    text = tr("Nueva nota", "New note", "Nouvelle note", "Neue Notiz", "Nuova nota", "新しいメモ"),
                    onClick = { editing = Note(text = "", color = (notes?.size ?: 0).mod(NoteColors.count)) },
                    icon = Icons.Rounded.Add,
                    style = ButtonStyle.Orange,
                    compact = true,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    onClick = { context.startActivity(com.wakeagenda.app.voice.VoiceCommandActivity.intent(context, note = true)) },
                    shape = CircleShape,
                    color = Color.Transparent,
                    shadowElevation = 4.dp,
                    modifier = Modifier.size(54.dp),
                ) {
                    Box(
                        Modifier.background(Brush.linearGradient(listOf(Color(0xFFFF7A59), Color(0xFFE5484D)))),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Mic,
                            contentDescription = tr("Dictar una nota", "Dictate a note", "Dicter une note", "Notiz diktieren", "Detta una nota", "メモを音声で入力"),
                            tint = Color.White,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 76.dp))
    }
}

private const val PREF_LIST_VIEW = "notes_list_view"

private fun countText(n: Int): String = when (n) {
    0 -> tr("Sin fecha: lo que no quieres olvidar", "No date: things you don’t want to forget", "Sans date : ce que tu ne veux pas oublier", "Ohne Datum: was du nicht vergessen willst", "Senza data: ciò che non vuoi dimenticare", "日付なし：忘れたくないこと")
    1 -> tr("1 nota", "1 note", "1 note", "1 Notiz", "1 nota", "メモ 1 件")
    else -> tr("$n notas", "$n notes", "$n notes", "$n Notizen", "$n note", "メモ $n 件")
}

@Composable
private fun EmptyNotes(modifier: Modifier = Modifier) {
    Column(modifier.padding(top = 32.dp, start = 12.dp, end = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        IconBadge(Icons.Rounded.StickyNote2, tint = Amber, background = AmberSoft, size = 96.dp)
        Spacer(Modifier.height(14.dp))
        Text(
            tr("Aún no hay notas", "No notes yet", "Pas encore de notes", "Noch keine Notizen", "Ancora nessuna nota", "まだメモがありません"),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            tr(
                "Escribe una o díctala: «apunta comprar pilas». Si dices una fecha, va a la agenda.",
                "Write one or dictate it: “note buy batteries”. If you say a date, it goes to the agenda.",
                "Écris-en une ou dicte-la : « note acheter des piles ». Si tu dis une date, elle va dans l’agenda.",
                "Schreib eine oder diktiere sie: „notiere Batterien kaufen“. Mit Datum kommt sie in die Agenda.",
                "Scrivine una o dettala: «annota comprare le pile». Se dici una data, va in agenda.",
                "書くか話して追加：「電池を買うとメモして」。日付を言うとアジェンダに入ります。",
            ),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

/**
 * Un pósit: papel de color plano, esquina inferior doblada y, si está fijada, la chincheta arriba. Se inclina un
 * pelín (a un lado o al otro según la nota) para que el tablero no parezca una tabla; en la vista de lista va recto.
 */
@Composable
private fun StickyNote(
    note: Note,
    wide: Boolean,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val paper = NoteColors.backgrounds[NoteColors.safe(note.color)].asColor()
    val fold = NoteColors.accents[NoteColors.safe(note.color)].asColor()
    val ink = NoteColors.INK.asColor()
    val shape = RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 6.dp, bottomEnd = 22.dp)
    val tilt = if (wide) 0f else if (note.id % 2 == 0L) -1.2f else 1.2f
    Box(
        modifier
            .rotate(tilt)
            .fillMaxWidth()
            .heightIn(min = if (wide) 64.dp else 112.dp)
            .clip(shape)
            .background(paper)
            .clickable(onClick = onClick)
            .animateContentSize(),
    ) {
        // Esquina doblada (abajo a la derecha), del tono más intenso del mismo color.
        Canvas(Modifier.align(Alignment.BottomEnd).size(22.dp)) {
            val path = Path().apply {
                moveTo(0f, size.height)
                lineTo(0f, 0f)
                lineTo(size.width, 0f)
                close()
            }
            drawPath(path, fold)
        }
        Column(Modifier.padding(start = 14.dp, top = 12.dp, end = 10.dp, bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    note.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = ink,
                    maxLines = if (wide) 6 else 10,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 4.dp),
                )
                val pinLabel = if (note.pinned) tr("Soltar", "Unpin", "Détacher", "Lösen", "Sblocca", "固定を解除")
                else tr("Fijar arriba", "Pin to top", "Épingler en haut", "Oben anheften", "Fissa in alto", "上に固定")
                Box(
                    Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onTogglePin)
                        .semantics { contentDescription = pinLabel },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (note.pinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                        contentDescription = null,
                        tint = if (note.pinned) Color(0xFFE5484D) else ink.copy(alpha = 0.35f),
                        modifier = Modifier.size(20.dp).rotate(30f),
                    )
                }
            }
        }
    }
}

/**
 * Editor de una nota: el propio pósit a lo grande, con su texto (se puede dictar), la paleta de colores y, si ya existía,
 * «Borrar». Guardar sin texto no guarda nada.
 */
@Composable
private fun NoteEditorDialog(
    initial: Note,
    onSave: (Note) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    var text by rememberSaveable { mutableStateOf(initial.text) }
    var color by rememberSaveable { mutableStateOf(NoteColors.safe(initial.color)) }
    var pinned by rememberSaveable { mutableStateOf(initial.pinned) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (initial.id == 0L) runCatching { focus.requestFocus() } }
    val paper = NoteColors.backgrounds[color].asColor()
    val ink = NoteColors.INK.asColor()
    val save = { if (text.isNotBlank()) onSave(initial.copy(text = text.trim(), color = color, pinned = pinned)) else onDismiss() }

    Dialog(onDismissRequest = save, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 8.dp, bottomEnd = 28.dp))
                .background(paper)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (initial.id == 0L) tr("Nueva nota", "New note", "Nouvelle note", "Neue Notiz", "Nuova nota", "新しいメモ")
                    else tr("Nota", "Note", "Note", "Notiz", "Nota", "メモ"),
                    style = MaterialTheme.typography.titleLarge,
                    color = ink,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { pinned = !pinned }) {
                    Icon(
                        if (pinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                        contentDescription = if (pinned) tr("Soltar", "Unpin", "Détacher", "Lösen", "Sblocca", "固定を解除")
                        else tr("Fijar arriba", "Pin to top", "Épingler en haut", "Oben anheften", "Fissa in alto", "上に固定"),
                        tint = if (pinned) Color(0xFFE5484D) else ink.copy(alpha = 0.55f),
                        modifier = Modifier.rotate(30f),
                    )
                }
                if (onDelete != null) {
                    IconButton(onClick = onDelete) {
                        Icon(
                            Icons.Rounded.Delete,
                            contentDescription = tr("Borrar la nota", "Delete note", "Supprimer la note", "Notiz löschen", "Elimina la nota", "メモを削除"),
                            tint = ink.copy(alpha = 0.7f),
                        )
                    }
                }
            }
            Box {
                TextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = {
                        Text(
                            tr("Escribe aquí…", "Write here…", "Écris ici…", "Hier schreiben …", "Scrivi qui…", "ここに書く…"),
                            color = ink.copy(alpha = 0.45f),
                        )
                    },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = ink),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.White.copy(alpha = 0.35f),
                        unfocusedContainerColor = Color.White.copy(alpha = 0.35f),
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        cursorColor = ink,
                    ),
                    shape = RoundedCornerShape(14.dp),
                    minLines = 5,
                    maxLines = 12,
                    modifier = Modifier.fillMaxWidth().focusRequester(focus).padding(end = 0.dp),
                )
                // Dictar el texto: se añade al final de lo escrito.
                DictationButton(
                    onResult = { spoken ->
                        // «punto», «coma», «punto y aparte»… → signos; mayúscula solo si empieza frase.
                        val language = com.wakeagenda.app.i18n.LanguageManager.currentOrDefault()
                        val before = text.trimEnd()
                        val newSentence = before.isEmpty() || before.last() in ".?!…\n。？！"
                        val piece = com.wakeagenda.app.ui.components.SpokenPunctuation.apply(spoken, language, capitalizeStart = newSentence)
                        text = when {
                            before.isEmpty() -> piece
                            text.endsWith("\n") -> text + piece
                            piece.firstOrNull() in setOf('.', ',', ';', ':', '?', '!', '…') -> before + piece
                            else -> "$before $piece"
                        }
                    },
                    size = 44.dp,
                    longPauses = true,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp),
                )
            }
            // Paleta de colores del pósit.
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                NoteColors.backgrounds.forEachIndexed { i, bg ->
                    val selected = i == color
                    Box(
                        Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(bg.asColor())
                            .border(if (selected) 3.dp else 1.dp, if (selected) ink else ink.copy(alpha = 0.18f), CircleShape)
                            .clickable { color = i }
                            .semantics { contentDescription = colorName(i) },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selected) Icon(Icons.Rounded.Check, contentDescription = null, tint = ink, modifier = Modifier.size(20.dp))
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BigButton(
                    text = tr("Cancelar", "Cancel", "Annuler", "Abbrechen", "Annulla", "キャンセル"),
                    onClick = onDismiss,
                    style = ButtonStyle.Soft,
                    compact = true,
                    modifier = Modifier.weight(1f),
                )
                BigButton(
                    text = tr("Guardar", "Save", "Enregistrer", "Speichern", "Salva", "保存"),
                    onClick = save,
                    icon = Icons.Rounded.Check,
                    style = ButtonStyle.Orange,
                    compact = true,
                    enabled = text.isNotBlank(),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

private fun colorName(i: Int): String = when (i) {
    0 -> tr("Amarillo", "Yellow", "Jaune", "Gelb", "Giallo", "黄色")
    1 -> tr("Rosa", "Pink", "Rose", "Rosa", "Rosa", "ピンク")
    2 -> tr("Verde", "Green", "Vert", "Grün", "Verde", "緑")
    3 -> tr("Azul", "Blue", "Bleu", "Blau", "Blu", "青")
    4 -> tr("Naranja", "Orange", "Orange", "Orange", "Arancione", "オレンジ")
    else -> tr("Lila", "Lilac", "Lilas", "Flieder", "Lilla", "藤色")
}
