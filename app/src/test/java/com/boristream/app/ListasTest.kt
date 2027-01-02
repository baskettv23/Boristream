package com.boristream.app

import com.boristream.app.datos.*
import com.boristream.app.sistema.Actualizador
import org.junit.Assert.*
import org.junit.Test

class ListasTest {
    private fun leer(t: String) = ArrayList<Entrada>().also { l -> M3u.leer(t.reader().buffered()) { l += it } }

    @Test fun leeCanalesConComasYComillas() {
        val l = leer("\uFEFF#EXTM3U\n#EXTINF:-1 tvg-id=\"a\" tvg-logo=\"http://x/a.png\" group-title=\"Noticias, PR\",Canal 1, HD\n\nhttp://s/live/u/p/1.ts\n#EXTINF:-1,Dos\n#EXTGRP:Deportes\nhttp://s/2.m3u8\n")
        assertEquals(2, l.size)
        assertEquals(Entrada("Canal 1, HD", "http://x/a.png", "Noticias, PR", "http://s/live/u/p/1.ts"), l[0])
        assertEquals("Deportes", l[1].grupo)
    }

    @Test fun saltaPaginasWeb() {
        val l = leer("#EXTM3U\n#EXTINF:-1,A\nhttps://www.youtube.com/@x/live\n#EXTINF:-1,B\nhttps://cdn.com/youtube.com/b.m3u8\n")
        assertEquals(listOf("B"), l.map { it.nombre })
    }

    @Test fun rechazaHtml() = assertFalse(M3u.leer("<html>no</html>".reader().buffered()) {})

    @Test fun clasifica() {
        fun t(n: String, u: String) = M3u.tipo(Entrada(n, "", "", u))
        assertEquals(Tipo.VIVO, t("ESPN", "http://s/u/p/10"))
        assertEquals(Tipo.VIVO, t("ESPN", "http://s/x.m3u8?token=a.mp4"))
        assertEquals(Tipo.PELI, t("Peli (2024)", "http://s/x.mkv"))
        assertEquals(Tipo.SERIE, t("Algo S01E02", "http://s/x.mp4"))
        assertEquals(Tipo.PELI, t("Peli", "http://s/movie/u/p/3.mp4"))
    }

    @Test fun capitulos() {
        assertEquals(Capitulo("La Casa", 1, 2), M3u.capitulo("La Casa S01 E02"))
        assertEquals(Capitulo("La Casa", 3, 14), M3u.capitulo("La Casa - 3x14 Final"))
        assertNull(M3u.capitulo("Una película 1080p"))
    }

    @Test fun direccionesXtream() {
        val a = Acceso("servidor.com:8080", "u ser", "p/1")
        assertEquals("http://servidor.com:8080/player_api.php?username=u%20ser&password=p%2F1", Xtream.api(a).toString().replace("+", "%20").replace("p/1", "p%2F1"))
        assertEquals("http://servidor.com:8080/live/u%20ser/p%2F1/7.ts", Xtream.video(a, "live", "7", "ts"))
        assertEquals("http://s.com/panel/movie/a/b/1.mkv", Xtream.video(Acceso("http://s.com/panel/", "a", "b"), "movie", "1", "mkv"))
    }

    @Test fun recorreJsonRaro() {
        val l = ArrayList<Map<String, String>>()
        Xtream.recorrer("""[{"stream_id":5,"name":"A","x":null,"y":[1]},3]""".reader()) { l += it }
        Xtream.recorrer("""{"1":{"stream_id":"6"}}""".reader()) { l += it }
        Xtream.recorrer("{}".reader()) { l += it }
        assertEquals(listOf("5", "6"), l.map { it["stream_id"] })
    }

    @Test fun episodiosEnLasDosFormas() {
        val a = Xtream.leer("""{"episodes":{"2":[{"id":"9","episode_num":1,"title":"T"}],"1":[{"id":8,"episode_num":"1"}]}}""".reader())
        assertEquals(listOf("8", "9"), Xtream.episodios(a, 1, "s").map { it.ext })
        val b = Xtream.leer("""{"episodes":[[{"id":"1","season":4,"episode_num":2}]]}""".reader())
        assertEquals(4, Xtream.episodios(b, 1, "s")[0].temporada)
    }

