"""Usa la app como una persona: entra, navega, reproduce, bloquea y comprueba."""
import re, subprocess, sys, time, html
fallos = []; n = 0
def adb(*a, b=False):
    r = subprocess.run(["adb", *a], capture_output=True, timeout=60); return r.stdout if b else r.stdout.decode(errors="replace")
def sh(c): return adb("shell", c)
def foto(t):
    global n; n += 1; open(f"capturas/{n:02d}-{t}.png", "wb").write(adb("exec-out", "screencap", "-p", b=True))
def nodos():
    for _ in range(4):
        x = adb("exec-out", "uiautomator dump /dev/tty")
        if "<node" in x:
            l = []
            for m in re.finditer(r"<node ([^>]*)>", x):
                a = dict(re.findall(r'([\w-]+)="([^"]*)"', m[1])); c = list(map(int, re.findall(r"-?\d+", a["bounds"])))
                l.append((html.unescape(a["text"] or a["content-desc"]), a["class"], ((c[0] + c[2]) // 2, (c[1] + c[3]) // 2), a.get("focused") == "true"))
            return l
        time.sleep(1)
    return []
def buscar(t, exacto=True): return next((x for x in nodos() if (x[0] == t if exacto else t in x[0])), None)
def esperar(t, s=25, exacto=True):
    f = time.time() + s
    while time.time() < f:
        x = buscar(t, exacto)
        if x: return x
        time.sleep(.7)
def ver(t, s=25, exacto=True):
    x = esperar(t, s, exacto); print(("OK   " if x else "FALLA"), "aparece:", t, flush=True)
    if not x: fallos.append(t); fin(len(fallos) > 14); foto("falla"); print([a[0] for a in nodos() if a[0]][:60], flush=True)
    return x
def fin(cortar=True):
    if not cortar: return
    foto("fin"); print([a[0] for a in nodos() if a[0]][:60]); print("RESULTADO:", fallos, flush=True); sys.exit(1)
def nohay(t, exacto=False):
    x = buscar(t, exacto); print(("FALLA" if x else "OK   "), "escondido:", t, flush=True)
    if x: fallos.append("no debía verse: " + t); foto("falla")
def tocar(t, s=25, exacto=True, largo=False, abajo=False):
    x = ver(t, s, exacto)
    if abajo: x = [y for y in nodos() if y[0] == t][-1]  # el del menú, no el filtro
    if x:
        a, b = x[2]; sh(f"input swipe {a} {b} {a} {b} 900" if largo else f"input tap {a} {b}"); time.sleep(1.2)
def tecla(*k):
    for x in k: sh(f"input keyevent {x}"); time.sleep(.35)
def escribir(i, t, clave=False):
    """Toca el campo, borra lo que haya, escribe y comprueba que se vea."""
    for _ in range(4):
        c = [x for x in nodos() if "EditText" in x[1]]
        if len(c) <= i: time.sleep(1); continue
        a, b = c[i][2]; sh(f"input tap {a} {b}"); time.sleep(1.5)
        sh("input keyevent 123 " + " ".join(["67"] * 20 + ["112"] * 20)); sh(f"input text '{t}'"); time.sleep(1)
        c = [x for x in nodos() if "EditText" in x[1]]
        if len(c) > i and (c[i][0] == ("•" * len(t) if clave else t)): return
        print("reintento al escribir en", i, [x[0] for x in c], flush=True)
    fallos.append(f"no se pudo escribir en el campo {i}"); foto("falla")
def pin(p):
    for c in p: tocar(c)
def vivo():
    p = "com.boristream.app" in sh("dumpsys window | grep mCurrentFocus"); print("OK   " if p else "FALLA", "app abierta", flush=True)
    if not p: fallos.append("la app se cerró")
def servido(t):
    x = t in open("capturas/servidor.txt").read(); print("OK   " if x else "FALLA", "el servidor recibió", t, flush=True)
    if not x: fallos.append("sin pedido " + t)
def avanza(motor):
    """Reproduce de verdad: dos fotos separadas deben ser distintas."""
    time.sleep(7); a = adb("exec-out", "screencap", "-p", b=True); time.sleep(2); b = adb("exec-out", "screencap", "-p", b=True)
    print("OK   " if a != b else "FALLA", "video en movimiento:", motor, flush=True)
    if a == b: fallos.append("video quieto: " + motor)

def todas():
    """Películas y series abren en filas; la cuadrícula completa está en la ventana de categorías."""
    tocar("Todas las categorías"); time.sleep(1); tocar("Todas"); time.sleep(1.5)
sh("am start -n com.boristream.app/.MainActivity")
ver("6 servidores", 60, False); ver("España", 30); ver("6 servidores · 5 activos", 40); foto("integrados")
tocar("España"); ver("ES Canal 1", 30); foto("servidor-espana"); tocar("ES Canal 1"); avanza("canal de servidor integrado"); servido("/live/prueba/clave123/1.ts")
for _ in range(3):
    if buscar("Cambiar servidor"): break
    tecla(4); time.sleep(1.5)
tocar("Cambiar servidor"); tocar("Mi código"); escribir(0, "PPPP-9999-QQQQ"); tocar("Cargar servidores"); ver("Ese código es el del panel", 15, False); escribir(0, "ABCD-2345-WXYY"); tocar("Cargar servidores"); ver("Ese código no es correcto."); 
c = [x for x in nodos() if "EditText" in x[1]][0][2]; sh(f"input tap {c[0]} {c[1]}"); time.sleep(1); sh("input keyevent 123 " + " ".join(["67"] * 16 + ["112"] * 16)); time.sleep(1); sh("input text ABCD-2345-WXYZ"); foto("codigo"); tocar("Cargar servidores")
ver("Listo. Ya tienes tus servidores.", 15); ver("Privado"); ver("Aviso de prueba", 5, False); ver("Tu acceso vence en", 5, False); ver("9 servidores", 5, False); time.sleep(4); foto("grupo"); fin(bool(fallos))
nohay("+ Lista"); nohay("Añadir")
tocar("Principal"); ver("2,500 canales", 90, False); nohay("+ Lista"); time.sleep(3); foto("inicio")
sh("input swipe 500 1500 500 700 400"); time.sleep(2); foto("inicio-abajo"); sh("input swipe 500 700 500 1700 300"); time.sleep(1)
tocar("TV"); ver("Canal Prueba 3"); nohay("Canal Prueba 1", True); foto("tv")
tocar("Todas las categorías"); ver("Adultos XXX"); nohay("Deportes", True); foto("categorias"); tocar("Noticias"); ver("Canal Prueba 3")
tocar("Deportes"); ver("Canal Prueba 4"); nohay("Canal Prueba 3", True); foto("deportes"); tocar("Baloncesto", exacto=False); ver("NBA TV"); nohay("Canal Prueba 4", True); tocar("Cadenas deportivas", exacto=False); ver("Canal Prueba 4"); tocar("Todo ", exacto=False)
tocar("Canal Prueba 4", largo=True); ver("Añadido a favoritos.", 4)
tocar("Canal Prueba 4"); avanza("canal con ExoPlayer"); foto("canal"); servido("/live/prueba/clave123/4.ts"); vivo()
tecla(19); time.sleep(5); servido("/live/prueba/clave123/7.ts"); foto("zapping")
for _ in range(3):
    if buscar("Películas"): break
    tecla(4); time.sleep(1.5)
# un canal que solo abre en el otro formato y uno que no abre
tocar("Canal Prueba 10"); time.sleep(9); avanza("canal que solo abre en HLS"); servido("/live/prueba/clave123/10.m3u8"); vivo(); tecla(19)
ver("Esta cuenta permite 1 pantalla a la vez", 90, False); foto("diagnostico")
tecla(166); ver("Probando en Segundo", 60, False); foto("relevo"); avanza("canal que pasó solo a otro servidor")
for _ in range(3):
    if buscar("Películas"): break
    tecla(4); time.sleep(1.5)
tocar("Películas"); ver("De moda esta semana", 25); foto("peliculas"); servido("/tmdb/trending/movie/week"); time.sleep(12); foto("peliculas-trailer"); todas(); tocar("Película 1"); ver("Después de una larga guerra", 15, False) or ver("Una historia inventada para probar la ficha."); foto("ficha"); tocar("Ver tráiler"); ver("Abrir en YouTube", 10); time.sleep(3); foto("ficha-trailer"); avanza("tráiler en grande"); vivo(); tecla(4); time.sleep(1)
tocar("Ver"); avanza("película con ExoPlayer"); time.sleep(9); foto("pelicula"); vivo()
tecla(23); time.sleep(1); tocar("Opciones"); time.sleep(1); tocar("30 minutos"); foto("dormir"); tecla(4); time.sleep(33)
p = "com.boristream.app" not in sh("dumpsys window | grep mCurrentFocus"); print("OK   " if p else "FALLA", "se durmió sola", flush=True)
if not p: fallos.append("no se durmió")
sh("am start -n com.boristream.app/.MainActivity"); time.sleep(3)
for _ in range(3):
    if buscar("Seguir en", False): break
    tecla(4); time.sleep(1.5)
ver("Seguir en", 10, False); tecla(4)
tocar("Buscar"); escribir(0, "119"); tecla(111); tocar("Película 119"); tocar("Ver")
time.sleep(4); avanza("WMV pasa a VLC"); foto("vlc"); vivo()
for _ in range(3):
    if buscar("Favorito"): break
    tecla(4); time.sleep(1.5)
tecla(4)
tocar("Series"); todas(); tocar("Serie 1"); ver("1. Capítulo 1"); foto("serie"); tocar("Temporada 2"); tocar("2. Capítulo 2"); avanza("episodio"); servido("/series/prueba/clave123/202.mp4"); foto("episodio")
time.sleep(6)
for _ in range(3):
    if buscar("Seguir T2 E2"): break
    tecla(4); time.sleep(1.5)
ver("Seguir T2 E2"); tecla(4)
tocar("Inicio"); ver("Seguir viendo"); foto("inicio-lleno")
# control parental
tocar("Ajustes"); ver("Escribir mi código"); nohay("Añadir servidor"); nohay("Pasar mis listas"); foto("ajustes")
for _ in range(3):
    if buscar("Crear PIN"): break
    sh("input swipe 500 1500 500 900 400"); time.sleep(1)
tocar("Crear PIN"); foto("pin"); pin("1357"); pin("1357"); ver("PIN guardado.", 6)
tocar("TV"); todas(); ver("Canal Prueba 3"); nohay("Canal Prueba 2", True); foto("oculto")
tocar("Todas las categorías"); tocar("Adultos XXX"); pin("0000"); ver("PIN incorrecto."); pin("1357"); ver("Canal Prueba 2"); foto("desbloqueado")
# enlace M3U
tocar("Inicio"); tocar("Cambiar servidor"); tocar("Segundo"); ver("41 canales", 40, False); foto("m3u"); tocar("Series"); todas(); tocar("La Casa"); ver("2. La Casa S01E02"); tocar("2. La Casa S01E02"); avanza("episodio M3U"); servido("/series/prueba/clave123/2.mp4"); vivo()
# varios servidores
for _ in range(4):
    if buscar("Inicio"): break
    tecla(4); time.sleep(1.5)
tocar("Inicio"); tocar("Cambiar servidor"); ver("En uso"); ver("9 servidores", 20, False); ver("Activo", 20, False); time.sleep(3); foto("servidores")
tocar("Principal"); ver("2,500 canales", 15, False); tocar("Buscar"); escribir(0, "Prueba 7"); tecla(111); time.sleep(3)
for _ in range(5):
    if buscar("PR: Canal Prueba 7 HD"): break
    sh("input swipe 500 1500 500 800 400"); time.sleep(1)
ver("Canales · Segundo", 10); ver("PR: Canal Prueba 7 HD", 5); foto("buscar-todos")
for _ in range(4): sh("input swipe 500 800 500 1500 300")
time.sleep(1)
tocar("Canal Prueba 7"); time.sleep(8); tecla(23); time.sleep(1); tocar("Opciones"); ver("Este canal en otro servidor"); foto("otro-servidor"); tocar("Segundo"); avanza("mismo canal en el otro servidor"); tecla(23); ver("PR: Canal Prueba 7 HD", 5); vivo()
# quitar un servidor en el panel debe quitarlo al volver a la app, sin cerrarla
import urllib.request; urllib.request.urlopen("http://127.0.0.1:8099/quitar").read()
sh("input keyevent 3"); time.sleep(65); sh("am start -n com.boristream.app/.MainActivity"); time.sleep(3)
for _ in range(4):
    if buscar("Inicio"): break
    tecla(4); time.sleep(1.5)
tocar("Inicio"); tocar("Cambiar servidor"); ver("8 servidores", 20, False); nohay("Privado", True); ver("Segundo"); foto("quitado")
tocar("Segundo", largo=True); ver("Este servidor se quita desde el panel.", 4)
# categorías arregladas en el panel, sin volver a cargar la lista
tocar("Principal"); ver("80 películas", 20, False); tocar("Películas"); time.sleep(2); tocar("Todas las categorías"); ver("Para reír"); nohay("Acción", True); nohay("Comedia", True); foto("categorias-panel"); tocar("Para reír"); ver("Película 1"); nohay("Película 3", True)
# secciones propias y corrección de Deportes, sin volver a cargar la lista
tocar("TV"); ver("Canal Prueba 4"); nohay("Canal Prueba 3", True)
tocar("Deportes", abajo=True); ver("ESPN PR"); nohay("NBA TV", True); nohay("Canal Prueba 4", True)
tocar("Inicio"); ver("Pelea de prueba"); ver("En vivo ahora"); foto("evento"); tocar("Mi mezcla"); ver("Canal Prueba 3"); foto("seccion-propia"); tocar("Series ", exacto=False); ver("La Casa"); tocar("La Casa"); ver("2. La Casa S01E02"); tecla(4); time.sleep(1); ver("La Casa"); tecla(4); ver("Pelea de prueba")
sh("input swipe 500 1500 500 1100 300"); time.sleep(1); tocar("Colecciones"); ver("Por década", 30, False); foto("colecciones"); tocar("Película"); foto("coleccion"); ver("Película 4", 5); vivo(); tecla(4); time.sleep(1); ver("Por década", 5, False); tecla(4); time.sleep(1); sh("input swipe 500 1100 500 1700 300"); time.sleep(1)
tocar("Pelea de prueba"); avanza("canal del evento"); servido("/live/prueba/clave123/2500.")
for _ in range(3):
    if buscar("Pelea de prueba"): break
    tecla(4); time.sleep(1.5)
y = ver("Pelea de prueba")[2][1]; sh(f"input swipe 900 {y} 150 {y} 300"); time.sleep(1.5); ver("Mañana", 5, False) or ver("de ", 3, False); foto("evento-futuro"); tocar("Juego de mañana"); ver("Escoge dónde verlo. Si uno falla, prueba otro."); foto("evento-opciones"); tocar("PR: Canal Prueba 4 HD"); avanza("evento en otro servidor")
for _ in range(3):
    if buscar("Juego de mañana"): break
    tecla(4); time.sleep(1.5)
tocar("Inicio"); tocar("Ajustes"); tocar("Copiar categorías para el panel"); ver("Copiadas. Pégalas en el panel, en Categorías.", 4)
# pantalla de TV con control remoto
sh("am force-stop com.boristream.app"); sh("wm size 1920x1080"); sh("wm density 320"); time.sleep(3)
sh("am start -n com.boristream.app/.MainActivity"); ver("TV en vivo", 40); time.sleep(3); foto("tv-inicio"); tocar("Cambiar servidor"); time.sleep(3); foto("tv-servidores")
# pedir un título que no está
tocar("Inicio"); time.sleep(2); ver("¡Feliz Día de Reyes!", 10); sh("input swipe 900 850 900 450 400"); ver("Recomendadas", 10); time.sleep(2); foto("tv-portada"); tocar("Buscar"); escribir(0, "Zzqq"); tecla(111); tocar("Pedir «Zzqq»"); time.sleep(1); ver("Código QR para WhatsApp", 5); foto("tv-pedir"); tocar("Cerrar"); tocar("Cambiar servidor"); time.sleep(2)
# pósters que se abren con el foco y ponen el tráiler
urllib.request.urlopen("http://127.0.0.1:8099/libre").read(); time.sleep(46); tocar("Principal"); time.sleep(2); tocar("Películas"); time.sleep(3); foto("tv-peliculas"); ver("Mejor valoradas", 5); tecla(20, 20, 20); time.sleep(3); foto("tv-poster"); ver("Película  ·  Historia  ·  2018  ·  1 h 48 min", 8); ver("TMDB 6.9", 3)
ver("Avance en el póster", 25, False); foto("tv-trailer"); avanza("avance en el póster"); vivo()
tecla(22); time.sleep(1); ver("TMDB 6.9", 5); tecla(20); time.sleep(3); foto("tv-numeros"); tecla(22, 22); time.sleep(4); foto("tv-numeros-3"); tecla(20, 20); time.sleep(4); foto("tv-filas"); vivo()
# con los dedos (tableta): el primer toque abre el póster, el segundo la película
tocar("Series"); time.sleep(4); sh("input tap 200 800"); time.sleep(4); foto("tableta-toque"); ver("Avance en el póster", 12, False); time.sleep(6); foto("tableta-6s"); sh("input tap 200 800"); ver("Ver tráiler", 10); foto("tableta-ficha"); tecla(4); time.sleep(1)
tocar("Ajustes"); time.sleep(3); [sh("input swipe 900 850 900 250 400") for _ in range(4)]; ver("TMDB: Conectado", 8, False); foto("tableta-ajustes"); ver("Última vista previa: se ve", 5, False)
# colecciones
tocar("Colecciones"); ver("Los juguetes", 40); ver("Sagas  2", 3, False); foto("tv-colecciones"); tocar("Los juguetes"); ver("2 películas", 5); time.sleep(1); foto("tv-coleccion"); tecla(4); time.sleep(1)
for _ in range(7):  # solo con el control: al entrar, el foco cae en la primera película y al volver, en la colección
    tecla(20); time.sleep(0.5); f = next((x for x in nodos() if x[3]), None)
    if f and f[2][1] > 340: break
tecla(23); ver("Avance en el póster", 25, False); foto("tv-coleccion-avance"); tecla(4); time.sleep(1.5); tecla(23); ver("Avance en el póster", 25, False); vivo()
tecla(4); tocar("Estudios", exacto=False); tocar("Pixar"); ver("3 películas", 5); tecla(4); tocar("Por década", exacto=False); foto("tv-decadas"); tocar("Sin año"); ver("Volver a colecciones", 5); foto("tv-sin-anio"); tecla(4); time.sleep(1); ver("Sin año"); nohay("Adultos", False)
tocar("Ajustes"); time.sleep(3); [sh("input swipe 900 850 900 250 400") for _ in range(3)]
# listas y subtítulos de un addon, y pósters que faltaban
tocar("Películas"); time.sleep(4); servido("/tmdb/img/w342/"); [sh("input swipe 900 350 900 900 200") for _ in range(4)]; time.sleep(1)
for _ in range(9):
    if buscar("Nuevas · Addon de prueba"): break
    tecla(20); time.sleep(0.6)
ver("Nuevas · Addon de prueba", 15); ver("Película 40", 5); nohay("Rota"); foto("tv-addon"); vivo()
x = buscar("Película 40"); [(sh(f"input tap {x[2][0]} {x[2][1]}"), time.sleep(3)) for _ in range(2) if not buscar("Ver")]
tocar("Ver"); time.sleep(6); tecla(23); time.sleep(1); tocar("Opciones"); time.sleep(1); tocar("Buscar subtítulos"); time.sleep(1); foto("tv-subtitulos"); tocar("Español 1 · Addon de prueba"); time.sleep(1); foto("tv-subtitulo-puesto"); ver("Hola desde el subtítulo", 10); servido("/addon/subtitles/movie/tt40.json")
for _ in range(5):
    if buscar("Colecciones"): break
    tecla(4); time.sleep(1.5)
foto("tv-tras-subtitulos"); vivo()
# dónde más está, guía completa, perfiles y capítulos nuevos
tocar("Buscar"); escribir(0, "118"); tecla(111); time.sleep(2); sh("input swipe 900 850 900 450 400"); time.sleep(1); tocar("Película 118"); ver("También está en", 15); ver("Netflix", 3); ver("Tubi TV", 3); nohay("Netflix Standard"); ver("Datos de JustWatch", 3); foto("tv-donde"); tecla(4); time.sleep(1)
tocar("TV en vivo"); time.sleep(2); tocar("Guía"); ver("Programa 2 del canal", 20, False); time.sleep(2); foto("tv-guia"); tecla(20, 20, 20, 20, 22, 22, 22, 22, 22, 22); time.sleep(2); foto("tv-guia-lado"); ver("Programa 6 del canal", 5, False); tecla(23); time.sleep(1); ver("Ver el canal ahora", 5); foto("tv-guia-programa"); tecla(4); vivo(); tecla(4); time.sleep(1); nohay("Programa 2 del canal")
tocar("Cambiar perfil"); ver("¿Quién está viendo?", 5); tocar("Añadir"); escribir(0, "Leo"); foto("tv-perfil-nuevo"); tocar("Perfil de niños"); tocar("Guardar"); ver("Leo", 5); foto("tv-perfiles"); tecla(4); time.sleep(1)
tocar("Ajustes"); time.sleep(2); [sh("input swipe 900 300 900 900 200") for _ in range(5)]; time.sleep(1); tocar("Categorías para niños"); time.sleep(1)
for _ in range(4):
    if buscar("Para reír"): break
    sh("input swipe 900 850 900 350 400"); time.sleep(1)
tocar("Para reír"); foto("tv-ninos-categorias"); tecla(4); time.sleep(1); tocar("Cambiar perfil"); tocar("Leo"); time.sleep(3); nohay("Pelea de prueba"); foto("tv-ninos-inicio")
tocar("Películas"); ver("Para reír", 10); nohay("Adultos"); foto("tv-ninos-pelis"); tocar("TV en vivo"); ver("No hay nada en esta categoría.", 10); tocar("Cambiar perfil"); tocar("Ana"); time.sleep(2)
if buscar("Escribe el PIN", False): foto("tv-ninos-pin"); pin("1357"); time.sleep(2)
[sh("input swipe 900 400 900 900 200") for _ in range(2)]; ver("Pelea de prueba", 10)
urllib.request.urlopen("http://127.0.0.1:8099/capitulo").read(); time.sleep(185); sh("am force-stop com.boristream.app"); sh("am start -n com.boristream.app/.MainActivity"); ver("¿Quién está viendo?", 30); foto("tv-quien"); tocar("Ana"); ver("Pelea de prueba", 20)
for _ in range(14):
    if buscar("Capítulos nuevos"): break
    time.sleep(2); sh("input swipe 900 850 900 600 300")
sh("input swipe 900 850 900 500 400"); time.sleep(1); ver("T2 E5", 3, False); foto("tv-capitulos"); [sh("input swipe 900 400 900 900 200") for _ in range(4)]
tocar("Cambiar perfil"); tocar("Editar perfiles"); tocar("Leo"); tocar("Borrar"); time.sleep(1); x = [y for y in nodos() if y[0] == "Borrar"][-1]; sh(f"input tap {x[2][0]} {x[2][1]}"); time.sleep(2); tocar("Listo"); tecla(4); time.sleep(1); foto("tv-perfil-borrado")
tocar("Ajustes"); time.sleep(3); [sh("input swipe 900 850 900 250 400") for _ in range(3)]
# la otra opción: el tráiler de YouTube dentro del póster
tocar("Tráiler de YouTube"); tocar("Películas"); time.sleep(3); tecla(20, 20, 20); ver("Tráiler en la tarjeta", 25, False); foto("tv-youtube")
tocar("Ajustes"); time.sleep(3); [sh("input swipe 900 850 900 250 400") for _ in range(5)]
for _ in range(8):
    if buscar("La película o serie"): break
    sh("input swipe 900 450 900 650 400"); time.sleep(1)
tocar("La película o serie")
urllib.request.urlopen("http://127.0.0.1:8099/ocupar").read(); time.sleep(46)
tocar("Mi mezcla"); time.sleep(3); foto("tv-propia"); tocar("Deportes"); time.sleep(3); foto("tv-deportes"); ver("Caso cerrado", 8); ver("Después: Las noticias", 3, False)
nohay("Vista previa en vivo")  # la única pantalla de esa cuenta está ocupada
tocar("Cambiar servidor"); time.sleep(2); sh("input swipe 900 800 900 300 400"); tocar("Segundo"); time.sleep(2); tocar("TV en vivo"); time.sleep(2); tecla(20, 20, 20); time.sleep(2); tecla(22, 22); ver("Vista previa en vivo", 15); foto("tv-lista"); avanza("vista previa del canal")
f = next((x for x in nodos() if x[3]), None); print("foco en", f, flush=True)
tecla(23); avanza("canal con control remoto"); tecla(20); time.sleep(6); foto("tv-canal-anterior"); time.sleep(6); tecla(23); time.sleep(1); foto("tv-controles")
ver("Pausa", 5); tecla(22, 22, 22, 23); time.sleep(1); foto("tv-opciones"); ver("Usar VLC", 5); tecla(23); avanza("canal con VLC"); vivo()
for _ in range(4):
    if buscar("TV en vivo"): break
    tecla(4); time.sleep(1.5)
ver("TV en vivo"); foto("tv-regreso"); tecla(4); time.sleep(1); tecla(4); time.sleep(1); ver("¿Salir de Boristream?", 8); foto("tv-salir")
# poner a la persona en pausa le quita todo
urllib.request.urlopen("http://127.0.0.1:8099/quitar").read(); sh("am force-stop com.boristream.app"); sh("am start -n com.boristream.app/.MainActivity"); ver("Tu acceso está en pausa", 30, False); foto("tv-pausa"); vivo()
urllib.request.urlopen("http://127.0.0.1:8099/quitar").read(); sh("am force-stop com.boristream.app"); sh("am start -n com.boristream.app/.MainActivity"); ver("Actualiza Boristream", 45); nohay("TV en vivo", True); foto("tv-obligada"); vivo()
sh("wm size reset"); sh("wm density reset")
f = adb("logcat", "-d", "-b", "crash")
if "com.boristream.app" in f: fallos.append("hubo un cierre inesperado"); print(f[-3000:])
print("\nRESULTADO:", "TODO BIEN" if not fallos else fallos); sys.exit(bool(fallos))
