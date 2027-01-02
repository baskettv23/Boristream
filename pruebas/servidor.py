"""Servidor Xtream falso con video generado, solo para las pruebas automáticas."""
import json, os, subprocess, sys, time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlparse, parse_qs

D = "/tmp/medios"
def ff(*a): subprocess.run(["ffmpeg", "-y", "-loglevel", "error", *a], check=True)
def preparar():
    os.makedirs(D, exist_ok=True)
    e = ["-f", "lavfi", "-i", "testsrc2=s=640x360:r=25:d=90", "-f", "lavfi", "-i", "sine=440:d=90"]
    h = ["-c:v", "libx264", "-preset", "ultrafast", "-pix_fmt", "yuv420p", "-g", "50", "-c:a", "aac"]
    ff(*e, *h, f"{D}/a.ts"); ff(*e, *h, "-movflags", "+faststart", f"{D}/a.mp4")
    ff("-i", f"{D}/a.ts", "-c", "copy", "-hls_time", "4", "-hls_list_size", "0", "-hls_segment_filename", f"{D}/h%d.ts", f"{D}/h.m3u8")
    ff("-f", "lavfi", "-i", "testsrc2=s=640x360:r=25:d=30", "-c:v", "libvpx", "-b:v", "800k", "-deadline", "realtime", "-cpu-used", "8", f"{D}/v.webm")
    ff(*e, "-c:v", "wmv2", "-c:a", "wmav2", f"{D}/b.wmv")
    for i, c in enumerate(["teal", "coral", "purple", "orange", "green", "navy"]):
        ff("-f", "lavfi", "-i", f"color={c}:s=300x450:d=1", "-frames:v", "1", f"{D}/{i}.png")

H = "http://10.0.2.2:8099"
def cat(*n): return [dict(category_id=str(i + 1), category_name=x, parent_id=0) for i, x in enumerate(n)]
def img(i): return f"{H}/img/{i % 6}.png"
VIVO = [dict(num=i, name=f"Canal Prueba {i}", stream_type="live", stream_id=i, stream_icon=img(i), category_id=str(i % 3 + 1), added="1700000000") for i in range(1, 2501)]
VIVO[2499]["name"] = "NBA TV"; VIVO[2498]["name"] = "ESPN PR"  # uno en Deportes y otro en Noticias
PELI = [dict(name=f"Película {i}", stream_id=i, stream_icon=img(i), rating=7.5, category_id=str(i % 3 + 1), added=str(1700000000 + i), container_extension="wmv" if i == 119 else "mp4") for i in range(1, 121)]
for p in PELI[-1:-7:-1]: p["stream_icon"] = "" if p["stream_id"] % 2 else f"{H}/img/no.png"  # sin póster, o roto
SERIE = [dict(name=f"Serie {i}", series_id=i, cover=img(i), rating="8", category_id="1", last_modified="1700000000") for i in range(1, 21)]
import base64
B64 = lambda t: base64.b64encode(t.encode()).decode()
VIDEO = "aqz-KE-bpKQ"  # Big Buck Bunny, de la Fundación Blender
CAPITULO = []  # salió un episodio nuevo
LIBRE = []  # si sobra una pantalla en la cuenta
def tmdb(ruta, q):
    if q.get("api_key") != ["ab" * 16]: return {}
    if ruta.startswith("find/tt"): n = int(ruta[7:]); return dict(movie_results=[dict(id=n, title=f"Película {n}", original_title=f"Movie {n}")]) if n < 900 else {}
    if ruta.startswith("trending/movie"): return dict(results=[dict(title=f"Película {i}") for i in (9, 6, 3, 12, 15, 18, 21)])
    if ruta == "search/collection": return dict(results=[dict(id=10194, name="Toy Story Collection")] if q["query"][0] == "Toy Story" else [])
    if ruta == "collection/10194": return dict(name="Los juguetes - Colección", parts=[dict(id=n, title=f"Película {n}", original_title="x", release_date="1995-01-01") for n in (13, 16)])
    if ruta == "company/3": return dict(name="Pixar")
    if ruta == "discover/movie": return dict(results=[dict(id=n, title=f"Película {n}", original_title="y") for n in (19, 22, 25)] if q["with_companies"] == ["3"] and q["page"] == ["1"] else [])
    if ruta.startswith("search/"): n = q["query"][0]; return dict(results=[dict(id=int(n.split()[-1]), title=n, name=n, poster_path=f"/{n.split()[-1]}.png")] if n[-1].isdigit() else [])
    if ruta.startswith(("movie/", "tv/")): return dict(overview="Después de una larga guerra, una historia inventada enseña cómo se ve la sinopsis en dos líneas.", genres=[dict(name="Historia")], release_date="2018-05-01", runtime=108, external_ids=dict(imdb_id="tt" + ruta.split("/")[1]), **{"watch/providers": dict(results=dict(US=dict(link="https://www.themoviedb.org/movie/1/watch", flatrate=[dict(provider_name="Netflix", logo_path="/1.png"), dict(provider_name="Netflix Standard with Ads", logo_path="/1.png")], ads=[dict(provider_name="Tubi TV", logo_path="/2.png")])))}, vote_average=6.9,
        videos=dict(results=[dict(site="YouTube", type="Trailer", iso_639_1="en", key=VIDEO)]))
    return {}
