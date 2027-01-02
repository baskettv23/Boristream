"use strict";
const REPO = "https://api.github.com/repos/baskettv23/Boristream/contents/grupo.txt";
const GUARDADA = "boristream.panel.llave";

const TIPOS = ["vivo", "peli", "serie"];

// ---- cifrado: tiene que coincidir con datos/Grupo.kt de la app ----
const LETRAS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
const limpio = c => [...c.toUpperCase()].filter(x => LETRAS.includes(x)).join("");
const bonito = c => limpio(c).replace(/(.{4})(?=.)/g, "$1-");
const nuevoCodigo = () => bonito([...crypto.getRandomValues(new Uint8Array(12))].map(b => LETRAS[b & 31]).join(""));
const aB64 = b => { let s = ""; for (const x of b) s += String.fromCharCode(x); return btoa(s); };
const deB64 = t => Uint8Array.from(atob(t.replace(/\s/g, "")), c => c.charCodeAt(0));

async function llaveDe(codigo, sal) {
  const k = await crypto.subtle.importKey("raw", new TextEncoder().encode(limpio(codigo)), "PBKDF2", false, ["deriveBits"]);
  return new Uint8Array(await crypto.subtle.deriveBits({ name: "PBKDF2", hash: "SHA-1", salt: sal, iterations: 100000 }, k, 256));
}
const aes = k => crypto.subtle.importKey("raw", k, "AES-GCM", false, ["encrypt", "decrypt"]);
const junta = (...l) => { const b = new Uint8Array(l.reduce((n, x) => n + x.length, 0)); let i = 0; for (const x of l) { b.set(x, i); i += x.length; } return b; };
async function sellar(dato, k) { // iv + datos
  const iv = crypto.getRandomValues(new Uint8Array(12));
  return junta(iv, new Uint8Array(await crypto.subtle.encrypt({ name: "AES-GCM", iv }, await aes(k), new TextEncoder().encode(JSON.stringify(dato)))));
}
async function destapar(b, k) { return JSON.parse(new TextDecoder().decode(await crypto.subtle.decrypt({ name: "AES-GCM", iv: b.slice(0, 12) }, await aes(k), b.slice(12)))); }
const huella = async k => [...new Uint8Array(await crypto.subtle.digest("SHA-256", junta(k, new TextEncoder().encode("id"))))].slice(0, 8).map(x => x.toString(16).padStart(2, "0")).join("");

// Bloque suelto (sal + iv + datos): la llave guardada, el texto de la app y el formato anterior de grupo.txt.
async function cerrar(dato, codigo) { const sal = crypto.getRandomValues(new Uint8Array(16)); return aB64(junta(sal, await sellar(dato, await llaveDe(codigo, sal)))); }
async function abrir(texto, codigo) { const b = deB64(texto); return destapar(b.slice(16), await llaveDe(codigo, b.slice(0, 16))); }

