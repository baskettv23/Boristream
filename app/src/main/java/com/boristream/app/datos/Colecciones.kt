package com.boristream.app.datos

import com.boristream.app.datos.Xtream.obj
import com.boristream.app.datos.Xtream.txt
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlin.math.abs

/** Lo justo de una película para agrupar miles sin cargarlas completas. */
data class Peli(val id: Long, val nombre: String, val logo: String, val nota: String)

/** Título de una saga o estudio según TMDB: todas las formas en que puede llamarse y su año (0 si no se sabe). */
data class Parte(val claves: List<String>, val anio: Int)
data class Saga(val nombre: String, val fondo: String, val estudio: Boolean, val partes: List<Parte>)

data class Coleccion(val clave: String, val nombre: String, val grupo: String, val fondo: String, val pelis: List<Peli>, val total: Int)

object Colecciones {
    const val SAGA = "sagas"
    const val ESTUDIO = "estudios"
    const val DECADA = "decadas"

    private class Dato(val p: Peli) {
        private val par: Pair<String, String> = Tmdb.titulo(p.nombre)
        val titulo: String = par.first
        val clave: String = Tmdb.simple(titulo)
        val anio: Int = par.second.toIntOrNull() ?: 0
        /** Con los números rellenos, la 4 va antes que la 10. */
        val natural: String = Regex("""\d+""").replace(titulo.lowercase()) { it.value.padStart(5, '0') }
    }

    private val subtitulo = Regex("""\s*:\s+|\s+[-–]\s+""")
    private val numero = Regex("""(?i)[\s,]+(?:(?:parte|part|vol\.?|volumen|volume|cap[ií]tulo|chapter|episodio|episode)\s*(\d{1,2}|[ivx]+|uno|dos|tres|one|two|three|final)|(\d{1,2})|(II|III|IV|V|VI|VII|VIII|IX))\s*$""")
    private val vacias = setOf("the", "los", "las", "una", "uno", "unos", "del", "por", "para", "con", "sin", "que", "and", "for", "mis", "tus", "sus", "como", "más", "mas", "muy", "esta", "este", "ese", "cuando", "donde", "todo", "todos", "todas", "entre", "from", "with", "your", "this", "that", "how", "what", "desde", "hasta", "sobre", "gran", "nuestro", "nuestra", "her", "his")

    /** "Shrek 2" y "Shrek: Felices para siempre" → "Shrek". Nulo si el título no parece parte de nada. */
    fun raiz(t: String): String? {
        val corte = t.split(subtitulo, 2)
        var base = corte[0].trim(); var cambio = corte.size > 1
        numero.find(base)?.let { n ->
            // "Apolo 13" o "Distrito 9" no son partes; hasta 12 suele ser secuela.
            val suelto = n.groupValues[2].toIntOrNull()
            if (n.range.first > 0 && (suelto == null || suelto in 1..12)) { base = base.substring(0, n.range.first).trim(' ', ',', '-'); cambio = true }
        }
        return base.takeIf { cambio && Tmdb.simple(it).let { s -> s.length >= 3 && s.any { c -> c.isLetter() } && s !in vacias } }
    }

    /** "Harry Potter y…": las dos primeras palabras, si las dos dicen algo. */
    private fun pareja(t: String): String? = t.split(' ').filter { it.isNotEmpty() }.takeIf { it.size >= 3 }?.take(2)
        ?.takeIf { p -> p.all { w -> val s = Tmdb.simple(w); s.length >= 3 && s !in vacias && s.any { it.isLetter() } && !w.endsWith(",") } }?.joinToString(" ")