def api(q):
    a = q.get("action", [""])[0]
    if q.get("username") != ["prueba"] or q.get("password") != ["clave123"]: return {"user_info": {"auth": 0}}
    return {"": {"user_info": {"auth": 1, "status": "Active", "exp_date": "1893456000", "active_cons": "0" if LIBRE else "1", "max_connections": "1"}, "server_info": {}},
        "get_live_categories": cat("Noticias", "Deportes", "Adultos XXX"), "get_live_streams": VIVO,
        "get_vod_categories": cat("Acción", "Comedia", "Adultos +18"), "get_vod_streams": PELI,
        "get_series_categories": cat("Drama"), "get_series": SERIE,
        "get_short_epg": {"epg_listings": [dict(title=B64("Caso cerrado"), start_timestamp=str(int(time.time()) - 1500), stop_timestamp=str(int(time.time()) + 1800)), dict(title=B64("Las noticias"), start_timestamp=str(int(time.time()) + 1800), stop_timestamp=str(int(time.time()) + 5400))]},
        "get_simple_data_table": {"epg_listings": [dict(title=B64(f"Programa {n + 1} del canal {q.get('stream_id', [''])[0]}"), start_timestamp=str(int(time.time()) - 1500 + n * 2700), stop_timestamp=str(int(time.time()) + 1200 + n * 2700)) for n in range(12)]},
        "get_vod_info": {"info": {"plot": "Una historia inventada para probar la ficha.", "genre": "Acción", "releasedate": "2026-01-02", "rating": "7.5", "cast": "Actriz Uno, Actor Dos", "backdrop_path": [img(5)]}},
        "get_series_info": {"info": {"plot": "Serie inventada para la prueba.", "genre": "Drama"}, "episodes": {str(t): [dict(id=str(t * 100 + n), episode_num=n, title=f"Capítulo {n}", container_extension="mp4") for n in range(1, 6 if CAPITULO and t == 2 else 5)] for t in (1, 2)}},
    }.get(a, [])

