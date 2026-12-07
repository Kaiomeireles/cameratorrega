package br.com.gavision.afericao.app

import android.os.SystemClock
import java.util.concurrent.CopyOnWriteArrayList

/** Registro estruturado em memoria (ring buffer). Nada de imagens; so mensagens tecnicas. */
class ErrorLog(private val capacity: Int = 200) {
    data class Entry(val atMs: Long, val level: String, val message: String)

    private val items = CopyOnWriteArrayList<Entry>()

    fun info(m: String) = add("INFO", m)

    fun warn(m: String) = add("WARN", m)

    fun error(m: String) = add("ERROR", m)

    private fun add(
        level: String,
        m: String,
    ) {
        items.add(Entry(SystemClock.elapsedRealtime(), level, m))
        while (items.size > capacity) items.removeAt(0)
        android.util.Log.println(if (level == "ERROR") android.util.Log.ERROR else android.util.Log.INFO, "DebugVision", m)
    }

    fun entries(): List<Entry> = items.toList()
}