    private fun abrir(t: String, c: String) = (Grupo.leer(t, c) as? Lectura.Bien)?.paquete
    private fun recurso(n: String) = javaClass.getResource("/$n")!!.readText()

    @Test fun grupoCifrado() {
        val c = Grupo.codigo()
        val l = listOf(Privado("Mío ñ", "Puerto Rico", true, Acceso("http://s:80", "u", "p")))
        val t = Grupo.cerrar(l, c)
        assertEquals(l, abrir(t, c.lowercase().replace("-", " "))!!.servidores)
        assertEquals(Lectura.CodigoMalo, Grupo.leer(t, Grupo.codigo())); assertFalse("http" in t)
        for (x in listOf("", "basura", "{", "{\"v\":4}", "{\"v\":3}")) assertEquals(Lectura.Ilegible, Grupo.leer(x, c))
    }

    /** Los archivos los generó el panel web en Chrome: las dos partes deben cifrar igual. */
    @Test fun leeLoQueGuardaElPanel() {
        val viejo = abrir(recurso("panel-viejo.txt"), "ABCD-2345-WXYZ")!!
        assertEquals("Servidor 2 en mantenimiento ñ", viejo.aviso)
        assertEquals(listOf("Privado", "<b>x</b>"), viejo.servidores.map { it.nombre })

        val t = recurso("panel.txt")
        val ana = abrir(t, "AAAA-2222-BBBB")!!
        assertEquals("Ana ñ", ana.nombre); assertEquals("2099-01-31", ana.vence); assertTrue(ana.aviso.endsWith("Aviso"))
        assertEquals(listOf("Privado"), ana.servidores.map { it.nombre }) // solo el suyo
        assertEquals(Acceso("http://10.0.2.2:8099", "prueba", "clave123"), ana.servidores[0].acceso)
        assertEquals(5, ana.tema.size)
        val todos = abrir(t, "ABCD-2345-WXYZ")!!
        assertEquals(listOf("Privado", "Dos"), todos.servidores.map { it.nombre }) // ni el apagado ni el vencido
        val pausa = abrir(t, "CCCC-3333-DDDD")!!
        assertTrue(pausa.pausa && pausa.servidores.isEmpty() && "pausa" in Grupo.mensajes(pausa))
        assertEquals(Lectura.CodigoDelPanel, Grupo.leer(t, "PPPP-9999-QQQQ"))
        assertEquals(Lectura.CodigoMalo, Grupo.leer(t, "EEEE-4444-FFFF"))
    }

    @Test fun categoriasDelPanel() {
        val ana = abrir(recurso("panel.txt"), "AAAA-2222-BBBB")!!
        assertEquals(31, ana.minima)
        val a = Arreglo(ana.servidores[0].cats)
        fun c(id: String, t: String = Tipo.VIVO) = a.aplicar(Categoria(1, t, id, "Original $id", id.toInt(), false))
        assertEquals(listOf(0, 1, 1_000_000), listOf(c("3").lugar, c("1").lugar, c("2").lugar)) // 3 y 1 arriba
        assertTrue(c("2").oculta); assertFalse(c("1").oculta); assertFalse(c("2", Tipo.PELI).oculta)
        assertEquals("Mis noticias ñ", c("1").titulo); assertEquals("Original 3", c("3").titulo)
        assertEquals("", abrir(recurso("panel.txt"), "ABCD-2345-WXYZ")!!.servidores[1].cats)
        assertEquals("Original 9", Arreglo("roto").aplicar(Categoria(1, Tipo.VIVO, "9", "Original 9", 0, false)).titulo)
        val t = Arreglo.exportar(listOf(Cuenta(1, "S", true, "secreto", origen = "grupo:s1") to listOf(Categoria(1, Tipo.VIVO, "2", "B", 1, false, true, "X"), Categoria(1, Tipo.VIVO, "1", "A", 0, false))))
        assertEquals("""{"boristream":"categorias","servidores":[{"id":"s1","nombre":"S","vivo":[["1","A"],["2","B"]]}]}""", t)
    }