// ---- fechas: "2027-01-31", y ese día todavía cuenta ----
const iso = d => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`;
const hoy = () => iso(new Date());
const fecha = v => /^\d{4}-\d\d-\d\d$/.test(v) ? v : "";
const vencio = v => !!v && v < hoy();
const faltan = v => Math.round((Date.parse(v) - Date.parse(hoy())) / 864e5);
const larga = v => new Intl.DateTimeFormat("es", { dateStyle: "long", timeZone: "UTC" }).format(Date.parse(v));
function cuando(v) { const d = faltan(v); return d < 0 ? "Venció el " + larga(v) : d === 0 ? "Vence hoy" : d === 1 ? "Vence mañana" : d <= 7 ? `Vence en ${d} días` : "Vence el " + larga(v); }

/** Solo lo que se cambió; sin cambios no se manda nada. */
function compacto(cats) {
  const o = {};
  for (const t of TIPOS) { const c = cats[t]; if (c.a.length || c.x.length || Object.keys(c.n).length || Object.keys(c.s).length) o[t] = c; }
  return Object.keys(o).length ? { cats: o } : {};
}

const usaSeccion = (s, x) => TIPOS.some(t => Object.entries(s.cats[t].s).some(([k, v]) => v === x && !s.cats[t].x.includes(k)));

/** Archivo completo: el estado del panel para el administrador y, aparte, lo que le toca a cada persona. */
async function empaquetar(d, codigo) {
  const sal = crypto.getRandomValues(new Uint8Array(16)), ka = await llaveDe(codigo, sal);
  const o = { v: 3, sal: aB64(sal), admin: { id: await huella(ka), d: aB64(await sellar(d, ka)) }, personas: {} };
  const eventos = d.eventos.filter(e => e.fin > Date.now()).sort((a, b) => a.inicio - b.inicio);
  for (const p of d.personas) {
    const k = await llaveDe(p.codigo, sal), cerrado = !p.activo || vencio(p.vence);
    // Lo vencido, apagado o no asignado no se manda: ni con el código se puede sacar.
    const l = cerrado ? [] : d.servidores.filter(s => s.activo && !vencio(s.vence) && (!p.servidores || p.servidores.includes(s.id)));
    o.personas[await huella(k)] = aB64(await sellar({ nombre: p.nombre, vence: p.vence, pausa: !p.activo, aviso: [p.mensaje, d.aviso].filter(Boolean).join("\n"), tema: d.tema, minima: d.minima, tmdb: cerrado ? "" : d.tmdb, eventos: cerrado ? [] : eventos,
      addons: cerrado ? [] : d.addons.filter(a => a.activo && (!a.personas || a.personas.includes(p.id))).map(a => ({ id: a.id, nombre: a.nombre, url: a.url, subs: a.subs, cats: a.cats.filter(c => c.si).map(({ t, i, n }) => ({ t, i, n })) })),
      portada: cerrado ? [] : d.portada, pedidos: cerrado ? "" : d.pedidos, fiestas: d.fiestas.map(k => { const [n, de, a, t, s] = FIESTAS[k]; return { n, d: de, h: a, t, s }; }),
      poster: d.poster, arreglos: cerrado ? [] : d.arreglos.map(({ n, u }) => ({ n, u })),
      secciones: d.secciones.filter(x => l.some(s => usaSeccion(s, x.id))),
      servidores: l.map(({ id, nombre, region, xtream, url, usuario, clave, vence, cats }) => ({ id, nombre, region, xtream, url, usuario, clave, vence, ...compacto(cats) })) }, k));
  }
  return JSON.stringify(o);
}
/** Devuelve { datos, viejo } o lanza un error que se le puede enseñar a la persona. */
async function desempaquetar(t, codigo) {
  if (!t.startsWith("{")) { try { return { datos: await abrir(t, codigo), viejo: true }; } catch { throw Error("Ese código no abre las listas publicadas."); } }
  let o; try { o = JSON.parse(t); } catch { throw Error("El archivo grupo.txt está dañado."); }
  if (o.v !== 3) throw Error("Recarga la página: hay una versión más nueva del panel.");
  const k = await llaveDe(codigo, deB64(o.sal)), h = await huella(k);
  if (o.admin.id === h) return { datos: await destapar(deB64(o.admin.d), k), viejo: false };
  throw Error(h in o.personas ? "Ese es el código de una persona. Aquí va el de administrador." : "Ese código no abre las listas publicadas.");
}

// ---- datos ----
const R = "#D0233B", B = "#EDEFF7", A = "#1D3F9B", V = "#118A4E", Y = "#F6BE2B", N = "#23263A";
const REGIONES = {
  "Mundo": [1, "#38B6FF", "#2F8FD8", "#143E86", "#0B1A4A"], "Puerto Rico": [0, R, B, R, B, R], "España": [0, R, Y, Y, R], "Estados Unidos": [0, R, B, R, B, R, B, R],
  "México": [1, V, B, R], "Rep. Dominicana": [0, A, B, R], "Colombia": [0, Y, Y, A, R], "Argentina": [0, "#6DB4E8", B, "#6DB4E8"], "Chile": [0, B, R],
  "Venezuela": [0, Y, A, R], "Perú": [1, R, B, R], "Costa Rica": [0, A, B, R, R, B, A], "Italia": [1, V, B, R], "Francia": [1, A, B, R], "Alemania": [0, N, R, Y],
  "Reino Unido": [0, A, B, R, B, A], "Portugal": [1, V, R, R], "Brasil": [0, V, Y, A, Y, V], "Canadá": [1, R, B, R],
  "Noticias": [1, "#FF6F61", "#8E2F58", "#2B2F78"], "Deportes": [1, "#1FA35B", "#17824A", "#1FA35B", "#17824A"],
  "Películas": [0, "#3B1E6B", "#6A2C91", "#B03A8E", "#FF6F61"], "Infantil": [0, "#FF6F61", Y, "#1FD8C5", "#5B7CFF"], "": [0, "#2E6BE6", "#1746B0", "#0E2F7A", "#D81E34"],
};
// fondo, superficie, superficie alta, principal, acento
const TEMAS = {
  "Puerto Rico": ["#050B1E", "#0E1A3F", "#1D3479", "#FFFFFF", "#FF4D5E"], "Turquesa": ["#0B1027", "#151C3D", "#222B57", "#1FD8C5", "#FF6F61"], "Negro y dorado": ["#0C0B09", "#1B1914", "#2E2A20", "#E8B93C", "#F2EBDD"],
  "Selva": ["#07170F", "#10271B", "#1C3E2C", "#4ADE80", "#FACC15"],
  "Uva": ["#140B24", "#22143B", "#37225C", "#C084FC", "#F9A8D4"], "Atardecer": ["#1E0D14", "#331722", "#4F2535", "#FF9147", "#FFD166"],
  "Cielo": ["#081521", "#102638", "#1B3C56", "#5CC8FF", "#FFB454"], "Negro puro": ["#000000", "#141414", "#2A2A2A", "#FFFFFF", "#FF4D4D"],
};
// nombre, desde, hasta (incluidos), colores y saludo
const FIESTAS = {
  anio: ["Año Nuevo", "12-29", "01-02", ["#0A0C1A", "#161A30", "#272D4D", "#F3D27A", "#7CC7FF"], "¡Feliz Año Nuevo!"],
  reyes: ["Reyes Magos", "01-03", "01-07", ["#160A2B", "#251443", "#3C2468", "#F5C542", "#6FD3FF"], "¡Feliz Día de Reyes!"],
  amor: ["San Valentín", "02-10", "02-15", ["#220A14", "#371322", "#561F36", "#FFB3C7", "#FF7A93"], "¡Feliz San Valentín!"],
  halloween: ["Halloween", "10-20", "11-01", ["#0F0A14", "#1D1426", "#33213F", "#FF8A1F", "#B98AFF"], "¡Feliz Halloween!"],
  navidad: ["Navidad", "12-01", "12-28", ["#06190F", "#0D2A1A", "#17432A", "#F4D58D", "#FF7070"], "¡Feliz Navidad!"],
};
/** Solo números y con el código del país; con 10 números se entiende Puerto Rico o Estados Unidos. */
const telefono = t => { let d = t.replace(/\D/g, ""); if (d.length === 10) d = "1" + d; return d.length >= 11 && d.length <= 15 ? d : ""; };
const numeroBonito = d => /^1\d{10}$/.test(d) ? d.replace(/^1(\d{3})(\d{3})(\d{4})$/, "$1 $2 $3") : d && "+" + d;
// mismas claves que iconoPropio en la app
const ICONOS = { estrella: "Estrella", bandera: "Bandera", noticias: "Noticias", novelas: "Teatro y novelas", ninos: "Niños", musica: "Música", cine: "Cine", mundo: "Mundo", fe: "Iglesia", hogar: "Cocina", naturaleza: "Animales", radio: "Radio" };
const claridad = h => { const c = [1, 3, 5].map(i => parseInt(h.slice(i, i + 2), 16) / 255).map(v => v <= .04045 ? v / 12.92 : ((v + .055) / 1.055) ** 2.4); return .2126 * c[0] + .7152 * c[1] + .0722 * c[2]; };
const contraste = (a, b) => { const [x, y] = [claridad(a), claridad(b)].sort((m, n) => n - m); return (x + .05) / (y + .05); };
const id = () => aB64(crypto.getRandomValues(new Uint8Array(9))).replace(/[+/]/g, "x");
const texto = v => typeof v === "string" ? v : "";
const palabras = l => Array.isArray(l) ? l.filter(x => typeof x === "string") : [];
const listaCats = d => Object.fromEntries(TIPOS.map(t => [t, (Array.isArray(d && d[t]) ? d[t] : []).filter(c => Array.isArray(c) && typeof c[0] === "string").map(c => [c[0], texto(c[1]) || c[0]])]));
// a = arriba, x = escondidas, n = nombres, s = a dónde van: "d" a Deportes, "n" nunca a Deportes, o el id de una sección
const arreglo = (d, ids = []) => Object.fromEntries(TIPOS.map(t => { const c = d && d[t] || {}; return [t, { a: palabras(c.a), x: palabras(c.x), n: Object.fromEntries(Object.entries(c.n || {}).filter(e => texto(e[1]))), s: Object.fromEntries(Object.entries(c.s || {}).filter(e => ["d", "n", ...ids].includes(e[1]))) }]; }));
const llaveTmdb = t => /^([0-9a-f]{32}|eyJ[\w.-]{60,})$/i.test(t.trim()) ? t.trim() : "";
function normal(d) { // acepta la lista simple que exporta la app y el formato del panel
  const l = Array.isArray(d) ? d : Array.isArray(d && d.servidores) ? d.servidores : [];
  const secciones = (Array.isArray(d && d.secciones) ? d.secciones : []).filter(x => x && texto(x.id) && texto(x.nombre)).map(x => ({ id: x.id, nombre: x.nombre, icono: x.icono in ICONOS ? x.icono : "estrella" }));
  // Lo que terminó hace más de un día ya no se enseña ni aquí.
  const eventos = (Array.isArray(d && d.eventos) ? d.eventos : []).filter(e => e && texto(e.titulo) && e.inicio > 0 && e.fin > Date.now() - 864e5).map(e => ({ id: texto(e.id) || id(), titulo: e.titulo, detalle: texto(e.detalle), inicio: e.inicio, fin: e.fin, canal: texto(e.canal) }));
  const servidores = l.filter(s => s && texto(s.url)).map(s => ({
    id: texto(s.id) || id(), nombre: texto(s.nombre) || "Servidor", region: s.region in REGIONES ? s.region : "", xtream: s.xtream === true || s.xtream === "true",
    url: s.url, usuario: texto(s.usuario), clave: texto(s.clave), activo: s.activo !== false, vence: fecha(texto(s.vence)), lista: listaCats(s.lista), cats: arreglo(s.cats, secciones.map(x => x.id)) }));
  const personas = (Array.isArray(d && d.personas) ? d.personas : []).filter(p => p && limpio(texto(p.codigo)).length === 12).map(p => ({
    id: texto(p.id) || id(), nombre: texto(p.nombre) || "Persona", codigo: bonito(p.codigo), vence: fecha(texto(p.vence)), activo: p.activo !== false, servidores: Array.isArray(p.servidores) ? p.servidores : null, tel: telefono(texto(p.tel)), mensaje: texto(p.mensaje) }));
  const addons = (Array.isArray(d && d.addons) ? d.addons : []).filter(a => a && texto(a.nombre) && /^https?:\/\//.test(texto(a.url))).map(a => ({ id: texto(a.id) || id(), nombre: a.nombre, url: a.url, activo: a.activo !== false, subs: a.subs === true, tieneSubs: a.tieneSubs === true,
    cats: (Array.isArray(a.cats) ? a.cats : []).filter(c => c && texto(c.i) && ["movie", "series"].includes(c.t)).map(c => ({ t: c.t, i: c.i, n: texto(c.n) || c.i, si: c.si === true })), personas: Array.isArray(a.personas) ? a.personas : null }));
  const arreglos = (Array.isArray(d && d.arreglos) ? d.arreglos : []).filter(a => a && texto(a.n) && /^https:\/\//.test(texto(a.u))).map(a => ({ n: a.n, u: a.u }));
  const portada = (Array.isArray(d && d.portada) ? d.portada : []).filter(x => x && texto(x.n) && ["peli", "serie"].includes(x.t)).map(x => ({ t: x.t, n: x.n, o: texto(x.o), a: texto(x.a), u: /^https:\/\//.test(texto(x.u)) ? x.u : "" }));
  const fiestas = Array.isArray(d && d.fiestas) ? Object.keys(FIESTAS).filter(k => d.fiestas.includes(k)) : Object.keys(FIESTAS);
  // Los colores de fábrica de antes pasan a los nuevos, igual que hace la app.
  const viejo = Array.isArray(d && d.tema) && d.tema.join().toUpperCase() === "#0B1026,#151C3D,#222B57,#1FD8C5,#FF6F61";
  const tema = !viejo && Array.isArray(d && d.tema) && d.tema.length === 5 && d.tema.every(c => /^#[0-9a-f]{6}$/i.test(c)) ? d.tema.map(c => c.toUpperCase()) : TEMAS["Puerto Rico"];
  return { version: 3, minima: Number.isInteger(d && d.minima) && d.minima > 0 ? d.minima : 0, aviso: texto(d && d.aviso), tema: [...tema], servidores, personas, eventos, secciones, addons, portada, fiestas, pedidos: telefono(texto(d && d.pedidos)), poster: ["siempre", "nunca"].includes(d && d.poster) ? d.poster : "falta", arreglos, tmdb: llaveTmdb(texto(d && d.tmdb)) };
}
function desdeM3u(t) {
  try {
    const u = new URL(t.trim());
    const usuario = u.searchParams.get("username"), clave = u.searchParams.get("password");
    if (!/\/get\.php$/i.test(u.pathname) || !usuario || !clave) return null;
    return { url: u.origin + u.pathname.replace(/\/get\.php$/i, ""), usuario, clave };
  } catch { return null; }
}
function direccion(t, xtream) {
  t = t.trim(); if (!t) return null;
  if (!/^[a-z]+:\/\//i.test(t)) t = "http://" + t;
  try { const u = new URL(t); return /^https?:$/.test(u.protocol) && u.hostname ? (xtream ? u.origin + u.pathname.replace(/\/([a-z_]+\.php)?$/i, "") : u.href) : null; } catch { return null; }
}
const mismo = (a, b) => a.xtream === b.xtream && a.url.replace(/\/$/, "") === b.url.replace(/\/$/, "") && a.usuario === b.usuario;

// ---- GitHub ----
async function github(llave, cuerpo, url) {
  let r;
  try {
    r = await fetch(url || REPO + (cuerpo ? "" : "?ref=main"), { method: cuerpo ? "PUT" : "GET", cache: "no-store",
      headers: { Accept: "application/vnd.github+json", Authorization: "Bearer " + llave }, body: cuerpo && JSON.stringify(cuerpo) });
  } catch { throw Error("No se pudo conectar con GitHub. Revisa tu internet."); }
  if (r.ok) return r.json();
  if (r.status === 401) throw Error("GitHub no aceptó la llave. Puede estar mal copiada o vencida.");
  if (r.status === 409 || r.status === 422) throw Error("El archivo cambió desde otro sitio. Sal, vuelve a entrar y repite el cambio.");
  if (r.status === 403 || r.status === 404) throw Error("La llave no tiene permiso para el repo Boristream. Revisa que Contents diga Read and write.");
  throw Error("GitHub respondió con el error " + r.status + ". Prueba en un rato.");
}

// ---- pantalla ----
const $ = i => document.getElementById(i);
let llave = "", codigo = "", sha = "", datos = null, guardado = "", editando = null, ocupado = false, codigoCambio = false;
const cambios = () => datos && (codigoCambio || JSON.stringify(datos) !== guardado);
const crear = (t, c, x) => { const e = document.createElement(t); if (c) e.className = c; if (x != null) e.textContent = x; return e; };
const boton = (x, c, f, nombre) => { const b = crear("button", c, x); b.type = "button"; if (nombre) b.setAttribute("aria-label", nombre); b.onclick = f; return b; };

function pintar() {
  const l = datos.servidores, ul = $("lista"); ul.textContent = "";
  l.forEach((s, i) => {
    const li = crear("li", s.activo ? "" : "apagado"), cara = crear("div", "cara"), m = crear("div", "mandos");
    const [vertical, ...col] = REGIONES[s.region];
    cara.style.setProperty("--dir", vertical ? "90deg" : "180deg");
    cara.style.setProperty("--franjas", col.map((c, k) => `${c} ${k * 100 / col.length}% ${(k + 1) * 100 / col.length}%`).join(","));
    let host = s.url; try { host = new URL(s.url).host; } catch {}
    cara.append(crear("small", "", s.region ? s.nombre : s.xtream ? "Xtream" : "M3U"), crear("strong", "", s.region || s.nombre), crear("p", "", (s.xtream ? "Xtream · " : "M3U · ") + host));
    if (s.vence) cara.append(crear("p", "", cuando(s.vence)));
    const sw = boton("", "suave interruptor", () => { s.activo = !s.activo; pintar(); foco(i, ".interruptor"); });
    sw.setAttribute("role", "switch"); sw.setAttribute("aria-checked", s.activo); sw.setAttribute("aria-label", s.nombre + " encendido"); sw.append(crear("i"), s.activo ? "Encendido" : "Apagado");
    const mover = (d, x, n) => { const b = boton(x, "suave mover", () => { l.splice(i + d, 0, l.splice(i, 1)[0]); pintar(); foco(i + d, ".mandos button:nth-child(" + (d < 0 ? 2 : 3) + ")"); }, n + " " + s.nombre); b.disabled = !l[i + d]; return b; };
    m.append(sw, mover(-1, "↑", "Subir"), mover(1, "↓", "Bajar"), boton("Categorías", "suave", () => categorias(s), "Categorías de " + s.nombre), boton("Editar", "suave", () => editar(s), "Editar " + s.nombre));
    li.append(cara, m); ul.append(li);
  });
  const n = l.filter(s => s.activo).length;
  $("resumen").textContent = l.length === 1 ? `1 servidor, ${n ? "encendido" : "apagado"}` : `${l.length} servidores, ${n} encendidos`;
  $("vacio").hidden = l.length > 0; $("resumen").hidden = !l.length;
  pintarPersonas(); pintarEventos(); pintarSecciones(); pintarAddons(); pintarArreglos(); pintarPortada(); pintarPronto(); pintarTema(); pintarVersion(); barra();
}
const invitacion = p => `Boristream para ${p.nombre}\n1. Baja la app: https://github.com/baskettv23/Boristream/releases/latest/download/Boristream.apk\n2. Abre el archivo y permite instalarla\n3. Abre Boristream y toca Mi código\n4. Escribe: ${p.codigo}`;
// Sin número, WhatsApp deja escoger a quién se le manda.
const whatsapp = (tel, t) => window.open(`https://wa.me/${tel}?text=${encodeURIComponent(t)}`, "_blank", "noopener");
function pintarPersonas() {
  const ul = $("personas"); ul.textContent = ""; $("sin-personas").hidden = datos.personas.length > 0;
  for (const p of datos.personas) {
    const li = crear("li", p.activo ? "" : "apagado"), q = crear("div", "quien"), m = crear("div", "mandos");
    const n = p.servidores ? datos.servidores.filter(s => p.servidores.includes(s.id)).length : 0;
    q.append(crear("strong", "", p.nombre), crear("p", "", !p.servidores ? "Ve todos los servidores" : n === 1 ? "Ve 1 servidor" : `Ve ${n} servidores`));
    if (p.vence) q.append(crear("p", faltan(p.vence) <= 5 ? "mal" : "", cuando(p.vence)));
    const c = crear("p", "codigo", "••••-••••-••••"); q.append(c);
    const sw = boton("", "suave interruptor", () => { p.activo = !p.activo; pintar(); $("personas").children[datos.personas.indexOf(p)].querySelector(".interruptor").focus(); });
    sw.setAttribute("role", "switch"); sw.setAttribute("aria-checked", p.activo); sw.setAttribute("aria-label", "Acceso de " + p.nombre); sw.append(crear("i"), p.activo ? "Con acceso" : "En pausa");
    const ver = boton("Ver código", "suave", () => { const v = c.textContent !== p.codigo; c.textContent = v ? p.codigo : "••••-••••-••••"; ver.textContent = v ? "Ocultar" : "Ver código"; });
    const inv = boton("Copiar", "suave", () => copiarEn(inv, invitacion(p), () => { c.textContent = p.codigo; }), "Copiar la invitación de " + p.nombre);
    if (p.mensaje) q.insertBefore(crear("p", "", "Mensaje: " + p.mensaje), c);
    const wa = boton("WhatsApp", "suave", () => whatsapp(p.tel, invitacion(p)), "Enviar su código a " + p.nombre + " por WhatsApp");
    m.append(sw, ver, inv, wa);
    if (p.vence && faltan(p.vence) <= 7) m.append(boton("Avisar que vence", "suave", () => whatsapp(p.tel, `Hola ${p.nombre}. Tu acceso a Boristream ${cuando(p.vence).replace(/^V/, "v")}.`), "Avisar a " + p.nombre + " que vence"));
    m.append(boton("Editar", "suave", () => editarPersona(p), "Editar " + p.nombre)); li.append(q, m); ul.append(li);
  }
}
function pintarPronto() {
  const l = [...datos.servidores, ...datos.personas].filter(x => x.vence && faltan(x.vence) <= 7).sort((a, b) => a.vence < b.vence ? -1 : 1);
  $("pronto").hidden = !l.length; $("pronto").querySelector("ul").replaceChildren(...l.map(x => crear("li", "", x.nombre + ": " + cuando(x.vence).toLowerCase())));
}
const pintaCon = (e, t) => ["--f", "--s", "--h", "--p", "--a"].forEach((v, i) => e.style.setProperty(v, t[i]));
function pintarTema() {
  const igual = t => t.join() === datos.tema.join();
  $("temas").replaceChildren(...Object.entries(TEMAS).map(([n, t]) => { const b = boton("", "", () => { datos.tema = [...t]; $("error-color").textContent = ""; pintarTema(); barra(); [...$("temas").children].find(x => x.textContent === n).focus(); }), i = crear("i"); pintaCon(i, t); b.append(i, n); b.setAttribute("role", "radio"); b.setAttribute("aria-checked", igual(t)); return b; }));
  const dia = x => new Intl.DateTimeFormat("es", { day: "numeric", month: "long", timeZone: "UTC" }).format(Date.parse("2028-" + x));
  $("fiestas").replaceChildren(...Object.entries(FIESTAS).map(([k, [n, de, a, t]]) => { const l = crear("label", "fila"), i = crear("input"), p = crear("i"), x = crear("span", "", n); pintaCon(p, t); i.type = "checkbox"; i.checked = datos.fiestas.includes(k); i.onchange = () => { datos.fiestas = Object.keys(FIESTAS).filter(z => z === k ? i.checked : datos.fiestas.includes(z)); barra(); }; x.append(crear("small", "", `Del ${dia(de)} al ${dia(a)}`)); l.append(i, p, x); return l; }));
  $("c-principal").value = datos.tema[3].toLowerCase(); $("c-acento").value = datos.tema[4].toLowerCase(); pintaCon($("muestra"), datos.tema);
}
for (const [e, i] of [["c-principal", 3], ["c-acento", 4]]) $(e).onchange = () => {
  const c = $(e).value.toUpperCase(), mal = contraste(c, datos.tema[1]) < 4.5;
  $("error-color").textContent = mal ? "Ese color no se leería bien sobre este fondo. Prueba uno más claro." : "";
  if (!mal) datos.tema[i] = c; pintarTema(); barra();
};
async function copiarEn(b, t, siFalla) { const x = b.textContent; try { await navigator.clipboard.writeText(t); b.textContent = "Copiado"; setTimeout(() => b.textContent = x, 2000); } catch { siFalla(); } }
const foco = (i, q) => { const e = $("lista").children[i].querySelector(q); (e.disabled ? $("lista").children[i].querySelector(".interruptor") : e).focus(); };
function barra(t, mal) {
  $("guardar").disabled = ocupado || !cambios(); $("estado").className = mal ? "mal" : "";
  $("estado").textContent = t || (cambios() ? "Tienes cambios sin guardar" : "Todo guardado");
}
function preguntar(t, x, si, f) { $("q-titulo").textContent = t; $("q-texto").textContent = x; $("q-si").textContent = si; $("q-si").onclick = () => { $("d-pregunta").close(); f(); }; $("d-pregunta").showModal(); }
$("q-no").onclick = () => $("d-pregunta").close();
document.querySelectorAll("[data-cerrar]").forEach(b => b.onclick = () => b.closest("dialog").close());

