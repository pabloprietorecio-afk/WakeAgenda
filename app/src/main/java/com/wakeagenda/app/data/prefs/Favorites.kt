package com.wakeagenda.app.data.prefs

/** Lógica pura (y comprobable) de las listas de favoritos de canales de TV y emisoras de radio. */
object Favorites {
    /** Añade [name] si no estaba y lo quita si ya estaba. */
    fun toggle(current: Set<String>, name: String): Set<String> =
        if (name in current) current - name else current + name

    /** Los elementos de [all] que son favoritos, en el mismo orden de la lista y sin repetir. */
    fun <T> pick(all: List<T>, favorites: Set<String>, nameOf: (T) -> String): List<T> =
        all.filter { nameOf(it) in favorites }.distinctBy(nameOf)
}