    @Test fun eventosYSecciones() {
        val ana = abrir(recurso("panel.txt"), "AAAA-2222-BBBB")!!
        val x = Extras.leer(ana.extras)
        assertEquals(1, x.eventos.size) // el que ya terminó no se manda
        assertEquals("Pelea ñ", x.eventos[0].titulo); assertEquals(4070995200000, x.eventos[0].inicio); assertEquals(listOf("NBA TV", "ESPN PR"), x.eventos[0].canales)
        assertEquals(listOf("Para niños" to "ninos"), x.secciones.map { it.nombre to it.icono })
        val a = Arreglo(ana.servidores[0].cats)
        fun c(id: String, t: String, n: String) = a.aplicar(Categoria(1, t, id, n, 0, false))
        assertEquals(x.secciones[0].id, c("3", Tipo.VIVO, "Kids").seccion); assertEquals(x.secciones[0].id, c("2", Tipo.PELI, "Acción").seccion)
        assertFalse(c("2", Tipo.VIVO, "Sports").deporte); assertEquals("", c("2", Tipo.VIVO, "Sports").seccion); assertTrue(c("50", Tipo.VIVO, "Sports").deporte)
        assertEquals("", abrir(recurso("panel.txt"), "CCCC-3333-DDDD")!!.extras)
        for (r in listOf("", "roto", "[]", "{}", """{"eventos":3,"secciones":[1,{"id":"a"}]}""", """{"eventos":[{"titulo":"x","inicio":5,"fin":2}]}""")) assertEquals(r, Extras(), Extras.leer(r))
    }

    @Test fun addons() {
        val ana = Extras.leer(abrir(recurso("panel.txt"), "AAAA-2222-BBBB")!!.extras); val beto = Extras.leer(abrir(recurso("panel.txt"), "ABCD-2345-WXYZ")!!.extras)
        assertEquals(listOf(Addon(ana.addons[0].id, "Mis listas ñ", "https://ejemplo.com/clave=1", true, listOf(ListaAddon(false, "top", "Popular"), ListaAddon(true, "top", "Popular")))), ana.addons)
        assertTrue(beto.addons.isEmpty()) // solo lo ve Ana
        assertEquals("siempre", ana.poster); assertEquals("https://image.tmdb.org/t/p/w342/b.jpg", ana.arreglo("ES - The Unhealer (2021) HD")); assertNull(ana.arreglo("The Unhealer (1990)"))
        assertEquals("Populares · Mis listas ñ", Addons.titulo(ana.addons[0].listas[0], ana.addons[0]))
        val m = Addons.metas(Xtream.leer("""{"metas":[{"id":"tt1","name":"The Matrix","releaseInfo":"1999","poster":"https://x/1.jpg"},{"id":"tt2","name":"Dark","releaseInfo":"2017-2020"},5,{"id":"tt3"}]}""".reader()))
        assertEquals(listOf(Meta("tt1", "The Matrix", 1999, "https://x/1.jpg"), Meta("tt2", "Dark", 2017, "")), m); assertTrue(Addons.metas(null).isEmpty())
        val i = Addons.Indice(listOf("Matrix (1999) LAT", "It (1990)", "It (2017)", "Up", "Roma").mapIndexed { n, x -> Peli(n + 1L, x, "", "") })
        assertEquals(listOf(1L, 3L, null, null, 5L, null), listOf(Parte(listOf("thematrix", "matrix"), 1999), Parte(listOf("it"), 2017), Parte(listOf("it"), 2005), Parte(listOf("up"), 2009), Parte(listOf("roma"), 2018), Parte(listOf("no"), 0)).map { i.buscar(it) })
    }