def lista(g, n, d=0): return "#EXTM3U\n" + "".join(f'#EXTINF:-1 tvg-logo="{img(i)}" group-title="{g}",{g} Canal {i}\n{H}/live/prueba/clave123/{i + d}.ts\n' for i in range(1, n + 1))
QUITADO = []
def repo(n):
    if n == "servidores.json":
        return json.dumps(dict(servidores=[dict(nombre=f"Servidor {k + 1}", region=r, tipo="m3u", abierto=True, url=f"{H}/{u}") for k, (r, u) in enumerate([("Mundo", "mundo.m3u"), ("España", "es.m3u"), ("México", "mx.m3u"), ("Estados Unidos", "us.m3u"), ("Brasil", "no.m3u"), ("Puerto Rico", "pr.m3u")])]
            ))
    from cryptography.hazmat.primitives.ciphers.aead import AESGCM
    import base64, hashlib
    sal = os.urandom(16); llave = lambda c: hashlib.pbkdf2_hmac("sha1", c.replace("-", "").encode(), sal, 100000, 32)
    h = lambda k: hashlib.sha256(k + b"id").hexdigest()[:16]
    def d(k, x): iv = os.urandom(12); return base64.b64encode(iv + AESGCM(k).encrypt(iv, json.dumps(x).encode(), None)).decode()
    c = dict(region="Películas", xtream=True, url=H, usuario="prueba", clave="clave123")
    vence = time.strftime("%Y-%m-%d", time.localtime(time.time() + 3 * 86400))
    persona = dict(nombre="Ana", pedidos="17875550100", portada=[dict(t="peli", n="Película 40", o="", a="", u=""), dict(t="serie", n="Serie 3", o="", a="", u=""), dict(t="peli", n="No está", o="", a="", u="")] if len(QUITADO) == 1 else [],
        fiestas=[dict(n="Prueba", d="01-01", h="12-31", t=["#160A2B", "#251443", "#3C2468", "#F5C542", "#6FD3FF"], s="¡Feliz Día de Reyes!")] if len(QUITADO) == 1 else [], poster="falta", arreglos=[dict(n="Película 30", u=f"{H}/img/5.png")],
        addons=[dict(id="ad1", nombre="Addon de prueba", url=f"{H}/addon", subs=True, cats=[dict(t="movie", i="top", n="New"), dict(t="series", i="roto", n="Rota")])] if len(QUITADO) == 1 else [], tmdb="ab" * 16, vence=vence, pausa=len(QUITADO) == 2, minima=2 if len(QUITADO) > 2 else 0, aviso="Aviso de prueba", tema=["#0B1026", "#151C3D", "#222B57", "#1FD8C5", "#FF6F61"],
        eventos=[dict(id="e1", titulo="Pelea de prueba", detalle="Desde San Juan", inicio=int(time.time() * 1000) - 600000, fin=int(time.time() * 1000) + 9000000, canal="NBA TV"),
            dict(id="e2", titulo="Juego de mañana", detalle="", inicio=int(time.time() * 1000) + 95400000, fin=int(time.time() * 1000) + 99900000, canal="Canal Prueba 4")] if len(QUITADO) == 1 else [],
        secciones=[dict(id="sec1", nombre="Mi mezcla", icono="novelas")] if len(QUITADO) == 1 else [],
        servidores=[] if len(QUITADO) > 1 else ([] if QUITADO else [dict(c, id="a1", nombre="Privado", vence="")]) + [dict(c, id="b1", nombre="Principal", region="", cats=dict(peli=dict(a=["2"], x=["1"], n={"2": "Para reír"}), vivo=dict(s={"1": "sec1", "2": "n"})) if len(QUITADO) == 1 else {}), dict(id="b2", nombre="Segundo", region="", xtream=False, url=H + "/lista.m3u", cats=dict(serie=dict(s={"Novelas": "sec1"})) if len(QUITADO) == 1 else {}), dict(c, id="a2", nombre="Viejo", vence="2026-01-01")])
    a, k = llave("PPPP-9999-QQQQ"), llave("ABCD-2345-WXYZ")
    return json.dumps(dict(v=3, sal=base64.b64encode(sal).decode(), admin=dict(id=h(a), d=d(a, {})), personas={h(k): d(k, persona)}))

