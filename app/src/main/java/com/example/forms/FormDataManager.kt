package com.example.forms

import com.example.utils.Formatters

enum class AttachmentKind {
    IMAGE,
    PDF,
    DOCUMENT
}

data class FormAttachment(
    val id: String,
    val uriOrPath: String,
    val displayName: String,
    val kind: AttachmentKind = AttachmentKind.IMAGE,
    val sizeBytes: Long = 0L,
    val addedAtMillis: Long = System.currentTimeMillis()
)

data class FormDataSnapshot(
    val values: Map<String, Any?> = emptyMap(),
    val attachments: Map<String, List<FormAttachment>> = emptyMap(),
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    fun raw(key: String): Any? = values[key]

    fun string(key: String, default: String = ""): String = when (val v = values[key]) {
        null -> default
        is String -> v
        is Enum<*> -> v.name
        else -> v.toString()
    }

    fun trimmedString(key: String): String = string(key).trim()

    fun boolean(key: String, default: Boolean = false): Boolean = when (val v = values[key]) {
        null -> default
        is Boolean -> v
        is String -> v.equals("true", ignoreCase = true) || v == "1"
        is Number -> v.toInt() != 0
        else -> default
    }

    fun intOrNull(key: String): Int? = when (val v = values[key]) {
        null -> null
        is Int -> v
        is Number -> v.toInt()
        is String -> Formatters.toLatinDigits(v.trim()).toIntOrNull()
        else -> null
    }

    fun doubleOrNull(key: String): Double? = when (val v = values[key]) {
        null -> null
        is Double -> v.takeIf { it.isFinite() }
        is Number -> v.toDouble().takeIf { it.isFinite() }
        is String -> {
            val normalized = Formatters.toLatinDigits(v.trim())
                .replace('\u066B', '.')
                .replace(',', '.')
            normalized.toDoubleOrNull()?.takeIf { it.isFinite() }
        }
        else -> null
    }

    fun longOrNull(key: String): Long? = when (val v = values[key]) {
        null -> null
        is Long -> v
        is Number -> v.toLong()
        is String -> Formatters.toLatinDigits(v.trim()).toLongOrNull()
        else -> null
    }

    fun stringSet(key: String): Set<String> = when (val v = values[key]) {
        null -> emptySet()
        is Set<*> -> v.mapNotNull { it?.toString() }.toSet()
        is Iterable<*> -> v.mapNotNull { it?.toString() }.toSet()
        is String -> if (v.isBlank()) emptySet() else v.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        else -> emptySet()
    }

    fun attachmentsFor(key: String): List<FormAttachment> = attachments[key].orEmpty()

    fun withValue(key: String, value: Any?): FormDataSnapshot {
        val next = LinkedHashMap(values)
        if (value == null) {
            next.remove(key)
        } else {
            next[key] = value
        }
        return copy(values = next, updatedAtMillis = System.currentTimeMillis())
    }

    fun withValues(updates: Map<String, Any?>): FormDataSnapshot {
        val next = LinkedHashMap(values)
        updates.forEach { (k, v) ->
            if (v == null) next.remove(k) else next[k] = v
        }
        return copy(values = next, updatedAtMillis = System.currentTimeMillis())
    }

    fun withAttachments(key: String, list: List<FormAttachment>): FormDataSnapshot {
        val next = LinkedHashMap(attachments)
        if (list.isEmpty()) {
            next.remove(key)
        } else {
            next[key] = list.toList()
        }
        return copy(attachments = next, updatedAtMillis = System.currentTimeMillis())
    }
}

object FormDataManager {

    fun createInitialSnapshot(vararg pairs: Pair<String, Any?>): FormDataSnapshot {
        val map = LinkedHashMap<String, Any?>()
        pairs.forEach { (k, v) ->
            if (v != null) map[k] = v
        }
        return FormDataSnapshot(values = map)
    }

    fun hasChanges(baseline: FormDataSnapshot, current: FormDataSnapshot): Boolean {
        return baseline.values != current.values || baseline.attachments != current.attachments
    }

    fun diffKeys(baseline: FormDataSnapshot, current: FormDataSnapshot): Set<String> {
        val keys = (baseline.values.keys + current.values.keys +
            baseline.attachments.keys + current.attachments.keys).toMutableSet()
        return keys.filter { k ->
            baseline.values[k] != current.values[k] ||
                baseline.attachments[k].orEmpty() != current.attachments[k].orEmpty()
        }.toSet()
    }
}