    @Test fun portadaFiestasYPedidos() {
        val p = abrir(recurso("panel.txt"), "AAAA-2222-BBBB")!!; val x = Extras.leer(p.extras)
        assertEquals("Te vence el viernes\nAviso", p.aviso); assertEquals("Aviso", abrir(recurso("panel.txt"), "ABCD-2345-WXYZ")!!.aviso)
        assertEquals(listOf(Elegida(false, Parte(listOf("theunhealer"), 2021), "https://image.tmdb.org/t/p/w500/a.jpg"), Elegida(true, Parte(listOf("miserie"), 0), "")), x.portada)
        assertEquals("17875550100", x.pedidos)
        assertEquals(listOf("Año Nuevo", "Año Nuevo", "Reyes Magos", "Reyes Magos", null, "Navidad", null), listOf("12-31", "01-02", "01-03", "01-07", "01-08", "12-24", "10-31").map { x.fiesta(it)?.nombre }) // Halloween está apagado
        assertEquals(5, x.fiestas[0].tema.size); assertTrue(Extras.leer("""{"fiestas":[{"n":"x","d":"01-01","h":"12-31","t":["#fff"]}]}""").fiestas.isEmpty())
    }

    @Test fun perfilesGuiaYNovedades() {
        val l = listOf(Perfil("", "Yo"), Perfil("a", "Leo \"ñ\"", 2, 3, true)); assertEquals(l, Perfiles.leer(Perfiles.guardar(l)))
        assertEquals(listOf(Perfil("", "")), Perfiles.leer("")); assertEquals(listOf("", "b"), Perfiles.leer("""[{"id":"b","nombre":"B"}]""").map { it.id })
        for (x in listOf("Kids", "US | KIDS HD", "Niños", "NIÑOS LATINO", "Infantil", "Películas de Animación", "Disney+", "Nickelodeon", "Dibujos animados", "Cartoon Network")) assertTrue(x, Ninos.es(x))
        for (x in listOf("Acción", "Adultos XXX", "Cartoon XXX", "Kidnap", "Anime", "Terror")) assertFalse(x, Ninos.es(x))
        fun e(t: Int, n: Int) = Episodio(cuenta = 1, serie = "s", ext = "$t$n", temporada = t, numero = n, nombre = "")
        assertEquals("1.2|", Novedades.revisar(null, listOf(e(1, 1), e(1, 2)))); assertEquals("1.2|", Novedades.revisar("1.2|", listOf(e(1, 1), e(1, 2))))
        assertEquals("2.1|T2 E1", Novedades.revisar("1.9|", listOf(e(1, 9), e(2, 1)))); assertEquals("2.1|T2 E1", Novedades.revisar("2.1|T2 E1", listOf(e(2, 1)))) // sigue hasta que se abra
        assertEquals("1.2|", Novedades.revisar("1.2|", emptyList())); assertEquals("T2 E1", Novedades.aviso("2.1|T2 E1")); assertEquals("2.1|", Novedades.visto("2.1|T2 E1")); assertEquals("", Novedades.aviso(null))
        val m = 60_000L; val a = Programa("A", 0, 40 * m); val b2 = Programa("B", 60 * m, 90 * m); val c = Programa("C", 80 * m, 200 * m)
        assertEquals(listOf(a to 10, null to 20, b2 to 30, c to 30), com.boristream.app.ui.trozosGuia(listOf(a, b2, c), 30 * m, 120 * m)) // sin solaparse ni pasarse
        assertEquals(listOf("com.wbd.stream"), com.boristream.app.ui.paquetes("HBO Max")); assertTrue(com.boristream.app.ui.paquetes("Cinemax Algo").isEmpty())
    }

