package com.example.data.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import androidx.core.content.FileProvider
import com.example.data.model.ContactDraft
import com.example.data.model.ContactItem
import com.example.data.model.EmailEntry
import com.example.data.model.PhoneEntry
import java.io.File

object VCardCodec {

    fun toVCard(contact: ContactItem): String = buildString {
        appendLine("BEGIN:VCARD")
        appendLine("VERSION:3.0")
        appendLine("FN:${escapeVCard(contact.displayName)}")
        appendLine("N:${escapeVCard(contact.displayName)};;;;")
        contact.phones.filter { it.number.isNotBlank() }.forEach { phone ->
            val typeTag = when (phone.type) {
                ContactsContract.CommonDataKinds.Phone.TYPE_WORK -> "WORK"
                ContactsContract.CommonDataKinds.Phone.TYPE_HOME -> "HOME"
                else -> "CELL"
            }
            appendLine("TEL;TYPE=$typeTag:${phone.number.trim()}")
        }
        contact.emails.filter { it.address.isNotBlank() }.forEach { email ->
            val typeTag = when (email.type) {
                ContactsContract.CommonDataKinds.Email.TYPE_WORK -> "WORK"
                else -> "HOME"
            }
            appendLine("EMAIL;TYPE=$typeTag:${email.address.trim()}")
        }
        if (contact.organization.isNotBlank()) {
            appendLine("ORG:${escapeVCard(contact.organization)}")
        }
        if (contact.jobTitle.isNotBlank()) {
            appendLine("TITLE:${escapeVCard(contact.jobTitle)}")
        }
        if (contact.address.isNotBlank()) {
            appendLine("ADR;TYPE=HOME:;;${escapeVCard(contact.address)};;;;")
        }
        if (contact.website.isNotBlank()) {
            appendLine("URL:${contact.website.trim()}")
        }
        if (contact.birthday.isNotBlank()) {
            appendLine("BDAY:${contact.birthday.trim()}")
        }
        if (contact.notes.isNotBlank()) {
            appendLine("NOTE:${escapeVCard(contact.notes)}")
        }
        if (contact.categoryNames.isNotEmpty()) {
            appendLine("CATEGORIES:${contact.categoryNames.joinToString(",") { escapeVCard(it) }}")
        }
        appendLine("END:VCARD")
    }

    fun toVCardBundle(contacts: List<ContactItem>): String =
        contacts.joinToString("\n") { toVCard(it).trimEnd() } + "\n"

    fun parseVCardBundle(content: String, targetAccountKey: String): List<ContactDraft> {
        val drafts = mutableListOf<ContactDraft>()
        val rawCards = content.split("END:VCARD", ignoreCase = true)

        for (raw in rawCards) {
            if (!raw.contains("BEGIN:VCARD", ignoreCase = true)) continue
            val lines = unfoldVCardLines(raw)
            var displayName = ""
            val phones = mutableListOf<PhoneEntry>()
            val emails = mutableListOf<EmailEntry>()
            var address = ""
            var org = ""
            var title = ""
            var website = ""
            var birthday = ""
            var notes = ""

            for (line in lines) {
                val colonIdx = line.indexOf(':')
                if (colonIdx <= 0) continue
                val keyPart = line.substring(0, colonIdx).uppercase()
                val valuePart = unescapeVCard(line.substring(colonIdx + 1).trim())

                when {
                    keyPart.startsWith("FN") && valuePart.isNotBlank() -> displayName = valuePart
                    keyPart.startsWith("N") && displayName.isBlank() && valuePart.isNotBlank() -> {
                        displayName = valuePart.split(";").filter { it.isNotBlank() }.reversed().joinToString(" ")
                    }
                    keyPart.startsWith("TEL") && valuePart.isNotBlank() -> {
                        val (type, label) = when {
                            keyPart.contains("WORK") -> ContactsContract.CommonDataKinds.Phone.TYPE_WORK to "Trabajo"
                            keyPart.contains("HOME") -> ContactsContract.CommonDataKinds.Phone.TYPE_HOME to "Casa"
                            else -> ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE to "Móvil"
                        }
                        phones.add(PhoneEntry(valuePart, label, type))
                    }
                    keyPart.startsWith("EMAIL") && valuePart.isNotBlank() -> {
                        val (type, label) = when {
                            keyPart.contains("WORK") -> ContactsContract.CommonDataKinds.Email.TYPE_WORK to "Trabajo"
                            else -> ContactsContract.CommonDataKinds.Email.TYPE_HOME to "Personal"
                        }
                        emails.add(EmailEntry(valuePart, label, type))
                    }
                    keyPart.startsWith("ORG") && valuePart.isNotBlank() -> org = valuePart.replace(";", " ").trim()
                    keyPart.startsWith("TITLE") && valuePart.isNotBlank() -> title = valuePart
                    keyPart.startsWith("ADR") && valuePart.isNotBlank() -> {
                        address = valuePart.split(";").filter { it.isNotBlank() }.joinToString(", ")
                    }
                    keyPart.startsWith("URL") && valuePart.isNotBlank() -> website = valuePart
                    keyPart.startsWith("BDAY") && valuePart.isNotBlank() -> birthday = valuePart
                    keyPart.startsWith("NOTE") && valuePart.isNotBlank() -> notes = valuePart
                }
            }

            if (displayName.isNotBlank() || phones.isNotEmpty()) {
                drafts.add(
                    ContactDraft(
                        displayName = displayName.ifBlank { phones.firstOrNull()?.number ?: "Sin nombre" },
                        phones = phones.ifEmpty { listOf(PhoneEntry("")) },
                        emails = emails.ifEmpty { listOf(EmailEntry("")) },
                        address = address,
                        organization = org,
                        jobTitle = title,
                        website = website,
                        birthday = birthday,
                        notes = notes,
                        selectedAccountKey = targetAccountKey
                    )
                )
            }
        }
        return drafts
    }

