package com.boristream.app.datos

import java.io.BufferedReader

data class Entrada(val nombre: String, val logo: String, val grupo: String, val url: String)
data class Capitulo(val serie: String, val temporada: Int, val numero: Int)

object M3u {
    private val atributo = Regex("""([A-Za-z0-9_-]+)="([^"]*)"""")
    private val capitulo = Regex("""^(.*?)[\s._\-|:(\[]*(?:[Ss](\d{1,2})[\s._-]*[EeXx](\d{1,4})|\b(\d{1,2})[xX](\d{1,3})\b)""")
    private val video = setOf("mp4", "mkv", "avi", "mov", "m4v", "wmv", "flv", "webm", "mpg", "mpeg")

    /** Lee línea por línea para aguantar listas enormes. Devuelve false si no parece M3U. */
    inline fun leer(r: BufferedReader, alEncontrar: (Entrada) -> Unit): Boolean {
        var info: Entrada? = null
        var grupo = ""
        var valida = false
        while (true) {
            val l = (r.readLine() ?: break).trim().removePrefix("\uFEFF")
            when {
                l.isEmpty() -> {}
                l.startsWith("#EXTM3U", true) -> valida = true
                l.startsWith("#EXTINF", true) -> { valida = true; info = linea(l); grupo = "" }
                l.startsWith("#EXTGRP:", true) -> grupo = l.substring(8).trim()
                l.startsWith("#") -> {}
                else -> {
                    val i = info
                    if (i != null && l.contains("://") && !esPagina(l)) alEncontrar(i.copy(url = l, grupo = i.grupo.ifEmpty { grupo }))
                    info = null
                }
            }
        }
        return valida
    }

    private val pagina = Regex("""^https?://([a-z0-9-]+\.)*(youtube\.com|youtu\.be|twitch\.tv|dailymotion\.com|facebook\.com)/""", RegexOption.IGNORE_CASE)

    /** Páginas web metidas en la lista: no son video y ningún reproductor las abre. */
    fun esPagina(url: String) = pagina.containsMatchIn(url)

    fun linea(l: String): Entrada {
        val a = atributo.findAll(l).associate { it.groupValues[1].lowercase() to it.groupValues[2].trim() }
        val coma = l.indexOf(',', l.lastIndexOf('"').coerceAtLeast(0))
        val nombre = if (coma >= 0) l.substring(coma + 1).trim() else ""
        return Entrada(
            nombre.ifEmpty { a["tvg-name"].orEmpty() }.ifEmpty { "Sin nombre" },
            a["tvg-logo"].orEmpty(), a["group-title"].orEmpty(), "",
        )
    }

    private val calidad = Regex("""(?i)\b(uhd|fhd|hd|sd|4k|8k|hevc|h\.?26[45]|1080[pi]?|720p?|raw|vip|backup|alt)\b|[\[(].*?[\])]""")
    private val prefijo = Regex("""^\s*[\p{L}]{2,4}\s*[:|]\s*""")

    /** "PR: Canal Uno FHD" y "Canal Uno (HD)" son el mismo canal: "canaluno". */
    fun canal(nombre: String): String = java.text.Normalizer.normalize(nombre, java.text.Normalizer.Form.NFD)
        .replace(prefijo, "").replace(calidad, " ").lowercase().filter { it.isLetterOrDigit() || it == '+' }

    fun formato(url: String): String =
        url.substringBefore('?').substringBefore('#').substringAfterLast('/').substringAfterLast('.', "").lowercase()

    fun capitulo(nombre: String): Capitulo? {
        val m = capitulo.find(nombre) ?: return null
        val serie = m.groupValues[1].trim().ifEmpty { return null }
        val g = m.groupValues
        return Capitulo(serie, (g[2] + g[4]).toInt(), (g[3] + g[5]).toInt())
    }

    fun tipo(e: Entrada): String = when {
        "/series/" in e.url -> Tipo.SERIE
        "/movie/" in e.url -> Tipo.PELI
        "/live/" in e.url -> Tipo.VIVO
        formato(e.url) in video -> if (capitulo(e.nombre) != null) Tipo.SERIE else Tipo.PELI
        else -> Tipo.VIVO
    }
}
