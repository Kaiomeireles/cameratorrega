package br.com.gavision.afericao.diagnostics

/** Valor de diagnostico: ou existe de fato, ou e explicitamente indisponivel (nunca inventado). */
sealed interface Availability<out T> {
    data class Available<T>(val value: T) : Availability<T>

    data class Unavailable(val reason: String) : Availability<Nothing>
}

fun <T> Availability<T>.text(format: (T) -> String): String =
    when (this) {
        is Availability.Available -> format(value)
        is Availability.Unavailable -> "indisponivel ($reason)"
    }

/** Confianca de uma linha de diagnostico exibida ao desenvolvedor. */
enum class Validity(
    val label: String,
) {
    VALIDATED("validada"),
    EXPERIMENTAL("experimental"),
    UNAVAILABLE("indisponivel"),
}

data class DiagLine(val label: String, val value: String, val validity: Validity, val note: String = "")