    @Test fun subtitulos() {
        val srt = "\uFEFF1\r\n00:00:01,000 --> 00:00:03,500\r\n<i>¿Qué</i> tal?\r\nBien\r\n\r\n2\r\n00:00:03,000 --> 00:00:05,000\r\n{\\an8}Dos\r\n\r\nbasura\r\n"
        val l = Addons.lineas(srt.toByteArray())
        assertEquals(listOf(Linea(1000, 3500, "¿Qué tal?\nBien"), Linea(3000, 5000, "Dos")), l)
        assertEquals(l, Addons.lineas(srt.removePrefix("\uFEFF").toByteArray(charset("windows-1252")))) // muchos vienen así
        assertEquals(listOf(Linea(61_050, 62_000, "A")), Addons.lineas("WEBVTT\n\n01:01.050 --> 01:02.000 align:start\nA".toByteArray()))
        assertEquals(listOf("", "¿Qué tal?\nBien", "¿Qué tal?\nBien\nDos", "Dos", ""), listOf(0L, 1000, 3200, 4000, 5000).map { Addons.en(l, it) })
        assertTrue(Addons.lineas("<html>no</html>".toByteArray()).isEmpty()); assertEquals("", Addons.en(emptyList(), 5))
        val s = Addons.subtitulos(Xtream.leer("""{"subtitles":[{"lang":"eng","url":"https://a/1"},{"lang":"spa","url":"https://a/2"},{"lang":"fre","url":"https://a/3"},{"lang":"es-MX","url":"ftp://a"}]}""".reader()), "OS")
        assertEquals(listOf(false to Sub("OS", "https://a/1"), true to Sub("OS", "https://a/2")), s)
    }

    @Test fun peliculasYTrailers() {
        assertEquals("ab".repeat(16), abrir(recurso("panel.txt"), "AAAA-2222-BBBB")!!.tmdb); assertEquals("", abrir(recurso("panel.txt"), "CCCC-3333-DDDD")!!.tmdb)
        assertEquals("Mi Peli" to "2018", Tmdb.titulo("ES - Mi Peli (2018) 4K")); assertEquals("Mi Peli" to "2018", Tmdb.titulo("Mi Peli 2018")); assertEquals("1917" to "", Tmdb.titulo("1917"))
        assertEquals("Blade Runner 2049" to "2017", Tmdb.titulo("Blade Runner 2049 (2017) [LATINO]")); assertEquals("Up" to "", Tmdb.titulo("Up"))
        assertEquals("The Unhealer" to "2021", Tmdb.titulo("The Unhealer (2021) LAT")); assertEquals("Roma" to "", Tmdb.titulo("Roma LAT")); assertEquals("Coco" to "2017", Tmdb.titulo("Coco (2017) - CAST HD")); assertEquals("Mi Lat" to "", Tmdb.titulo("Mi Lat"))
        assertEquals("(500) Days of Summer".let { "Days of Summer" } to "2009", Tmdb.titulo("(500) Days of Summer (2009) LAT"))
        for (x in listOf("aqz-KE-bpKQ", "https://www.youtube.com/watch?v=aqz-KE-bpKQ&t=3", "https://youtu.be/aqz-KE-bpKQ")) assertEquals("aqz-KE-bpKQ", Tmdb.video(x))
        for (x in listOf("", "no", "https://vimeo.com/123", "');alert(1)//")) assertEquals("", Tmdb.video(x))
    }