    fun toFullText(contact: ContactItem): String = buildString {
        appendLine(contact.displayName)
        contact.phones.forEach { appendLine("${it.label}: ${it.number}") }
        contact.emails.forEach { appendLine("Correo (${it.label}): ${it.address}") }
        if (contact.organization.isNotBlank()) {
            val orgLine = listOf(contact.organization, contact.jobTitle).filter { it.isNotBlank() }.joinToString(" · ")
            appendLine("Empresa: $orgLine")
        }
        if (contact.address.isNotBlank()) appendLine("Dirección: ${contact.address}")
        if (contact.website.isNotBlank()) appendLine("Web: ${contact.website}")
        if (contact.birthday.isNotBlank()) appendLine("Cumpleaños: ${contact.birthday}")
        if (contact.notes.isNotBlank()) appendLine("Notas: ${contact.notes}")
        if (contact.accounts.isNotEmpty()) {
            appendLine("Cuentas: ${contact.accounts.joinToString(", ") { it.displayAlias }}")
        }
    }.trim()

    fun toCompactText(contact: ContactItem): String {
        val phone = contact.primaryPhone.orEmpty()
        return if (phone.isNotBlank()) "${contact.displayName} — $phone" else contact.displayName
    }

    fun createShareVCardIntent(context: Context, contacts: List<ContactItem>, fileName: String): Intent? {
        return runCatching {
            val dir = File(context.cacheDir, "vcards").apply { mkdirs() }
            val safeName = fileName.replace("[^a-zA-Z0-9._-]".toRegex(), "_").ifBlank { "contacto" }
            val file = File(dir, "$safeName.vcf")
            file.writeText(toVCardBundle(contacts), Charsets.UTF_8)
            val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            Intent(Intent.ACTION_SEND).apply {
                type = "text/x-vcard"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }.getOrNull()
    }

    private fun unfoldVCardLines(raw: String): List<String> {
        val result = mutableListOf<String>()
        raw.lines().forEach { line ->
            val trimmedEnd = line.trimEnd('\r')
            if ((trimmedEnd.startsWith(" ") || trimmedEnd.startsWith("\t")) && result.isNotEmpty()) {
                result[result.lastIndex] = result.last() + trimmedEnd.drop(1)
            } else if (trimmedEnd.isNotBlank()) {
                result.add(trimmedEnd)
            }
        }
        return result
    }

    private fun escapeVCard(text: String): String =
        text.replace("\\", "\\\\")
            .replace("\n", "\\n")
            .replace(",", "\\,")
            .replace(";", "\\;")

    private fun unescapeVCard(text: String): String =
        text.replace("\\n", "\n")
            .replace("\\,", ",")
            .replace("\\;", ";")
            .replace("\\\\", "\\")
}