// entrar
const leerGuardada = () => { try { return localStorage.getItem(GUARDADA); } catch { return null; } };
const escribirGuardada = t => { try { t ? localStorage.setItem(GUARDADA, t) : localStorage.removeItem(GUARDADA); } catch {} };
function pedirLlave(si) { $("zona-llave").hidden = !si; $("llave-guardada").hidden = si; }
$("otra-llave").onclick = () => { pedirLlave(true); $("llave").focus(); };
$("crear-codigo").onclick = () => { $("codigo").value = nuevoCodigo(); $("codigo-nuevo").hidden = false; };
$("f-entrar").onsubmit = async e => {
  e.preventDefault();
  const err = t => $("error-entrar").textContent = t, c = bonito($("codigo").value);
  err(""); if (limpio(c).length !== 12) return err("El código tiene 12 letras y números.");
  $("entrar").disabled = true; $("entrar").textContent = "Entrando…";
  try {
    let k = $("llave").value.trim();
    if ($("zona-llave").hidden) { try { k = await abrir(leerGuardada(), c); } catch { throw Error("Ese código no abre la llave guardada en este equipo."); } }
    if (!k) throw Error("Pega tu llave de GitHub.");
    const f = await github(k), t = f.content ? atob(f.content.replace(/\s/g, "")).trim() : "";
    const a = t ? await desempaquetar(t, c) : { datos: null, viejo: false };
    llave = k; codigo = c; sha = f.sha; datos = normal(a.datos); guardado = JSON.stringify(datos); codigoCambio = !t;
    if (!$("zona-llave").hidden) escribirGuardada($("recordar").checked ? await cerrar(k, c) : null);
    $("llave").value = ""; $("codigo").value = ""; $("aviso").value = datos.aviso; $("tmdb").value = datos.tmdb; $("poster").value = datos.poster; $("pedidos").value = numeroBonito(datos.pedidos); $("ver-codigo").textContent = "••••-••••-••••"; $("mostrar").textContent = "Mostrar";
    if (a.viejo) { // el código que ya tiene la gente sigue sirviendo, pero deja de abrir el panel
      if (!datos.personas.length) datos.personas.push({ id: id(), nombre: "Todos", codigo: c, vence: "", activo: true, servidores: null });
      estrenar("Desde ahora cada persona tiene su código y el panel tiene el tuyo. El código que ya repartiste sigue sirviendo en la app, con el nombre \"Todos\". Para que el cambio quede hecho, toca Guardar cambios.");
    }
    $("entrada").hidden = true; $("panel").hidden = $("barra").hidden = $("salir").hidden = false; pintar(); buscarVersion();
  } catch (x) { err(x.message); } finally { $("entrar").disabled = false; $("entrar").textContent = "Entrar"; }
};
$("salir").onclick = () => { const f = () => { guardado = JSON.stringify(datos); codigoCambio = false; location.reload(); }; cambios() ? preguntar("¿Salir sin guardar?", "Perderás los cambios que hiciste.", "Salir", f) : f(); };
addEventListener("beforeunload", e => { if (cambios() || ocupado) e.preventDefault(); });

