package com.example.data.util

import com.example.data.model.ContactItem
import java.text.Normalizer

object T9Matcher {

    fun normalizePhone(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val cleaned = buildString {
            raw.forEachIndexed { idx, c ->
                if (c.isDigit()) append(c)
                else if (c == '+' && idx == 0) append(c)
            }
        }
        return cleaned
    }

    /**
     * Loose suffix match for caller ID and call log correlation across international prefixes (+34, etc.).
     */
    fun phonesMatch(a: String?, b: String?): Boolean {
        val digitsA = a.orEmpty().filter { it.isDigit() }
        val digitsB = b.orEmpty().filter { it.isDigit() }
        if (digitsA.isEmpty() || digitsB.isEmpty()) return false
        if (digitsA == digitsB) return true
        val minLen = minOf(digitsA.length, digitsB.length)
        if (minLen < 7) return false
        val compareLen = minOf(minLen, 9)
        return digitsA.takeLast(compareLen) == digitsB.takeLast(compareLen)
    }

    fun stripAccents(input: String): String {
        val normalized = Normalizer.normalize(input, Normalizer.Form.NFD)
        return normalized.replace("\\p{InCombiningDiacriticalMarks}+".toRegex(), "").lowercase()
    }

    fun textToT9(text: String): String {
        val clean = stripAccents(text)
        return buildString(clean.length) {
            for (ch in clean) {
                val digit = when (ch) {
                    in 'a'..'c' -> '2'
                    in 'd'..'f' -> '3'
                    in 'g'..'i' -> '4'
                    in 'j'..'l' -> '5'
                    in 'm'..'o' -> '6'
                    in 'p'..'s' -> '7'
                    in 't'..'v' -> '8'
                    in 'w'..'z' -> '9'
                    in '0'..'9' -> ch
                    else -> ' '
                }
                if (digit != ' ') append(digit)
            }
        }
    }

    fun matchesDialQuery(contact: ContactItem, rawQuery: String): Boolean {
        val digitsQuery = rawQuery.filter { it.isDigit() }
        if (digitsQuery.isEmpty()) return false

        // 1. Direct phone number match
        if (contact.phones.any { it.number.filter(Char::isDigit).contains(digitsQuery) }) {
            return true
        }

        // 2. Full name T9 match or word-start T9 match
        val nameT9 = textToT9(contact.displayName)
        if (nameT9.contains(digitsQuery)) return true

        val wordT9 = contact.displayName
            .split(" ", "-", ".")
            .filter { it.isNotBlank() }
            .map { textToT9(it) }
        if (wordT9.any { it.startsWith(digitsQuery) }) return true

        // Initials T9 match (e.g. "Juan Perez" -> "57")
        val initialsT9 = wordT9.mapNotNull { it.firstOrNull() }.joinToString("")
        if (initialsT9.startsWith(digitsQuery)) return true

        return false
    }

    fun matchesTextQuery(contact: ContactItem, query: String): Boolean {
        if (query.isBlank()) return true
        val q = stripAccents(query.trim())
        val digitsQ = q.filter { it.isDigit() }

        if (stripAccents(contact.displayName).contains(q)) return true
        if (stripAccents(contact.organization).contains(q)) return true
        if (stripAccents(contact.notes).contains(q)) return true
        if (contact.emails.any { stripAccents(it.address).contains(q) }) return true
        if (contact.categoryNames.any { stripAccents(it).contains(q) }) return true
        if (contact.accounts.any { stripAccents(it.displayAlias).contains(q) || stripAccents(it.rawName).contains(q) }) return true
        if (digitsQ.isNotEmpty() && contact.phones.any { it.number.filter(Char::isDigit).contains(digitsQ) }) return true

        return false
    }
}
