package com.sour.duoremote.protocol.proto

/**
 * Diagnostic helper: returns the top-level `Main` field numbers that can change capture or
 * codec behavior mid-session. Only field numbers are exposed, never payload strings.
 */
object MainFieldProbe {
    private val interesting = setOf(7, 9, 18, 19, 23, 28)

    fun interestingFields(bytes: ByteArray): List<Int> =
        ProtoLite.fields(bytes)
            ?.map { it.number }
            ?.filter { it in interesting }
            ?.distinct()
            .orEmpty()
}