function estrenar(t) { codigo = nuevoCodigo(); codigoCambio = true; $("ver-codigo").textContent = "••••-••••-••••"; $("mostrar").textContent = "Mostrar"; $("n-texto").textContent = t; $("n-codigo").textContent = codigo; $("d-nuevo").showModal(); }
$("n-copiar").onclick = () => copiarEn($("n-copiar"), codigo, () => {});
$("n-listo").onclick = () => { $("d-nuevo").close(); barra(); };
$("d-nuevo").oncancel = e => e.preventDefault();

// guardar
$("guardar").onclick = async () => {
  ocupado = true; barra("Guardando…");
  const foto = JSON.stringify(datos), nuevo = codigoCambio;
  try {
    const t = await empaquetar(datos, codigo);
    const r = await github(llave, { message: "Actualizar servidores del grupo", content: btoa(t), sha, branch: "main" });
    sha = r.content.sha; guardado = foto; codigoCambio = false;
    if (nuevo && leerGuardada()) escribirGuardada(await cerrar(llave, codigo));
    ocupado = false; barra(cambios() ? "" : "Guardado. Les llega al abrir la app");
  } catch (x) { ocupado = false; barra(x.message, true); }
};

// servidor
for (const r of Object.keys(REGIONES)) { const o = crear("option", "", r || "Colores de Boristream"); o.value = r; r ? $("region").append(o) : $("region").prepend(o); }
const tipo = () => document.querySelector("[name=tipo]:checked").value === "x";
function ponerTipo(x) { document.querySelector(`[name=tipo][value=${x ? "x" : "m"}]`).checked = true; $("cuenta").hidden = !x; $("l-url").textContent = x ? "Dirección del servidor" : "Enlace de la lista"; $("url").placeholder = x ? "http://servidor.com:8080" : "https://…/lista.m3u"; }
document.querySelectorAll("[name=tipo]").forEach(r => r.onchange = () => ponerTipo(tipo()));
function editar(s) {
  editando = s; $("borrar").hidden = !s; $("t-servidor").textContent = s ? "Editar servidor" : "Añadir servidor"; $("error-servidor").textContent = ""; $("detectado").hidden = true;
  ponerTipo(s ? s.xtream : true);
  $("nombre").value = s ? s.nombre : "Servidor " + (datos.servidores.length + 1);
  for (const k of ["url", "usuario", "clave"]) $(k).value = s ? s[k] : "";
  $("s-vence").value = s ? s.vence : ""; $("region").value = s ? s.region : ""; $("clave").type = "password"; $("ojo").textContent = "Ver"; $("d-servidor").showModal();
}
$("borrar").onclick = () => { const s = editando; $("d-servidor").close(); preguntar("¿Borrar " + s.nombre + "?", "Se quita de la app de todo el grupo. También se guardan los demás cambios que tengas pendientes.", "Borrar y guardar", () => { datos.servidores.splice(datos.servidores.indexOf(s), 1); for (const p of datos.personas) if (p.servidores) p.servidores = p.servidores.filter(x => x !== s.id); pintar(); $("guardar").click(); }); };
$("anadir").onclick = () => editar(null);
$("ojo").onclick = () => { const v = $("clave").type === "password"; $("clave").type = v ? "text" : "password"; $("ojo").textContent = v ? "Ocultar" : "Ver"; };
$("url").oninput = () => { const d = desdeM3u($("url").value); if (!d) return; ponerTipo(true); for (const k in d) $(k).value = d[k]; $("detectado").hidden = false; };
$("f-servidor").onsubmit = e => {
  e.preventDefault();
  const err = t => $("error-servidor").textContent = t, x = tipo();
  const s = { lista: editando ? editando.lista : listaCats(), cats: editando ? editando.cats : arreglo(), id: editando ? editando.id : id(), nombre: $("nombre").value.trim(), region: $("region").value, xtream: x, url: direccion($("url").value, x),
    usuario: x ? $("usuario").value.trim() : "", clave: x ? $("clave").value.trim() : "", activo: editando ? editando.activo : true, vence: fecha($("s-vence").value) };
  if (!s.nombre) return err("Ponle un nombre.");
  if (!s.url) return err("La dirección no es válida.");
  if (x && (!s.usuario || !s.clave)) return err("Escribe el usuario y la clave.");
  if (datos.servidores.some(o => o !== editando && mismo(o, s))) return err("Ese servidor ya está en la lista.");
  if (editando) Object.assign(editando, s); else datos.servidores.push(s);
  $("d-servidor").close(); pintar();
};

