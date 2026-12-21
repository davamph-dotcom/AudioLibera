package com.davide.audiolibera

import kotlinx.coroutines.flow.MutableStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Log tecnico copiabile, come nelle altre app della suite. */
object AppState {
    val log = MutableStateFlow<List<String>>(emptyList())
    private val fmt = SimpleDateFormat("HH:mm:ss", Locale.ITALY)

    fun addLog(msg: String) {
        val line = "${fmt.format(Date())} $msg"
        log.value = (log.value + line).takeLast(400)
    }

    fun clearLog() { log.value = emptyList() }
}
