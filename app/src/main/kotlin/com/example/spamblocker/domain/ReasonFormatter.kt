package com.example.spamblocker.domain

/**
 * Pure presentation formatter that translates internal screening reason codes
 * into clear, jargon-free Spanish labels for both UI chips and notifications.
 */
object ReasonFormatter {

    fun format(reason: String?): String {
        if (reason.isNullOrEmpty()) return ""

        val (base, suffix) = when {
            reason.endsWith(":ah") -> reason.dropLast(3) to " · contestar y colgar"
            reason.endsWith(":sil") -> reason.dropLast(4) to " · silenciado"
            else -> reason to ""
        }

        return when {
            base.startsWith("trunk:") -> "Serie ${base.substring(6)}*$suffix"
            base.startsWith("prefix:") -> "Prefijo ${base.substring(7)}$suffix"
            base.startsWith("landline:") -> "Fijo ${base.substring(9)}$suffix"
            base.startsWith("anomaly:") -> {
                val kind = base.substring(8)
                if (kind == "international") {
                    "Internacional$suffix"
                } else {
                    "Número anómalo ($kind)$suffix"
                }
            }
            base == "stir_failed" -> "Número falsificado$suffix"
            base == "blacklist" -> "Lista negra$suffix"
            base == "no_contact" -> "No está en contactos$suffix"
            base == "private_number" -> "Número privado$suffix"
            base == "contacts_perm_missing" -> "Permitido · falta permiso de Contactos"
            base == "paused" -> "Permitido · pausa activa"
            base == "outside_schedule" -> "Permitido · fuera de horario"
            base == "repeat_caller" -> "Permitido · llamada repetida"
            base == "whitelist" -> "Lista blanca"
            base == "contact" -> "Contacto guardado"
            base == "private_allowed" -> "Número privado permitido"
            base == "no_match" -> "Permitido"
            else -> reason
        }
    }
}