    @Test fun colecciones() {
        assertEquals("Shrek", Colecciones.raiz("Shrek 2")); assertEquals("Shrek", Colecciones.raiz("Shrek: Felices para siempre")); assertEquals("Rocky", Colecciones.raiz("Rocky III")); assertEquals("Kill Bill", Colecciones.raiz("Kill Bill Vol. 2"))
        for (x in listOf("Apolo 13", "Shrek", "Malcolm X", "It", "1917", "El 2")) assertNull(x, Colecciones.raiz(x))
        assertEquals("Toy Story", Colecciones.limpio("Toy Story - Colección")); assertEquals("Harry Potter", Colecciones.limpio("Colección de Harry Potter")); assertEquals("Alien", Colecciones.limpio("Alien Collection")); assertEquals("El Padrino", Colecciones.limpio("El Padrino (Colección)"))
        val nombres = listOf("Shrek (2001) LAT", "Shrek 2 (2004) LAT", "Shrek 2 (2004) SUB", "Dumbo (1941)", "Dumbo (2019)", "Harry Potter y la piedra filosofal (2001)", "Harry Potter y la cámara secreta (2002)", "Harry Potter y el cáliz de fuego (2005)",
            "Rápidos y furiosos (2001)", "A todo gas 2 (2003)", "It (1990)", "It (2017)", "It: Capítulo dos (2019)", "Una vida (2010)", "Una vida normal hoy (2011)", "Sola")
        val pelis = nombres.mapIndexed { n, t -> Peli(n + 1L, t, "", "") }
        val sagas = listOf(Saga("Rápidos y furiosos", "f", false, listOf(Parte(listOf("rapidosyfuriosos", "thefastandthefurious", "atodogas"), 2001), Parte(listOf("masrapidomasfurioso", "atodogas2"), 2003))),
            Saga("It", "f", false, listOf(Parte(listOf("it"), 2017), Parte(listOf("itcapitulodos", "itchaptertwo"), 2019))), Saga("Alien", "f", false, listOf(Parte(listOf("alien"), 1979))))
        assertEquals(sagas, Colecciones.leer(Colecciones.guardar(sagas))); assertTrue(Colecciones.leer("roto").isEmpty())
        val l = Colecciones.agrupar(pelis, sagas)
        fun c(n: String) = l.first { it.nombre == n }.let { x -> x.total to x.pelis.map { it.nombre } }
        assertEquals(listOf("It", "Rápidos y furiosos", "Harry Potter", "Shrek"), l.filter { it.grupo == Colecciones.SAGA }.map { it.nombre })
        assertEquals(2 to listOf("Shrek (2001) LAT", "Shrek 2 (2004) LAT", "Shrek 2 (2004) SUB"), c("Shrek")) // dos copias cuentan una vez, pero salen las dos
        assertEquals(listOf("It (2017)", "It: Capítulo dos (2019)"), c("It").second); assertEquals(3, c("Harry Potter").first)
        assertEquals(listOf("Saw", "Saw 2", "Saw 10"), Colecciones.agrupar(listOf("Saw 10", "Saw", "Saw 2").mapIndexed { n, t -> Peli(n + 1L, t, "", "") }, emptyList())[0].pelis.map { it.nombre })
        // entre las décadas están todas
        assertEquals(pelis.size, l.filter { it.grupo == Colecciones.DECADA }.sumOf { it.pelis.size }); assertEquals(listOf("Años 2010", "Años 2000", "Años 90", "Años 40", "Sin año"), l.filter { it.grupo == Colecciones.DECADA }.map { it.nombre })
        val muchas = (1..40_000).map { Peli(it.toLong(), "Título ${it % 9000} raro (${1950 + it % 75}) LAT", "", "") }
        val t = System.currentTimeMillis(); Colecciones.agrupar(muchas, sagas); assertTrue(System.currentTimeMillis() - t < 8000)
    }

    @Test fun paises() {
        assertEquals("PR", Paises.codigo("PR | Wapa")); assertEquals("PR", Paises.codigo("|PR| WAPA")); assertEquals("US", Paises.codigo("USA: ESPN")); assertEquals("MX", Paises.codigo("mx - Azteca")); assertEquals("DO", Paises.codigo("RD | Color Visión"))
        for (x in listOf("Wapa", "HD | Uno", "Es-Tv", "PRTV", "")) assertEquals(x, "", Paises.codigo(x))
    }

    @Test fun guiaDelCanal() {
        fun b(t: String) = java.util.Base64.getEncoder().encodeToString(t.toByteArray())
        val o = Xtream.leer("""{"epg_listings":[{"title":"${b("Después ñ")}","start_timestamp":"200","stop_timestamp":"300"},{"title":"${b("Caso")}","start_timestamp":"100","stop_timestamp":"200"},{"title":"${b("Viejo")}","start_timestamp":"1","stop_timestamp":"100"},{"title":"x"}]}""".reader())
        assertEquals(listOf(Programa("Caso", 100_000, 200_000), Programa("Después ñ", 200_000, 300_000)), Xtream.guia(o, 150_000))
        assertTrue(Xtream.guia(null, 0).isEmpty()); assertTrue(Xtream.guia(Xtream.leer("""{"epg_listings":{}}""".reader()), 0).isEmpty())
    }

