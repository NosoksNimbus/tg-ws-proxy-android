package org.flowseal.tgwsproxy

// Pure helpers for WireGuard / AmneziaWG config text and parser errors, used by [WarpManager].

internal fun endpointOf(text: String): String? =
    Regex("(?im)^\\s*Endpoint\\s*=\\s*(\\S+)").find(text)?.groupValues?.get(1)

internal fun normalize(raw: String): String =
    raw.removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n').replace('\t', ' ').trim()

/** Calls a no-arg getter by name, so this code does not depend on the library's exact API. */
private fun getter(e: Exception, name: String): Any? = try {
    e.javaClass.getMethod(name).invoke(e)
} catch (_: Exception) {
    null
}

/** The option name the parser did not recognise, or null for any other kind of error. */
internal fun unknownKey(e: Exception): String? {
    val reason = getter(e, "getReason")?.toString() ?: return null
    if (!reason.contains("UNKNOWN", ignoreCase = true)) return null
    val txt = getter(e, "getText")?.toString() ?: return null
    return txt.substringBefore('=').trim().ifEmpty { null }
}

/** Human-readable parser error (BadConfigException has no message of its own). */
internal fun describe(e: Exception): String = buildString {
    append(e.javaClass.simpleName)
    for (n in listOf("getSection", "getLocation", "getReason")) {
        getter(e, n)?.let { append(' ').append(n.removePrefix("get").lowercase()).append('=').append(it) }
    }
    // The offending text can contain secrets (keys), so only show its option name.
    getter(e, "getText")?.toString()?.substringBefore('=')?.trim()?.takeIf { it.isNotEmpty() && it.length < 40 }
        ?.let { append(" key=").append(it) }
    e.cause?.let { append(" cause=").append(it.javaClass.simpleName) }
}

/** Adds "IncludedApplications": only the given packages use the tunnel. */
internal fun withApps(raw: String, pkgs: List<String>): String {
    if (Regex("(?im)^\\s*(Included|Excluded)Applications\\s*=").containsMatchIn(raw)) return raw
    val header = Regex("(?im)^\\s*\\[Interface\\][^\\n]*$")
    // Fail closed: without the section header (or without apps) we must not tunnel every app.
    if (!header.containsMatchIn(raw)) throw IllegalStateException("no [Interface] section")
    if (pkgs.isEmpty()) throw IllegalStateException("no apps selected")
    return header.replaceFirst(raw, Regex.escapeReplacement(
        "[Interface]\nIncludedApplications = " + pkgs.joinToString(", ")))
}

internal fun keyOf(configId: String?, pkgs: List<String>): String = (configId ?: "") + "|" + pkgs.joinToString(",")