    fun agrupar(todas: List<Peli>, sagas: List<Saga>): List<Coleccion> {
        val l = todas.map { Dato(it) }.filter { it.clave.isNotEmpty() }
        val porClave = l.groupBy { it.clave }
        fun hacer(clave: String, nombre: String, grupo: String, fondo: String, d: Collection<Dato>, nuevas: Boolean = false, anios: Map<Long, Int> = emptyMap()) = Coleccion(
            clave, nombre, grupo, fondo, d.sortedWith(if (nuevas) compareBy({ -it.anio }, { it.natural }) else compareBy({ (if (it.anio == 0) anios[it.p.id] ?: 0 else it.anio).let { a -> if (a == 0) 9999 else a } }, { it.natural })).map { it.p },
            d.distinctBy { it.clave to it.anio }.size,
        )
        val hechas = ArrayList<Coleccion>(); val usadas = HashSet<Long>(); val nombres = HashSet<String>()
        for (s in sagas) {
            var partes = 0
            val d = LinkedHashMap<Long, Dato>(); val anios = HashMap<Long, Int>()
            for (p in s.partes) {
                val x = p.claves.flatMap { porClave[it].orEmpty() }.filter { q ->
                    // Títulos cortos y comunes ("It", "Up") solo valen si el año coincide.
                    if (q.anio == 0 || p.anio == 0) q.clave.length >= 4 else abs(q.anio - p.anio) <= 1
                }
                if (x.isNotEmpty()) { partes++; x.forEach { d[it.p.id] = it; anios[it.p.id] = p.anio } }
            }
            if (partes < 2 || !nombres.add(s.estudio.toString() + Tmdb.simple(s.nombre))) continue
            hechas += hacer((if (s.estudio) "e:" else "s:") + s.nombre, s.nombre, if (s.estudio) ESTUDIO else SAGA, s.fondo, d.values, anios = anios)
            if (!s.estudio) usadas += d.keys
        }
        // Lo que TMDB no agrupó (o todo, si no hay llave) se junta por el título.
        val libres = l.filter { it.p.id !in usadas }
        val grupos = LinkedHashMap<String, Pair<String, LinkedHashSet<Dato>>>()
        fun meter(nombre: String, d: Dato) { grupos.getOrPut(Tmdb.simple(nombre)) { nombre to LinkedHashSet() }.second += d }
        for (d in libres) raiz(d.titulo)?.let { meter(it, d) }
        for (d in libres) if (d.clave in grupos) grupos.getValue(d.clave).second += d // la primera no lleva número
        grupos.values.removeAll { (_, x) -> x.distinctBy { it.clave }.size < 2 }
        val enGrupo = grupos.values.flatMapTo(HashSet()) { it.second }
        libres.filter { it !in enGrupo || pareja(it.titulo)?.let { p -> Tmdb.simple(p) in grupos } == true }.groupBy { pareja(it.titulo)?.let(Tmdb::simple) }
            .forEach { (k, x) -> if (k != null && (k in grupos || x.distinctBy { it.clave }.size >= 3)) x.forEach { meter(pareja(it.titulo)!!, it) } }
        for ((k, g) in grupos) if ("false$k" !in nombres) hechas += hacer("t:$k", g.first, SAGA, "", g.second)
        for ((dec, x) in l.groupBy { if (it.anio == 0) 0 else it.anio / 10 * 10 })
            hechas += hacer("d:$dec", when { dec == 0 -> "Sin año"; dec < 2000 -> "Años ${dec - 1900}"; else -> "Años $dec" }, DECADA, "", x, true)
        val (dec, otras) = hechas.partition { it.grupo == DECADA }
        // Primero las que tienen imagen, que son las conocidas, y las más completas.
        return otras.sortedWith(compareBy({ it.fondo.isEmpty() }, { -it.total }, { it.nombre })) + dec.sortedByDescending { it.clave.drop(2).toInt() }
    }

    fun guardar(l: List<Saga>): String = JsonArray().apply {
        for (s in l) add(JsonObject().apply {
            addProperty("n", s.nombre); addProperty("f", s.fondo); addProperty("e", s.estudio)
            add("p", JsonArray().apply { for (p in s.partes) add(JsonObject().apply { addProperty("a", p.anio); add("c", JsonArray().apply { p.claves.forEach { add(it) } }) }) })
        })
    }.toString()

    fun leer(t: String): List<Saga> = try {
        JsonParser.parseString(t).asJsonArray.mapNotNull { it.obj() }.map { o ->
            Saga(o.txt("n"), o.txt("f"), o.txt("e") == "true", o.getAsJsonArray("p").mapNotNull { it.obj() }.map { p -> Parte(p.getAsJsonArray("c").map { it.asString }, p.txt("a").toIntOrNull() ?: 0) })
        }
    } catch (e: Exception) { emptyList() }

    /** "Toy Story - Colección" → "Toy Story". */
    fun limpio(n: String) = n.replace(Regex("""(?i)^\s*(?:la\s+)?(?:colecci[oó]n|saga)(?:\s+de)?\s+"""), "").replace(Regex("""(?i)[\s\-–:(\[]*(?:la\s+)?(?:colecci[oó]n|collection|saga)[)\]]?\s*$"""), "").trim()