    @Test fun cuentaRegresiva() {
        fun f(s: Long) = Extras.falta(s * 1000).joinToString(" ") { "${it.first} ${it.second}" }
        assertEquals("2 días 3 h", f(2 * 86_400 + 3 * 3600 + 4 * 60 + 9)); assertEquals("1 día 0 h", f(86_400)); assertEquals("23 h 59 min", f(86_399))
        assertEquals("59 min 59 s", f(3599)); assertEquals("0 min 1 s", f(1)); assertEquals(listOf(0L to "min", 1L to "s"), Extras.falta(200))
        val t = java.util.GregorianCalendar(2026, 11, 31, 22, 0).timeInMillis; val h = 3_600_000L
        assertEquals("Hoy", Extras.dia(t, t - 5 * h)); assertEquals("Mañana", Extras.dia(t + 3 * h, t)); assertEquals("Sábado 2 de enero", Extras.dia(t + 26 * h, t))
    }

    @Test fun deportesDelPanel() {
        assertEquals("cadenas", Deportes.de(Tipo.VIVO, "Canal 5", "Locales", "d")); assertEquals("", Deportes.de(Tipo.VIVO, "ESPN", "Sports", "n"))
        assertEquals("otros", Deportes.de(Tipo.PELI, "x", "Eventos", "d")); assertEquals("nfl", Deportes.de(Tipo.PELI, "x", "NFL Replay", "")); assertEquals("", Deportes.de(Tipo.PELI, "x", "NFL Replay", "algo"))
        assertEquals("", Deportes.de(Tipo.SERIE, "x", "Sports", "d")); assertEquals("basket", Deportes.de(Tipo.VIVO, "NBA TV", "PR", "algo"))
    }

    @Test fun vencimientos() {
        fun m(v: String) = Grupo.mensajes(Paquete(emptyList(), "Hola", vence = v), "2026-12-30")
        assertEquals("Hola", m("")); assertEquals("Hola", m("2027-03-01"))
        assertEquals("Tu acceso vence hoy.\nHola", m("2026-12-30")); assertEquals("Tu acceso vence en 3 días.\nHola", m("2027-01-02"))
        assertTrue("venció" in m("2026-12-29"))
        assertFalse(Grupo.vencio("2026-12-30", "2026-12-30")); assertTrue(Grupo.vencio("2026-12-29", "2026-12-30"))
    }

    @Test fun mismoCanal() {
        assertEquals("canaluno", M3u.canal("PR: Canal Uno FHD")); assertEquals("canaluno", M3u.canal("Canal Uno (HD)"))
        assertEquals("telemision", M3u.canal("Telemisión 1080p")); assertNotEquals(M3u.canal("Canal 1"), M3u.canal("Canal 11"))
    }

    @Test fun deportes() {
        fun c(n: String, g: String = "PR | General") = Deportes.canal(n, g)
        assertEquals("cadenas", c("ESPN 2 HD")); assertEquals("basket", c("PR | BSN")); assertEquals("nfl", c("Fútbol Americano")); assertEquals("futbol", c("LaLiga TV"))
        assertEquals("basket", c("ESPN", "NBA TEAMS")); assertEquals("beisbol", c("MLB Network", "SPORTS")); assertEquals("cadenas", c("Canal 5", "Deportes"))
        for (n in listOf("Telemundo San Juan", "WAPA", "TNT", "MSNBC", "24/7 Series", "eSports", "Noticias Mundial")) assertEquals(n, "", c(n))
        assertEquals("", c("ESPN", "XXX Sports")); assertFalse(Deportes.categoria("XXX Sports")); assertTrue(Deportes.categoria("DEPORTES_LATINO")); assertFalse(Deportes.categoria("Noticias"))
    }

    @Test fun adultos() {
        assertTrue(Adultos.es("XXX | VOD")); assertTrue(Adultos.es("Adultos +18")); assertTrue(Adultos.es("18+"))
        assertFalse(Adultos.es("Adulting comedia")); assertFalse(Adultos.es("Canales 180"))
    }

    @Test fun versiones() { assertEquals(12, Actualizador.numero("v1.0.12")); assertEquals(0, Actualizador.numero("beta")) }
}