// categorías
let sCat = null, tCat = "vivo";
const visibles = () => { // primero las de arriba, luego las demás como las manda el servidor
  const l = sCat.lista[tCat], a = sCat.cats[tCat].a, m = new Map(l), q = $("cats-buscar").value.trim().toLowerCase(), n = sCat.cats[tCat].n;
  return [...a.filter(c => m.has(c)).map(c => [c, m.get(c)]), ...l.filter(c => !a.includes(c[0]))].filter(c => !q || c[1].toLowerCase().includes(q) || (n[c[0]] || "").toLowerCase().includes(q));
};
function categorias(s) {
  sCat = s; $("t-cats").textContent = "Categorías de " + s.nombre; $("cats-buscar").value = ""; tCat = TIPOS.find(t => s.lista[t].length) || "vivo";
  document.querySelector(`[name=tcat][value=${tCat}]`).checked = true; verCats(TIPOS.some(t => s.lista[t].length)); $("d-cats").showModal();
}
function verCats(hay) { $("cats-vacio").hidden = hay; $("cats-lleno").hidden = $("cats-renovar").hidden = !hay; $("cats-texto").value = $("error-cats").textContent = ""; if (hay) pintarCats(); }
function pintarCats() {
  const c = sCat.cats[tCat], l = visibles(), total = sCat.lista[tCat].length, x = new Set(c.x), filtrado = !!$("cats-buscar").value.trim();
  const fuera = sCat.lista[tCat].filter(k => x.has(k[0])).length;
  $("cats-cuenta").textContent = !total ? "Este servidor no tiene categorías de este tipo." : filtrado ? `${l.length} de ${total} coinciden` : `${total} ${total === 1 ? "categoría" : "categorías"}, ${fuera} ${fuera === 1 ? "escondida" : "escondidas"}`;
  $("cats-fuera").textContent = filtrado ? `Esconder estas ${l.length}` : "Esconder todas"; $("cats-dentro").textContent = filtrado ? `Mostrar estas ${l.length}` : "Mostrar todas";
  $("cats-fuera").disabled = $("cats-dentro").disabled = !l.length;
  $("cats-lista").replaceChildren(...l.map(([k, n]) => {
    const li = crear("li", (x.has(k) ? "fuera " : "") + (c.a.includes(k) ? "arriba" : "")), t = crear("div"), mas = crear("div", "mas"), i = c.a.indexOf(k);
    t.append(crear("strong", "", c.n[k] || n)); if (c.n[k]) t.append(crear("small", "", "Antes: " + n));
    const de = f => () => { f(); pintarCats(); barra(); const e = [...$("cats-lista").children].find(e => e.dataset.id === k); if (e) e.querySelector(".interruptor").focus({ preventScroll: true }); };
    const sw = boton("", "suave interruptor", de(() => { x.has(k) ? c.x.splice(c.x.indexOf(k), 1) : c.x.push(k); }));
    sw.setAttribute("role", "switch"); sw.setAttribute("aria-checked", !x.has(k)); sw.setAttribute("aria-label", "Mostrar " + n); sw.append(crear("i"));
    if (i < 0) mas.append(boton("Poner arriba", "suave", de(() => c.a.push(k)), "Poner arriba " + n));
    else {
      const m = d => { const b = boton(d < 0 ? "↑" : "↓", "suave", de(() => c.a.splice(i + d, 0, c.a.splice(i, 1)[0])), (d < 0 ? "Subir " : "Bajar ") + n); b.disabled = !c.a[i + d]; return b; };
      mas.append(m(-1), m(1), boton("Quitar de arriba", "suave", de(() => c.a.splice(i, 1)), "Quitar de arriba " + n));
    }
    mas.append(boton("Renombrar", "suave", () => {
      const e = crear("input"); e.value = c.n[k] || n; e.maxLength = 60; e.setAttribute("aria-label", "Nombre nuevo de " + n);
      const ok = de(() => { const v = e.value.trim(); if (v && v !== n) c.n[k] = v; else delete c.n[k]; });
      e.onkeydown = v => { if (v.key === "Enter") { v.preventDefault(); ok(); } }; mas.replaceChildren(e, boton("Guardar nombre", "principal", ok)); e.focus(); e.select();
    }, "Renombrar " + n));
    mas.append(destino(sCat, tCat, k, n));
    li.dataset.id = k; li.append(t, sw, mas); return li;
  }));
}
document.querySelectorAll("[name=tcat]").forEach(r => r.onchange = () => { tCat = r.value; pintarCats(); });
$("cats-buscar").oninput = pintarCats;
$("cats-fuera").onclick = () => { const c = sCat.cats[tCat]; c.x = [...new Set([...c.x, ...visibles().map(v => v[0])])]; pintarCats(); barra(); };
$("cats-dentro").onclick = () => { const c = sCat.cats[tCat], v = new Set(visibles().map(v => v[0])); c.x = c.x.filter(k => !v.has(k)); pintarCats(); barra(); };
$("cats-renovar").onclick = () => verCats(false);
$("cats-pegar").onclick = async () => {
  const err = t => $("error-cats").textContent = t; let t = $("cats-texto").value.trim(), d;
  if (!t) try { t = (await navigator.clipboard.readText()).trim(); } catch { return err("El navegador no dejó leer lo copiado. Pégalo a mano en el cuadro."); }
  try { d = JSON.parse(t); if (d.boristream !== "categorias" || !Array.isArray(d.servidores)) throw 0; } catch { return err("Eso no son las categorías de la app. Cópialas otra vez desde Ajustes."); }
  // Trae las de todos los servidores a la vez; lo que ya arreglaste se conserva.
  for (const s of datos.servidores) { const n = d.servidores.find(x => x && x.id === s.id); if (n) s.lista = listaCats(n); }
  if (!d.servidores.some(x => x && x.id === sCat.id)) return err("La app no mandó las de este servidor. Entra a él en la app, espera a que cargue y cópialas otra vez.");
  tCat = TIPOS.find(x => sCat.lista[x].length) || "vivo"; document.querySelector(`[name=tcat][value=${tCat}]`).checked = true; verCats(true); barra();
};

// a dónde va cada categoría
function destino(s, t, k, n) {
  const c = s.cats[t].s, e = crear("select", "destino"); e.setAttribute("aria-label", "A dónde va " + n);
  const casa = { vivo: "TV", peli: "Películas", serie: "Series" }[t];
  const l = t === "serie" ? [["", "Va en Series"]] : [["", "Va en: automático"], ["n", `Va en ${casa}, no es deporte`], ["d", "Va en Deportes"]];
  for (const [v, x] of [...l, ...datos.secciones.map(x => [x.id, "Va en " + x.nombre])]) { const o = crear("option", "", x); o.value = v; e.append(o); }
  e.value = c[k] || ""; e.onchange = () => { if (e.value) c[k] = e.value; else delete c[k]; pintarSecciones(); barra(); };
  return e;
}

// eventos
const momento = v => new Intl.DateTimeFormat("es", { weekday: "long", day: "numeric", month: "long", hour: "numeric", minute: "2-digit", hour12: true }).format(v);
const mayuscula = t => t.charAt(0).toUpperCase() + t.slice(1);
function pintarEventos() {
  const ahora = Date.now();
  $("eventos").replaceChildren(...[...datos.eventos].sort((a, b) => a.inicio - b.inicio).map(e => {
    const li = crear("li", e.fin <= ahora ? "apagado" : ""), q = crear("div");
    q.append(crear("strong", "", e.titulo), crear("p", "", e.fin <= ahora ? "Terminó" : e.inicio <= ahora ? "En vivo ahora" : mayuscula(momento(e.inicio))), crear("p", "", "Canal: " + e.canal));
    li.append(q, boton("Editar", "suave", () => editarEvento(e), "Editar " + e.titulo)); return li;
  }));
}
let evento = null;
const local = v => { const d = new Date(v); return iso(d) + "T" + String(d.getHours()).padStart(2, "0") + ":" + String(d.getMinutes()).padStart(2, "0"); };
function editarEvento(e) {
  evento = e; $("t-evento").textContent = e ? "Editar evento" : "Añadir evento"; $("e-borrar").hidden = !e; $("error-evento").textContent = "";
  $("e-titulo").value = e ? e.titulo : ""; $("e-detalle").value = e ? e.detalle : ""; $("e-canal").value = e ? e.canal : "";
  $("e-inicio").value = local(e ? e.inicio : Math.ceil((Date.now() + 6e4) / 36e5) * 36e5); $("e-dura").value = e ? Math.round((e.fin - e.inicio) / 36e5) : 3; $("d-evento").showModal();
}
$("nuevo-evento").onclick = () => editarEvento(null);
$("f-evento").onsubmit = x => {
  x.preventDefault();
  const err = t => $("error-evento").textContent = t, titulo = $("e-titulo").value.trim(), canal = $("e-canal").value.split(",").map(c => c.trim()).filter(Boolean).join(", "), inicio = Date.parse($("e-inicio").value), fin = inicio + $("e-dura").value * 36e5;
  if (!titulo) return err("Escribe el título.");
  if (!inicio) return err("Escoge el día y la hora.");
  if (fin <= Date.now()) return err("Ese evento ya habría terminado. Revisa el día y la hora.");
  if (!canal) return err("Escribe en qué canal lo dan.");
  const e = { id: evento ? evento.id : id(), titulo, detalle: $("e-detalle").value.trim(), inicio, fin, canal };
  if (evento) Object.assign(evento, e); else datos.eventos.push(e);
  $("d-evento").close(); pintar();
};
$("e-borrar").onclick = () => { datos.eventos.splice(datos.eventos.indexOf(evento), 1); $("d-evento").close(); pintar(); };