    /** Se buscan por su nombre en inglés, que es el que TMDB siempre tiene. */
    val conocidas = listOf(
        "The Avengers", "Iron Man", "Captain America", "Thor", "Guardians of the Galaxy", "Ant-Man", "Black Panther", "Doctor Strange", "Spider-Man", "The Amazing Spider-Man", "Spider-Man (Avengers)", "Spider-Man: Spider-Verse",
        "X-Men", "The Wolverine", "Deadpool", "Fantastic Four", "Venom", "Blade", "Hellboy", "The Dark Knight", "Batman", "Superman", "Wonder Woman", "Aquaman", "Shazam!", "Joker",
        "Star Wars", "Star Trek: The Original Series", "Star Trek: The Next Generation", "Star Trek: Alternate Reality", "Harry Potter", "Fantastic Beasts", "The Lord of the Rings", "The Hobbit", "The Chronicles of Narnia", "Pirates of the Caribbean", "Percy Jackson", "Maleficent",
        "The Fast and the Furious", "James Bond", "Mission: Impossible", "John Wick", "The Bourne", "Die Hard", "Lethal Weapon", "Rambo", "Rocky", "Creed", "The Expendables", "Taken", "The Transporter", "The Equalizer", "Jack Reacher", "Kingsman", "xXx", "Bad Boys", "Rush Hour", "Beverly Hills Cop", "Ocean's", "Sherlock Holmes", "Has Fallen", "Extraction", "Knives Out", "Now You See Me", "The Mechanic", "Sicario", "Death Wish", "Dirty Harry", "The Karate Kid", "Ip Man", "Undisputed", "Kickboxer", "Bloodsport",
        "Jurassic Park", "Transformers", "The Terminator", "Alien", "Predator", "AVP", "The Matrix", "Back to the Future", "Indiana Jones", "Planet of the Apes (Reboot)", "Planet of the Apes (Original)", "Avatar", "Dune", "Men in Black", "Mad Max", "RoboCop", "Resident Evil", "Underworld", "Pacific Rim", "Independence Day", "Riddick", "Tron", "Blade Runner", "Godzilla", "Top Gun", "Sonic the Hedgehog", "Mortal Kombat", "Tomb Raider", "The Mummy", "National Treasure", "Night at the Museum", "Jumanji", "Ghostbusters", "Gremlins", "Highlander", "Conan the Barbarian", "300", "Gladiator", "Zorro", "The Meg",
        "The Hunger Games", "Twilight", "Divergent", "The Maze Runner", "Fifty Shades", "After", "To All the Boys", "The Kissing Booth", "High School Musical", "Step Up", "Pitch Perfect", "Magic Mike", "Mamma Mia!", "Bridget Jones", "Sex and the City", "My Big Fat Greek Wedding", "The Princess Diaries", "Legally Blonde", "Descendants",
        "Toy Story", "Cars", "Finding Nemo", "Monsters, Inc.", "The Incredibles", "Inside Out", "Frozen", "The Lion King", "Aladdin", "The Little Mermaid", "Wreck-It Ralph", "Moana", "Zootopia", "Shrek", "Puss in Boots", "Madagascar", "Kung Fu Panda", "How to Train Your Dragon", "Trolls", "The Boss Baby", "The Croods", "Despicable Me", "Minions", "The Secret Life of Pets", "Sing", "Ice Age", "Rio", "Hotel Transylvania", "Cloudy with a Chance of Meatballs", "The Angry Birds", "The Smurfs", "Alvin and the Chipmunks", "Garfield", "Paddington", "SpongeBob", "The Addams Family", "The Lego Movie", "Happy Feet", "Open Season", "Diary of a Wimpy Kid", "Scooby-Doo", "Beethoven", "Home Alone", "The Santa Clause", "Dragon Ball Z", "Pokémon", "Naruto", "One Piece",
        "The Conjuring", "Annabelle", "The Nun", "Insidious", "Saw", "Scream", "Halloween", "Friday the 13th", "A Nightmare on Elm Street", "Child's Play", "The Texas Chainsaw Massacre", "The Exorcist", "The Omen", "Paranormal Activity", "The Purge", "Final Destination", "It", "The Ring", "The Grudge", "Sinister", "Evil Dead", "Hellraiser", "Jaws", "Anaconda", "A Quiet Place", "Don't Breathe", "Terrifier", "Smile", "Five Nights at Freddy's", "The Strangers", "Jeepers Creepers", "Hostel", "Wrong Turn", "[REC]", "Rec", "Psycho", "Hannibal Lecter", "28 Days Later", "Zombieland", "Train to Busan", "Escape Room", "Ouija", "Leprechaun", "Tremors", "Sharknado", "Critters", "Poltergeist",
        "The Godfather", "American Pie", "Scary Movie", "The Hangover", "Austin Powers", "The Naked Gun", "Police Academy", "Hot Shots!", "Dumb and Dumber", "Ace Ventura", "Meet the Parents", "Grown Ups", "Ted", "21 Jump Street", "Horrible Bosses", "Johnny English", "Mr. Bean", "The Pink Panther", "Big Momma's House", "The Nutty Professor", "Doctor Dolittle", "Honey, I Shrunk the Kids", "Look Who's Talking", "Father of the Bride", "Cheaper by the Dozen", "Bill & Ted", "Jackass", "Friday", "Barbershop", "Enola Holmes", "Murder Mystery", "Torrente", "The Man with No Name", "Three Colors", "Before...", "El Mariachi", "Spy Kids", "Machete", "Sin City", "Kill Bill", "Unbreakable", "The Crow", "The NeverEnding Story", "Free Willy", "Air Bud", "Peter Rabbit", "Clash of the Titans", "The Scorpion King", "Starship Troopers", "Universal Soldier", "Death Race", "The Raid", "Ong Bak", "Crank", "Speed", "Shaft", "Basic Instinct", "The Da Vinci Code", "Wrath of the Titans",
    )
    /** Id de TMDB y una palabra que tiene que estar en el nombre que responda, por si el id cambiara. */
    val estudios = listOf(Triple(420, "marvel", "Marvel Studios"), Triple(3, "pixar", "Pixar"), Triple(2, "disney", "Disney"), Triple(6125, "disney", "Disney Animación"), Triple(521, "dreamworks", "DreamWorks Animación"), Triple(6704, "illumination", "Illumination"), Triple(10342, "ghibli", "Studio Ghibli"), Triple(1, "lucasfilm", "Lucasfilm"), Triple(9993, "dc", "DC"), Triple(3172, "blumhouse", "Blumhouse"))
}
