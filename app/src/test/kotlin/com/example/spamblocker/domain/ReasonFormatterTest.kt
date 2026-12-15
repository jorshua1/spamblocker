package com.example.spamblocker.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class ReasonFormatterTest {

    @Test
    fun formatsBlockReasonsAndModeSuffixesInPlainSpanish() {
        assertEquals("Prefijo 310", ReasonFormatter.format("prefix:310"))
        assertEquals("Serie 310569* · contestar y colgar", ReasonFormatter.format("trunk:310569:ah"))
        assertEquals("Fijo 601 · silenciado", ReasonFormatter.format("landline:601:sil"))
        assertEquals("Número falsificado", ReasonFormatter.format("stir_failed"))
        assertEquals("Internacional", ReasonFormatter.format("anomaly:international"))
        assertEquals("Número anómalo (len_11)", ReasonFormatter.format("anomaly:len_11"))
        assertEquals("Lista negra", ReasonFormatter.format("blacklist"))
        assertEquals("No está en contactos", ReasonFormatter.format("no_contact"))
        assertEquals("Número privado", ReasonFormatter.format("private_number"))
    }

    @Test
    fun formatsAllowReasons() {
        assertEquals("Lista blanca", ReasonFormatter.format("whitelist"))
        assertEquals("Contacto guardado", ReasonFormatter.format("contact"))
        assertEquals("Permitido · pausa activa", ReasonFormatter.format("paused"))
        assertEquals("Permitido · fuera de horario", ReasonFormatter.format("outside_schedule"))
        assertEquals("Permitido · llamada repetida", ReasonFormatter.format("repeat_caller"))
    }
}