// secciones propias
for (const [k, n] of Object.entries(ICONOS)) { const o = crear("option", "", n); o.value = k; $("x-icono").append(o); }
let seccion = null, marcas = null, xServidor = null, xTipo = "vivo";
function pintarSecciones() {
  $("secciones").replaceChildren(...datos.secciones.map((x, i) => {
    const li = crear("li"), q = crear("div"), m = crear("div", "botones chicos");
    const n = datos.servidores.reduce((a, s) => a + TIPOS.reduce((b, t) => b + Object.values(s.cats[t].s).filter(v => v === x.id).length, 0), 0);
    q.append(crear("strong", "", x.nombre), crear("p", n ? "" : "mal", n === 1 ? "1 categoría" : n ? `${n} categorías` : "Sin categorías: no sale en la app"));
    const mover = d => { const b = boton(d < 0 ? "↑" : "↓", "suave", () => { datos.secciones.splice(i + d, 0, datos.secciones.splice(i, 1)[0]); pintar(); }, (d < 0 ? "Subir " : "Bajar ") + x.nombre); b.disabled = !datos.secciones[i + d]; return b; };
    m.append(mover(-1), mover(1), boton("Editar", "suave", () => editarSeccion(x), "Editar " + x.nombre)); li.append(q, m); return li;
  }));
  $("nueva-seccion").hidden = datos.secciones.length >= 8;
}
function editarSeccion(x) {
  seccion = x; xTipo = "vivo"; $("t-seccion").textContent = x ? "Editar sección" : "Añadir sección"; $("x-borrar").hidden = !x; $("error-seccion").textContent = $("x-buscar").value = "";
  $("x-nombre").value = x ? x.nombre : ""; $("x-icono").value = x ? x.icono : "estrella";
  marcas = new Map(datos.servidores.map(s => [s, Object.fromEntries(TIPOS.map(t => [t, new Set(x ? Object.keys(s.cats[t].s).filter(k => s.cats[t].s[k] === x.id) : [])]))]));
  $("x-servidor").replaceChildren(...datos.servidores.map((s, i) => { const o = crear("option", "", s.nombre + (s.region ? " · " + s.region : "")); o.value = i; return o; }));
  $("x-servidor-zona").hidden = datos.servidores.length < 2; verServidor(datos.servidores.find(s => TIPOS.some(t => s.lista[t].length)) || datos.servidores[0]); $("d-seccion").showModal();
}
function verServidor(s) {
  xServidor = s; const hay = !!s && TIPOS.some(t => s.lista[t].length); $("x-vacio").hidden = hay; $("x-lleno").hidden = !hay; $("x-traer").hidden = !s;
  if (!hay) return; $("x-servidor").value = datos.servidores.indexOf(s);
  if (!s.lista[xTipo].length) xTipo = TIPOS.find(t => s.lista[t].length); document.querySelector(`[name=xcat][value=${xTipo}]`).checked = true; pintarX();
}
const xVisibles = () => { const q = $("x-buscar").value.trim().toLowerCase(), n = xServidor.cats[xTipo].n; return xServidor.lista[xTipo].filter(c => !q || c[1].toLowerCase().includes(q) || (n[c[0]] || "").toLowerCase().includes(q)); };
function pintarX() {
  const l = xVisibles(), m = marcas.get(xServidor)[xTipo], c = xServidor.cats[xTipo];
  const cuenta = () => { $("x-cuenta").textContent = `${l.length === 1 ? "1 categoría" : l.length + " categorías"} a la vista. En la sección: ${[...marcas.values()].reduce((a, o) => a + TIPOS.reduce((b, t) => b + o[t].size, 0), 0)}`; }; cuenta();
  $("x-todas").textContent = l.length === 1 ? "Marcar esta" : `Marcar estas ${l.length}`; $("x-todas").disabled = $("x-ninguna").disabled = !l.length;
  $("x-lista").replaceChildren(...l.map(([k, n]) => {
    const li = crear("li"), f = crear("label", "fila"), i = crear("input"), t = crear("span", "", c.n[k] || n), otra = datos.secciones.find(x => x !== seccion && x.id === c.s[k]);
    i.type = "checkbox"; i.checked = m.has(k); i.onchange = () => { i.checked ? m.add(k) : m.delete(k); cuenta(); };
    if (otra) t.append(crear("small", "", "Ahora en " + otra.nombre)); f.append(i, t); li.append(f); return li;
  }));
}
$("x-servidor").onchange = () => verServidor(datos.servidores[+$("x-servidor").value]);
document.querySelectorAll("[name=xcat]").forEach(r => r.onchange = () => { xTipo = r.value; pintarX(); });
$("x-buscar").oninput = pintarX;
$("x-buscar").onkeydown = $("x-nombre").onkeydown = e => { if (e.key === "Enter") e.preventDefault(); }; // Enter no cierra la ventana a medias
$("x-todas").onclick = () => { for (const [k] of xVisibles()) marcas.get(xServidor)[xTipo].add(k); pintarX(); };
$("x-ninguna").onclick = () => { for (const [k] of xVisibles()) marcas.get(xServidor)[xTipo].delete(k); pintarX(); };
$("x-traer").onclick = () => { const s = xServidor; categorias(s); $("d-cats").addEventListener("close", () => verServidor(s), { once: true }); };
$("nueva-seccion").onclick = () => editarSeccion(null);
$("f-seccion").onsubmit = e => {
  e.preventDefault();
  const err = t => $("error-seccion").textContent = t, nombre = $("x-nombre").value.trim(), icono = $("x-icono").value;
  if (!nombre) return err("Ponle un nombre.");
  if (["inicio", "servidores", "deportes", "películas", "series", "buscar", "ajustes"].includes(nombre.toLowerCase()) || datos.secciones.some(x => x !== seccion && x.nombre.toLowerCase() === nombre.toLowerCase())) return err("Ya hay una sección con ese nombre.");
  if (![...marcas.values()].some(o => TIPOS.some(t => o[t].size))) return err("Marca al menos una categoría.");
  const x = seccion || { id: id() }; Object.assign(x, { nombre, icono }); if (!seccion) datos.secciones.push(x);
  for (const [s, o] of marcas) for (const t of TIPOS) { const c = s.cats[t].s; for (const k in c) if (c[k] === x.id && !o[t].has(k)) delete c[k]; for (const k of o[t]) c[k] = x.id; }
  $("d-seccion").close(); pintar();
};
$("x-borrar").onclick = () => {
  for (const s of datos.servidores) for (const t of TIPOS) for (const k in s.cats[t].s) if (s.cats[t].s[k] === seccion.id) delete s.cats[t].s[k];
  datos.secciones.splice(datos.secciones.indexOf(seccion), 1); $("d-seccion").close(); pintar();
};