class S(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"
    def log_message(self, f, *a): print(time.strftime("%X"), f % a, flush=True)
    def do_GET(self):
        u = urlparse(self.path)
        if u.path == "/player_api.php": return self.dar(json.dumps(api(parse_qs(u.query))).encode(), "application/json")
        if u.path == "/iframe_api":  # YouTube no contesta a los servidores de GitHub: se simula su reproductor
            # El emulador tampoco decodifica video en páginas web: bastan esquinas de colores y un centro que cambia.
            return self.dar(("""window.YT={Player:function(id,o){var d=document.createElement('div');d.setAttribute('aria-hidden','true');d.style='position:fixed;left:0;top:0;width:100%%;height:100%%;background:#234';
var negro=%d,t0=Date.now();this.getPlayerState=function(){return 1};this.getCurrentTime=function(){return (Date.now()-t0)/1000};this.mute=function(){};
if(negro){d.style.background='#000';document.getElementById(id).replaceWith(d);var z=this;setTimeout(function(){o.events.onReady({target:z})},50);this.playVideo=function(){};return}
d.innerHTML='<video muted autoplay loop playsinline src="/v.webm" style="position:absolute;width:100%%;height:100%%"></video><i style="left:0;top:0;background:red"></i><i style="right:0;top:0;background:lime"></i><i style="left:0;bottom:0;background:blue"></i><i style="right:0;bottom:0;background:yellow"></i><i style="left:40%%;top:35%%"></i>';
d.querySelectorAll('i').forEach(function(x){x.style.position='absolute';x.style.width='20%%';x.style.height='30%%'});document.getElementById(id).replaceWith(d);console.log('TAMANO '+innerWidth+'x'+innerHeight+' '+devicePixelRatio+' '+visualViewport.scale);
if(o.videoId!='%s'){o.events.onError({data:2});return}var k=0;setInterval(function(){d.lastChild.style.background=['white','orange','teal','pink','brown'][k++%%5]},1500);
this.playVideo=function(){o.events.onStateChange({data:1})};var y=this;d.firstChild.src='%s/v.webm';d.firstChild.play();setTimeout(function(){o.events.onReady({target:y})},50)}};onYouTubeIframeAPIReady()""" % (0, VIDEO, H)).encode(), "application/javascript")
        if u.path == "/addon/catalog/movie/top.json": return self.dar(json.dumps(dict(metas=[dict(id=f"tt{n}", name=f"Movie {n}", type="movie", poster=img(n + 2)) for n in (40, 950, 43, 46, 49, 52)])).encode(), "application/json")
        if u.path.startswith("/addon/subtitles/movie/tt"): return self.dar(json.dumps(dict(subtitles=[dict(id="1", lang="eng", url=f"{H}/sub.srt"), dict(id="2", lang="spa", url=f"{H}/sub.srt")])).encode(), "application/json")
        if u.path == "/sub.srt": return self.dar("1\r\n00:00:00,000 --> 00:09:00,000\r\nHola desde el subtítulo\r\n".encode("cp1252"), "text/plain")
        if u.path.startswith("/tmdb/img/"): return self.archivo("4.png", "image/png")
        if u.path.startswith("/tmdb/"): return self.dar(json.dumps(tmdb(u.path[6:], parse_qs(u.query))).encode(), "application/json")
        if u.path == "/v.webm": return self.archivo("v.webm", "video/webm")
        if u.path in ("/libre", "/ocupar"): LIBRE[:] = [1] if u.path == "/libre" else []; return self.dar(b"ok", "text/plain")
        if u.path == "/capitulo": CAPITULO.append(1); return self.dar(b"ok", "text/plain")
        if u.path == "/quitar": QUITADO.append(1); return self.dar(b"ok", "text/plain")
        if u.path.startswith("/repo/"): return self.dar(repo(u.path[6:]).encode(), "text/plain")
        if u.path in ("/mundo.m3u", "/es.m3u", "/mx.m3u", "/us.m3u", "/pr.m3u"): return self.dar(lista(u.path[1:-4].upper(), 1500 if "mundo" in u.path else 25).encode(), "text/plain")
        if u.path == "/lista.m3u":
            t = "#EXTM3U\n" + "".join(f'#EXTINF:-1 tvg-logo="{img(i)}" group-title="Grupo {i%4}",{"PR: Canal Prueba" if i < 11 else "M3U Canal"} {i} HD\n{H}/live/prueba/clave123/{i}.ts\n' for i in range(1, 41))
            t += f"#EXTINF:-1,PR: Canal Prueba 16 HD\n{H}/live/prueba/clave123/4.ts\n"  # el relevo del 16
            t += "".join(f'#EXTINF:-1 tvg-logo="{img(1)}" group-title="Novelas",La Casa S01E0{i}\n{H}/series/prueba/clave123/{i}.mp4\n' for i in range(1, 4))
            return self.dar(t.encode(), "audio/x-mpegurl")
        if u.path.startswith("/img/"): return self.archivo(u.path[5:], "image/png")
        p = u.path.split("/")
        if len(p) == 5 and p[2:4] == ["prueba", "clave123"]:
            ext = p[4].split(".")[-1]
            if p[4].startswith("h"): return self.archivo(p[4], "video/mp2t")
            if p[4] in ("10.ts", "13.ts", "13.m3u8", "16.ts", "16.m3u8"): return self.send_error(403)  # 10 solo abre en HLS; 13 no abre en ninguno; 16 solo en el Segundo
            if ext == "m3u8": return self.archivo("h.m3u8", "application/vnd.apple.mpegurl")
            return self.archivo({"ts": "a.ts", "mp4": "a.mp4", "wmv": "b.wmv"}.get(ext, "no"), "video/mp2t" if ext == "ts" else "video/mp4")
        self.send_error(404)
    def dar(self, b, t):
        self.send_response(200); self.send_header("Content-Type", t); self.send_header("Content-Length", str(len(b))); self.end_headers(); self.wfile.write(b)
    def archivo(self, n, t):
        f = f"{D}/{n}"
        if not os.path.isfile(f): return self.send_error(404)
        z = os.path.getsize(f); a, b = 0, z - 1; r = self.headers.get("Range")
        if r: x, y = r.split("=")[1].split("-"); a = int(x or 0); b = int(y) if y else b
        self.send_response(206 if r else 200); self.send_header("Content-Type", t); self.send_header("Accept-Ranges", "bytes")
        if r: self.send_header("Content-Range", f"bytes {a}-{b}/{z}")
        self.send_header("Content-Length", str(b - a + 1)); self.end_headers()
        with open(f, "rb") as h:
            h.seek(a); q = b - a + 1
            try:
                while q > 0:
                    d = h.read(min(65536, q)); self.wfile.write(d); q -= len(d)
            except OSError: self.close_connection = True

if "--preparar" in sys.argv: preparar()
else: ThreadingHTTPServer(("0.0.0.0", 8099), S).serve_forever()
