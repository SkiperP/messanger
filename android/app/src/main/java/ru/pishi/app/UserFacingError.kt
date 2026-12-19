package ru.pishi.app

const val NOT_LISTED_MESSAGE =
    "Этого номера нет в списке. Чтобы попасть в список, напишите владельцу."

const val NETWORK_MESSAGE =
    "Не получилось связаться с сервером. Попробуйте ещё раз."

fun isNotListed(err: Exception): Boolean {
    if (err is ApiException && err.code == "NOT_LISTED") return true
    val text = err.message.orEmpty()
    return text.contains("нет в списке", ignoreCase = true)
}

fun userFacingError(err: Exception): String {
    if (isNotListed(err)) return NOT_LISTED_MESSAGE
    if (err is ApiException) {
        val message = err.message.orEmpty().trim()
        if (message.isNotBlank() && !looksTechnical(message)) return message
    }
    return NETWORK_MESSAGE
}

private fun looksTechnical(message: String): Boolean {
    val lower = message.lowercase()
    return listOf(
        "exception",
        "failed to connect",
        "unable to resolve",
        "timeout",
        "timed out",
        "unexpected end",
        "json",
        "http ",
        "cleartext",
        "ssl",
        "certificate",
        "econn",
        "socket",
        "okhttp",
        "failed to",
    ).any { lower.contains(it) }
}