// addons
let addon = null, leido = null;
/** stremio://sitio/x/manifest.json, …/configure o la dirección sola → https://sitio/x */
function enlaceAddon(t) {
  t = t.trim().replace(/^stremio:\/\//i, "https://"); if (!/^[a-z]+:\/\//i.test(t)) t = "https://" + t;
  try { const u = new URL(t); return u.protocol === "https:" && u.hostname.includes(".") ? u.origin + u.pathname.replace(/\/(manifest\.json|configure)?\/?$/i, "") : null; } catch { return null; }
}
/** Lo que la app puede usar de un manifiesto, o un error que explica por qué no sirve. */
function leerManifiesto(m) {
  if (!m || typeof m !== "object" || !texto(m.name) || !Array.isArray(m.resources)) throw Error("Ese enlace no es de un addon.");
  const r = m.resources.map(x => typeof x === "string" ? x : texto(x && x.name));
  if (m.behaviorHints && m.behaviorHints.configurationRequired) throw Error("Ese addon hay que configurarlo primero en su página. Copia el enlace que te dé al final.");
  if (m.behaviorHints && m.behaviorHints.adult) throw Error("Ese addon es de contenido para adultos.");
  const cats = (r.includes("catalog") || Array.isArray(m.catalogs) ? m.catalogs || [] : []).filter(c => c && ["movie", "series"].includes(c.type) && texto(c.id) && !(c.extra || []).some(e => e && e.isRequired) && !(c.extraRequired || []).length)
    .map(c => ({ t: c.type, i: c.id, n: texto(c.name) || c.id, si: false }));
  const tieneSubs = r.includes("subtitles");
  if (!cats.length && !tieneSubs) throw Error(r.includes("stream") ? "Ese addon solo da enlaces de video, y la app no los usa: el video sale de tus servidores." : "Ese addon no trae listas ni subtítulos.");
  return { nombre: m.name.slice(0, 40), cats, tieneSubs, video: r.includes("stream") };
}
function pintarAddons() {
  $("addons").replaceChildren(...datos.addons.map((a, i) => {
    const li = crear("li", a.activo ? "" : "apagado"), q = crear("div"), m = crear("div", "botones chicos"), n = a.cats.filter(c => c.si).length;
    const quienes = a.personas ? datos.personas.filter(p => a.personas.includes(p.id)).map(p => p.nombre).join(", ") || "Nadie lo ve" : "Todos";
    q.append(crear("strong", "", a.nombre), crear("p", "", [n ? n === 1 ? "1 lista" : n + " listas" : "", a.subs ? "Subtítulos" : ""].filter(Boolean).join(" y ") || "Sin nada marcado"), crear("p", "", quienes));
    const sw = boton("", "suave interruptor", () => { a.activo = !a.activo; pintar(); }); sw.setAttribute("role", "switch"); sw.setAttribute("aria-checked", a.activo); sw.setAttribute("aria-label", a.nombre + " encendido"); sw.append(crear("i"), a.activo ? "Encendido" : "Apagado");
    const mover = d => { const b = boton(d < 0 ? "↑" : "↓", "suave", () => { datos.addons.splice(i + d, 0, datos.addons.splice(i, 1)[0]); pintar(); }, (d < 0 ? "Subir " : "Bajar ") + a.nombre); b.disabled = !datos.addons[i + d]; return b; };
    m.append(sw, mover(-1), mover(1), boton("Editar", "suave", () => editarAddon(a), "Editar " + a.nombre)); li.append(q, m); return li;
  }));
}
function verAddon(a) {
  leido = a; $("a-datos").hidden = $("a-listo").hidden = !a; if (!a) return;
  $("a-nombre").value = a.nombre; $("a-listas-zona").hidden = !a.cats.length; $("a-subs-zona").hidden = !a.tieneSubs; $("a-subs").checked = a.subs;
  $("a-listas").replaceChildren(...a.cats.map(c => { const l = crear("label", "fila"), i = crear("input"), t = crear("span", "", c.n); i.type = "checkbox"; i.checked = c.si; i.onchange = () => { c.si = i.checked; }; t.append(crear("small", "", c.t === "movie" ? "Películas" : "Series")); l.append(i, t); return l; }));
}
function editarAddon(a) {
  addon = a; $("t-addon").textContent = a ? "Editar addon" : "Añadir addon"; $("a-borrar").hidden = !a; $("a-url").value = a ? a.url + "/manifest.json" : ""; $("a-estado").textContent = $("error-addon").textContent = "";
  $("a-buscar").textContent = a ? "Probar y leer otra vez" : "Leer addon";
  verAddon(a ? { nombre: a.nombre, subs: a.subs, tieneSubs: a.tieneSubs, url: a.url, cats: a.cats.map(c => ({ ...c })) } : null);
  document.querySelector(`[name=quienes][value=${a && a.personas ? "algunos" : "todos"}]`).checked = true;
  $("a-personas").replaceChildren(...datos.personas.map(p => { const l = crear("label", "fila"), i = crear("input"); i.type = "checkbox"; i.value = p.id; i.checked = !!(a && a.personas && a.personas.includes(p.id)); i.onchange = () => { document.querySelector("[name=quienes][value=algunos]").checked = true; }; l.append(i, crear("span", "", p.nombre)); return l; }));
  $("d-addon").showModal();
}
$("nuevo-addon").onclick = () => editarAddon(null);
$("a-url").onkeydown = e => { if (e.key === "Enter") { e.preventDefault(); $("a-buscar").click(); } };
$("a-buscar").onclick = async () => {
  const url = enlaceAddon($("a-url").value), e = t => $("error-addon").textContent = t; e("");
  if (!url) return e("Pega el enlace completo. Empieza con https:// y termina en manifest.json.");
  $("a-estado").textContent = "Leyendo…"; $("a-buscar").disabled = true;
  try {
    let r; try { r = await fetch(url + "/manifest.json", { cache: "no-store", credentials: "omit", referrerPolicy: "no-referrer" }); } catch { throw Error("El addon no contesta, o no deja leerlo desde aquí."); }
    if (!r.ok) throw Error("El addon contestó con el error " + r.status + ".");
    let m; try { m = await r.json(); } catch { throw Error("Ese enlace no es de un addon."); }
    const x = leerManifiesto(m), antes = leido && leido.url === url ? leido : null;
    // Lo que ya estaba marcado se queda; en uno nuevo se marcan las dos primeras de cada tipo.
    for (const t of ["movie", "series"]) x.cats.filter(c => c.t === t).forEach((c, k) => { const v = antes && antes.cats.find(y => y.t === c.t && y.i === c.i); c.si = antes ? !!(v && v.si) : k < 2; });
    verAddon({ ...x, url, subs: antes ? antes.subs && x.tieneSubs : x.tieneSubs, nombre: antes ? $("a-nombre").value || x.nombre : x.nombre });
    $("a-estado").textContent = "Responde bien." + (x.video ? " Sus enlaces de video no se usan." : "");
  } catch (x) { $("a-estado").textContent = ""; e(x.message); } finally { $("a-buscar").disabled = false; }
};
$("f-addon").onsubmit = x => {
  x.preventDefault(); const e = t => $("error-addon").textContent = t; if (!leido) return e("Primero toca Leer addon.");
  const nombre = $("a-nombre").value.trim(), subs = leido.tieneSubs && $("a-subs").checked, algunos = document.querySelector("[name=quienes]:checked").value === "algunos", personas = algunos ? [...$("a-personas").querySelectorAll("input:checked")].map(i => i.value) : null;
  if (enlaceAddon($("a-url").value) !== leido.url) return e("Cambiaste el enlace. Toca el botón para leerlo otra vez.");
  if (!nombre) return e("Ponle un nombre.");
  if (!subs && !leido.cats.some(c => c.si)) return e("Marca al menos una lista o los subtítulos.");
  if (algunos && !personas.length) return e("Marca al menos una persona.");
  if (datos.addons.some(a => a !== addon && a.url === leido.url)) return e("Ese addon ya está puesto.");
  const a = { id: addon ? addon.id : id(), nombre, url: leido.url, activo: addon ? addon.activo : true, subs, tieneSubs: leido.tieneSubs, cats: leido.cats, personas };
  if (addon) Object.assign(addon, a); else datos.addons.push(a);
  $("d-addon").close(); pintar();
};
$("a-borrar").onclick = () => { datos.addons.splice(datos.addons.indexOf(addon), 1); $("d-addon").close(); pintar(); };

// pósters
$("poster").onchange = () => { datos.poster = $("poster").value; barra(); };
function pintarArreglos() {
  $("arreglos").replaceChildren(...datos.arreglos.map(a => {
    const li = crear("li"), i = crear("img"), q = crear("div"); i.src = a.u; i.alt = ""; i.loading = "lazy"; q.append(crear("strong", "", a.n));
    li.append(i, q, boton("Quitar", "suave", () => { datos.arreglos.splice(datos.arreglos.indexOf(a), 1); pintar(); }, "Quitar el póster de " + a.n)); return li;
  }));
}
async function tmdb(ruta, q) {
  const u = new URL("https://api.themoviedb.org/3/" + ruta), larga = datos.tmdb.startsWith("eyJ"); for (const k in q) u.searchParams.set(k, q[k]); if (!larga) u.searchParams.set("api_key", datos.tmdb);
  let r; try { r = await fetch(u, { headers: larga ? { Authorization: "Bearer " + datos.tmdb } : {}, credentials: "omit", referrerPolicy: "no-referrer" }); } catch { throw Error("No se pudo conectar con TMDB."); }
  if (r.status === 401) throw Error("TMDB no acepta la llave."); if (!r.ok) throw Error("TMDB contestó con el error " + r.status + "."); return r.json();
}
$("nuevo-arreglo").onclick = () => { $("r-nombre").value = $("r-estado").textContent = $("error-poster").textContent = ""; $("r-lista").textContent = ""; $("d-poster").showModal(); };
const carta = (img, t, f) => { const b = boton("", "", f, t), i = crear("img"); i.src = "https://image.tmdb.org/t/p/w185" + img; i.alt = ""; i.loading = "lazy"; b.append(i); if (t) b.append(crear("span", "", t)); return b; };
const tituloLimpio = n => { const a = (n.match(/[(\[]((?:19|20)\d\d)[)\]]/) || [])[1] || ""; return [n.replace(/^\s*[A-Z]{2,4}\s*[|:-]\s*/, "").replace(/(.)[(\[].*$/, "$1").replace(/\b(4K|HD|FHD|UHD|LAT|CAST|ESP|SUB|DUAL)\b/g, "").trim(), a]; };
$("f-poster").onsubmit = async x => {
  x.preventDefault(); const e = t => $("error-poster").textContent = t, s = t => $("r-estado").textContent = t, n = $("r-nombre").value.trim(); e(""); $("r-lista").textContent = "";
  if (!datos.tmdb) return e("Primero pon tu llave de TMDB, un poco más arriba en el panel."); if (!n) return e("Escribe el nombre.");
  const [q, anio] = tituloLimpio(n); s("Buscando…");
  try {
    const l = ((await tmdb("search/multi", { query: q, language: "es-MX" })).results || []).filter(r => ["movie", "tv"].includes(r.media_type) && r.poster_path);
    const de = r => (r.release_date || r.first_air_date || "").slice(0, 4); if (anio) l.sort((a, b) => (de(b) === anio) - (de(a) === anio));
    s(l.length ? "Toca la correcta." : "No encontré nada con ese nombre.");
    $("r-lista").replaceChildren(...l.slice(0, 12).map(r => carta(r.poster_path, (r.title || r.name) + (de(r) ? ` (${de(r)})` : ""), async () => {
      s("Buscando sus pósters…"); e("");
      try {
        const p = [...new Set([r.poster_path, ...((await tmdb(`${r.media_type}/${r.id}/images`, { include_image_language: "es,en,null" })).posters || []).sort((a, b) => (b.iso_639_1 === "es") - (a.iso_639_1 === "es")).map(y => y.file_path)])].slice(0, 24);
        s("Toca el póster que quieras."); $("r-lista").replaceChildren(...p.map((y, k) => { const b = carta(y, "", () => { datos.arreglos = datos.arreglos.filter(a => a.n !== n); datos.arreglos.push({ n, u: "https://image.tmdb.org/t/p/w342" + y }); $("d-poster").close(); pintar(); }); b.setAttribute("aria-label", "Póster " + (k + 1)); return b; }));
      } catch (y) { s(""); e(y.message); }
    })));
  } catch (y) { s(""); e(y.message); }
};

// portada
function pintarPortada() {
  $("portada").replaceChildren(...datos.portada.map((x, i) => {
    const li = crear("li"), q = crear("div"), m = crear("div", "botones chicos"); if (x.u) { const g = crear("img"); g.src = x.u; g.alt = ""; g.loading = "lazy"; li.append(g); }
    q.append(crear("strong", "", x.n), crear("p", "", (x.t === "peli" ? "Película" : "Serie") + (x.a ? ", " + x.a : "")));
    const mover = d => { const b = boton(d < 0 ? "↑" : "↓", "suave", () => { datos.portada.splice(i + d, 0, datos.portada.splice(i, 1)[0]); pintar(); }, (d < 0 ? "Subir " : "Bajar ") + x.n); b.disabled = !datos.portada[i + d]; return b; };
    m.append(mover(-1), mover(1), boton("Quitar", "suave", () => { datos.portada.splice(i, 1); pintar(); }, "Quitar " + x.n)); li.append(q, m); return li;
  }));
}
function ponerPortada(x) {
  if (datos.portada.length >= 12) return $("error-portada").textContent = "Caben 12. Quita alguno primero.";
  if (datos.portada.some(y => y.t === x.t && y.n === x.n && y.a === x.a)) return $("error-portada").textContent = "Ya está en la portada.";
  datos.portada.push(x); $("d-portada").close(); pintar();
}
$("nueva-portada").onclick = () => { $("o-nombre").value = $("o-estado").textContent = $("error-portada").textContent = ""; $("o-lista").textContent = ""; $("o-mano").hidden = true; $("d-portada").showModal(); };
$("o-peli").onclick = $("o-serie").onclick = e => { const n = $("o-nombre").value.trim(); if (n) ponerPortada({ t: e.target.id === "o-peli" ? "peli" : "serie", n, o: "", a: "", u: "" }); };
$("f-portada").onsubmit = async x => {
  x.preventDefault(); const e = t => $("error-portada").textContent = t, s = t => $("o-estado").textContent = t, n = $("o-nombre").value.trim(); e(""); $("o-lista").textContent = ""; $("o-mano").hidden = true;
  if (!n) return e("Escribe el nombre.");
  const mano = t => { s(t); $("o-mano").hidden = false; };
  if (!datos.tmdb) return mano("Sin la llave de TMDB, el nombre tiene que ser igual al de la app.");
  s("Buscando…");
  try {
    const l = ((await tmdb("search/multi", { query: tituloLimpio(n)[0], language: "es-MX" })).results || []).filter(r => ["movie", "tv"].includes(r.media_type) && r.poster_path).slice(0, 12);
    if (!l.length) return mano("No lo encontré en TMDB. Puedes añadirlo con el nombre igual al de la app.");
    s("Toca la correcta.");
    $("o-lista").replaceChildren(...l.map(r => { const t = r.title || r.name, a = (r.release_date || r.first_air_date || "").slice(0, 4); return carta(r.poster_path, t + (a ? ` (${a})` : ""), () => ponerPortada({ t: r.media_type === "movie" ? "peli" : "serie", n: t, o: r.original_title || r.original_name || "", a, u: "https://image.tmdb.org/t/p/w500" + r.poster_path })); }));
  } catch (y) { s(""); e(y.message); $("o-mano").hidden = false; }
};

// copias anteriores: cada guardado es un cambio en GitHub
$("ver-copias").onclick = async () => {
  const e = t => $("copias-estado").textContent = t; $("copias").textContent = ""; e("Buscando copias…"); $("d-copias").showModal();
  try {
    const l = (await github(llave, null, REPO.replace("contents/grupo.txt", "commits?sha=main&path=grupo.txt&per_page=21"))).slice(1);
    e(l.length ? "La de arriba es la más reciente antes de la que tienes ahora." : "Todavía no hay copias anteriores.");
    $("copias").replaceChildren(...l.map(c => {
      const li = crear("li"), q = crear("div"); q.append(crear("strong", "", mayuscula(momento(Date.parse(c.commit.committer.date)))));
      const v = boton("Ver", "suave", async () => {
        v.disabled = true; v.textContent = "Abriendo…";
        try {
          const f = await github(llave, null, REPO + "?ref=" + encodeURIComponent(c.sha)), t = atob(f.content.replace(/\s/g, "")).trim();
          let a; try { a = normal((await desempaquetar(t, codigo)).datos); } catch { throw Error("No se puede abrir: se guardó con otro código de administrador."); }
          q.append(crear("p", "", diferencia(a))); v.replaceWith(boton("Volver a esta", "principal", () => volver(a)));
        } catch (x) { q.append(crear("p", "mal", x.message)); v.remove(); }
      }); li.append(q, v); return li;
    }));
  } catch (x) { e(x.message); }
};
function diferencia(a) {
  const n = l => l.map(x => x.nombre || x.titulo).join(", "), r = [], vuelven = [], salen = [];
  for (const k of ["servidores", "personas", "secciones", "eventos", "addons"]) {
    const vuelve = a[k].filter(x => !datos[k].some(y => y.id === x.id)), sale = datos[k].filter(x => !a[k].some(y => y.id === x.id));
    vuelven.push(...vuelve); salen.push(...sale);
  }
  if (vuelven.length) r.push("Vuelve: " + n(vuelven)); if (salen.length) r.push("Se quita: " + n(salen));
  const c = a.personas.filter(x => datos.personas.some(y => y.id === x.id && y.codigo !== x.codigo));
  if (c.length) r.push("Vuelve el código anterior de: " + n(c));
  return `${a.servidores.length} servidores y ${a.personas.length} personas. ` + (r.length ? r.join(". ") + "." : JSON.stringify(a) === JSON.stringify(datos) ? "Es igual a lo que tienes." : "Tiene lo mismo, con otros ajustes.");
}
function volver(a) { datos = a; $("aviso").value = datos.aviso; $("tmdb").value = datos.tmdb; $("poster").value = datos.poster; $("pedidos").value = numeroBonito(datos.pedidos); $("d-copias").close(); pintar(); barra("Copia lista. Revísala y toca Guardar cambios"); }

// versión mínima
let nueva = null;
async function buscarVersion() {
  try { const r = await fetch("https://api.github.com/repos/baskettv23/Boristream/releases/latest", { headers: { Accept: "application/vnd.github+json", Authorization: "Bearer " + llave } }); if (r.ok) nueva = +(await r.json()).tag_name.split(".").pop() || null; } catch {}
  pintarVersion(!nueva);
}
function pintarVersion(fallo) {
  const m = datos.minima, b = $("obligar"), v = n => "1.0." + n;
  $("version").textContent = (nueva ? `La más nueva es la ${v(nueva)}. ` : fallo ? "No se pudo ver cuál es la más nueva. " : "Buscando la versión más nueva… ") + (m ? `Ahora se pide la ${v(m)} o una más nueva para poder usar la app.` : "Ahora no obligas a nadie a actualizar.");
  b.hidden = !m && !nueva; const sube = nueva && nueva > m; b.textContent = sube ? "Obligar a usar la " + v(nueva) : "Dejar de obligar";
  $("no-obligar").hidden = !(m && sube);
}
$("obligar").onclick = () => { datos.minima = nueva && nueva > datos.minima ? nueva : 0; pintarVersion(); barra(); };
$("no-obligar").onclick = () => { datos.minima = 0; pintarVersion(); barra(); };

// importar
$("importar").onclick = () => { $("texto").value = $("i-codigo").value = ""; $("error-importar").textContent = ""; $("d-importar").showModal(); };
$("f-importar").onsubmit = async e => {
  e.preventDefault();
  let d; try { d = normal(await abrir($("texto").value, $("i-codigo").value)); } catch { return $("error-importar").textContent = "No se pudo abrir. Copia el texto completo y escribe el código que salió con él."; }
  const n = d.servidores.filter(s => !datos.servidores.some(o => mismo(o, s)));
  datos.servidores.push(...n); $("d-importar").close(); pintar();
  barra(n.length ? `${n.length === 1 ? "1 servidor importado" : n.length + " servidores importados"}. Falta guardar` : "Esos servidores ya estaban");
};

// personas
let persona = null, codigoPersona = "";
const algunos = () => document.querySelector("[name=cuales]:checked").value === "algunos";
document.querySelectorAll("[name=cuales]").forEach(x => x.onchange = () => { $("p-servidores").hidden = !algunos(); });
function editarPersona(p) {
  persona = p; codigoPersona = p ? p.codigo : nuevoCodigo(); $("t-persona").textContent = p ? "Editar persona" : "Añadir persona"; $("error-persona").textContent = "";
  $("p-borrar").hidden = $("p-codigo-zona").hidden = !p; $("p-cambiado").hidden = true; $("p-nombre").value = p ? p.nombre : ""; $("p-vence").value = p ? p.vence : ""; $("p-tel").value = p ? numeroBonito(p.tel) : ""; $("p-mensaje").value = p ? p.mensaje : "";
  document.querySelector(`[name=cuales][value=${p && p.servidores ? "algunos" : "todos"}]`).checked = true; $("p-servidores").hidden = !algunos();
  $("p-servidores").replaceChildren(...(datos.servidores.length ? datos.servidores.map(s => { const l = crear("label", "fila"), c = crear("input"); c.type = "checkbox"; c.value = s.id; c.checked = !!(p && p.servidores && p.servidores.includes(s.id)); l.append(c, s.nombre + (s.region ? " · " + s.region : "")); return l; }) : [crear("p", "nota", "Primero añade servidores.")]));
  $("d-persona").showModal();
}
$("nueva").onclick = () => editarPersona(null);
document.querySelectorAll("[data-meses]").forEach(b => b.onclick = () => {
  const n = +b.dataset.meses; if (!n) return $("p-vence").value = "";
  // Se suma desde lo que ya tenga pagado, o desde hoy si venció. El 31 de enero más un mes es fin de febrero.
  const v = $("p-vence").value, [a, m, d] = (v && v > hoy() ? v : hoy()).split("-").map(Number), fin = new Date(a, m - 1 + n + 1, 0).getDate();
  $("p-vence").value = iso(new Date(a, m - 1 + n, Math.min(d, fin)));
});
$("p-cambiar").onclick = () => { codigoPersona = nuevoCodigo(); $("p-cambiado").hidden = false; };
$("f-persona").onsubmit = e => {
  e.preventDefault();
  const err = t => $("error-persona").textContent = t, nombre = $("p-nombre").value.trim();
  const l = algunos() ? [...$("p-servidores").querySelectorAll("input:checked")].map(c => c.value) : null;
  if (!nombre) return err("Escribe el nombre.");
  if (l && !l.length) return err("Marca al menos un servidor, o escoge Todos.");
  const tel = telefono($("p-tel").value); if ($("p-tel").value.trim() && !tel) return err("Ese número no está completo. Escríbelo con el código de área.");
  const x = { tel, mensaje: $("p-mensaje").value.trim(), id: persona ? persona.id : id(), nombre, codigo: codigoPersona, vence: fecha($("p-vence").value), activo: persona ? persona.activo : true, servidores: l };
  if (persona) Object.assign(persona, x); else datos.personas.push(x);
  $("d-persona").close(); pintar();
};
$("p-borrar").onclick = () => { const p = persona; $("d-persona").close(); preguntar("¿Borrar a " + p.nombre + "?", "Su código deja de servir y se le quitan los servidores. A los demás no les cambia nada. También se guardan los otros cambios que tengas pendientes.", "Borrar y guardar", () => { datos.personas.splice(datos.personas.indexOf(p), 1); pintar(); $("guardar").click(); }); };

// aviso y código
$("aviso").oninput = () => { datos.aviso = $("aviso").value.trim(); barra(); };
$("tmdb").oninput = () => { const v = $("tmdb").value.trim(); datos.tmdb = llaveTmdb(v); $("error-tmdb").textContent = v && !datos.tmdb ? "Esa no parece una llave de TMDB. Tiene 32 letras y números." : ""; barra(); };
$("pedidos").oninput = () => { const v = $("pedidos").value.trim(); datos.pedidos = telefono(v); $("error-pedidos").textContent = v && !datos.pedidos ? "Ese número no está completo. Escríbelo con el código de área." : ""; barra(); };
$("mostrar").onclick = () => { const v = $("mostrar").textContent === "Mostrar"; $("ver-codigo").textContent = v ? codigo : "••••-••••-••••"; $("mostrar").textContent = v ? "Ocultar" : "Mostrar"; };
$("copiar").onclick = () => copiarEn($("copiar"), codigo, () => { $("ver-codigo").textContent = codigo; $("mostrar").textContent = "Ocultar"; });
$("cambiar").onclick = () => preguntar("¿Cambiar tu código?", "Es el que abre este panel. A tu gente no le cambia nada.", "Cambiar", () => estrenar("Empieza a servir cuando toques Guardar cambios."));

$("entrada").hidden = false; pedirLlave(!leerGuardada());
if (!crypto.subtle) $("error-entrar").textContent = "Abre el panel con https para poder usarlo.";
