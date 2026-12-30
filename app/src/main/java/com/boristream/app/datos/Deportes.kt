package com.boristream.app.datos

import java.text.Normalizer

/** Reconoce lo deportivo por el nombre del canal y de su categoría. */
object Deportes {
    /** Clave guardada y título que se enseña, en el orden de los filtros. */
    val tipos = linkedMapOf(
        "cadenas" to "Cadenas deportivas", "basket" to "Baloncesto", "beisbol" to "Béisbol", "futbol" to "Fútbol", "nfl" to "NFL",
        "combate" to "Boxeo, UFC y WWE", "hockey" to "Hockey", "motor" to "Motores", "tenis" to "Tenis y golf", "otros" to "Más deportes",
    )

    // El orden importa: "fútbol americano" antes que "fútbol", y las cadenas al final.
    private val reglas = listOf(
        "nfl" to """nfl|super ?bowl|red ?zone|futbol americano|american football|college football|ncaaf""",
        "basket" to """nba|wnba|basket\w*|baloncesto|bsn|euroleague|euroliga|ncaab|ncaa basketball|march madness""",
        "beisbol" to """mlb|beisbol|baseball|lbprc|lidom|serie del caribe""",
        "hockey" to """nhl|hockey""",
        "combate" to """ufc|mma|boxeo|boxing|box azteca|wwe|aew|wrestling|lucha libre|bellator|pfl|kickboxing|fight (?:network|night|pass)|combate|combat sports""",
        "motor" to """f1|formula ?(?:1|one|uno)|moto ?gp|nascar|indycar|motor ?sports?|motorsport ?tv|rally|supercross""",
        "tenis" to """tennis|tenis|atp|wta|golf|pga""",
        "futbol" to """futbol|soccer|futebol|la ?liga|champions league|liga de campeones|europa league|premier league|epl|bundesliga|serie a|ligue 1|liga mx|mls|concacaf|libertadores|sudamericana|copa (?:america|del rey|mundial|oro)|eurocopa|world cup|mundial (?:de|20)\w*|fifa\+?|gol ?tv|efl""",
        "otros" to """cricket|rugby|ciclismo|cycling|olimpi\w+|olympics?|volley ?ball|voleibol|darts|billar|surf(?:ing)?|x games|pickleball|lacrosse|horse racing|hipismo""",
        "cadenas" to """sports?|deportes?|deportiv[oa]s?|esportes?|espn\w*|bein|tudn|d ?sports?|dazn|eurosport\w*|tyc|win sports|fs[12]|sec network|acc network|big ten(?: network)?|tnt sports|sportsnet\w*|tsn\w*|supersport\w*|ppv|telemundo deportes|wapa deportes|bally|yes network|msg|fanduel\w*""",
    ).map { (k, r) -> k to Regex("""(?<![a-z0-9])(?:$r)(?![a-z])""") }

    // Nombres que llevan una palabra deportiva sin serlo.
    private val no = Regex("""(?<![a-z])(?:e-?sports?|esports?|gaming|transport\w*|sport ?auto|combate (?:global )?noticias|serie amor|series?)(?![a-z])(?! a(?![a-z]))""")

    private fun limpio(t: String) = Normalizer.normalize(t, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase().replace('_', ' ')

    fun tipo(nombre: String): String {
        val t = limpio(nombre).replace(no, " ")
        return reglas.firstOrNull { it.second.containsMatchIn(t) }?.first.orEmpty()
    }

    fun categoria(nombre: String) = !Adultos.es(nombre) && tipo(nombre).isNotEmpty()

    /** Lo que se puede forzar desde el panel para una categoría. */
    const val SI = "d"
    const val NO = "n"

    fun categoria(tipo: String, nombre: String, destino: String) = tipo != Tipo.SERIE && (destino == SI || (destino.isEmpty() && categoria(nombre)))

    /** Deporte de un canal o película según su categoría y lo que diga el panel. */
    fun de(tipo: String, nombre: String, categoria: String, destino: String): String = when {
        tipo == Tipo.SERIE || destino == NO -> ""
        tipo == Tipo.VIVO -> canal(nombre, categoria).ifEmpty { if (destino == SI) "cadenas" else "" }
        else -> if (categoria(tipo, categoria, destino)) canal("", categoria).ifEmpty { "otros" } else ""
    }

    /** Deporte de un canal; vacío si no es deportivo. En una categoría deportiva todo cuenta. */
    fun canal(nombre: String, categoria: String): String {
        if (Adultos.es(categoria)) return ""
        val c = tipo(categoria)
        val n = tipo(nombre)
        // Si el canal es genérico ("ESPN") y la categoría precisa ("NBA"), manda la categoría.
        return if (n.isNotEmpty() && n != "cadenas") n else if (c.isNotEmpty() && c != "cadenas") c else n.ifEmpty { if (c.isEmpty()) "" else "cadenas" }
    }
}
