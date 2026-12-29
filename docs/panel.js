"use strict";
const REPO = "https://api.github.com/repos/baskettv23/Boristream/contents/grupo.txt";
const GUARDADA = "boristream.panel.llave";

// ---- cifrado: tiene que coincidir con datos/Grupo.kt de la app ----
const LETRAS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
const limpio = c => [...c.toUpperCase()].filter(x => LETRAS.includes(x)).join("");
const bonito = c => limpio(c).replace(/(.{4})(?=.)/g, "$1-");
const nuevoCodigo = () => bonito([...crypto.getRandomValues(new Uint8Array(12))].map(b => LETRAS[b & 31]).join(""));
const aB64 = b => { let s = ""; for (const x of b) s += String.fromCharCode(x); return btoa(s); };
const deB64 = t => Uint8Array.from(atob(t.replace(/\s/g, "")), c => c.charCodeAt(0));

async function cifra(codigo, sal) {
  const k = await crypto.subtle.importKey("raw", new TextEncoder().encode(limpio(codigo)), "PBKDF2", false, ["deriveKey"]);
  return crypto.subtle.deriveKey({ name: "PBKDF2", hash: "SHA-1", salt: sal, iterations: 100000 }, k, { name: "AES-GCM", length: 256 }, false, ["encrypt", "decrypt"]);
}
async function cerrar(dato, codigo) {
  const sal = crypto.getRandomValues(new Uint8Array(16)), iv = crypto.getRandomValues(new Uint8Array(12));
  const c = new Uint8Array(await crypto.subtle.encrypt({ name: "AES-GCM", iv }, await cifra(codigo, sal), new TextEncoder().encode(JSON.stringify(dato))));
  const b = new Uint8Array(28 + c.length); b.set(sal); b.set(iv, 16); b.set(c, 28);
  return aB64(b);
}
async function abrir(texto, codigo) {
  const b = deB64(texto);
  const c = await crypto.subtle.decrypt({ name: "AES-GCM", iv: b.slice(16, 28) }, await cifra(codigo, b.slice(0, 16)), b.slice(28));
  return JSON.parse(new TextDecoder().decode(c));
}

// ---- datos ----
const R = "#D0233B", B = "#EDEFF7", A = "#1D3F9B", V = "#118A4E", Y = "#F6BE2B", N = "#23263A";
const REGIONES = {
  "Mundo": [1, "#38B6FF", "#2F8FD8", "#143E86", "#0B1A4A"], "Puerto Rico": [0, R, B, R, B, R], "España": [0, R, Y, Y, R], "Estados Unidos": [0, R, B, R, B, R, B, R],
  "México": [1, V, B, R], "Rep. Dominicana": [0, A, B, R], "Colombia": [0, Y, Y, A, R], "Argentina": [0, "#6DB4E8", B, "#6DB4E8"], "Chile": [0, B, R],
  "Venezuela": [0, Y, A, R], "Perú": [1, R, B, R], "Costa Rica": [0, A, B, R, R, B, A], "Italia": [1, V, B, R], "Francia": [1, A, B, R], "Alemania": [0, N, R, Y],
  "Reino Unido": [0, A, B, R, B, A], "Portugal": [1, V, R, R], "Brasil": [0, V, Y, A, Y, V], "Canadá": [1, R, B, R],
  "Noticias": [1, "#FF6F61", "#8E2F58", "#2B2F78"], "Deportes": [1, "#1FA35B", "#17824A", "#1FA35B", "#17824A"],
  "Películas": [0, "#3B1E6B", "#6A2C91", "#B03A8E", "#FF6F61"], "Infantil": [0, "#FF6F61", Y, "#1FD8C5", "#5B7CFF"], "": [0, "#1FD8C5", "#17869B", "#2B3F8F", "#FF6F61"],
};
const id = () => aB64(crypto.getRandomValues(new Uint8Array(9))).replace(/[+/]/g, "x");
const texto = v => typeof v === "string" ? v : "";
function normal(d) { // acepta la lista simple que exporta la app y el formato del panel
  const l = Array.isArray(d) ? d : Array.isArray(d && d.servidores) ? d.servidores : [];
  return { aviso: texto(d && d.aviso), servidores: l.filter(s => s && texto(s.url)).map(s => ({
    id: texto(s.id) || id(), nombre: texto(s.nombre) || "Servidor", region: s.region in REGIONES ? s.region : "", xtream: s.xtream === true || s.xtream === "true",
    url: s.url, usuario: texto(s.usuario), clave: texto(s.clave), activo: s.activo !== false })) };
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
async function github(llave, cuerpo) {
  let r;
  try {
    r = await fetch(REPO + (cuerpo ? "" : "?ref=main"), { method: cuerpo ? "PUT" : "GET", cache: "no-store",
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
    const sw = boton("", "suave interruptor", () => { s.activo = !s.activo; pintar(); foco(i, ".interruptor"); });
    sw.setAttribute("role", "switch"); sw.setAttribute("aria-checked", s.activo); sw.setAttribute("aria-label", s.nombre + " encendido"); sw.append(crear("i"), s.activo ? "Encendido" : "Apagado");
    const mover = (d, x, n) => { const b = boton(x, "suave mover", () => { l.splice(i + d, 0, l.splice(i, 1)[0]); pintar(); foco(i + d, ".mandos button:nth-child(" + (d < 0 ? 2 : 3) + ")"); }, n + " " + s.nombre); b.disabled = !l[i + d]; return b; };
    m.append(sw, mover(-1, "↑", "Subir"), mover(1, "↓", "Bajar"), boton("Editar", "suave", () => editar(s), "Editar " + s.nombre));
    li.append(cara, m); ul.append(li);
  });
  const n = l.filter(s => s.activo).length;
  $("resumen").textContent = l.length === 1 ? `1 servidor, ${n ? "encendido" : "apagado"}` : `${l.length} servidores, ${n} encendidos`;
  $("vacio").hidden = l.length > 0; $("resumen").hidden = !l.length; barra();
}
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
    let d = null;
    if (t) try { d = await abrir(t, c); } catch { throw Error("Ese código no abre las listas publicadas."); }
    llave = k; codigo = c; sha = f.sha; datos = normal(d); guardado = JSON.stringify(datos); codigoCambio = !t;
    if (!$("zona-llave").hidden) escribirGuardada($("recordar").checked ? await cerrar(k, c) : null);
    $("llave").value = ""; $("codigo").value = ""; $("aviso").value = datos.aviso; $("ver-codigo").textContent = "••••-••••-••••"; $("mostrar").textContent = "Mostrar";
    $("entrada").hidden = true; $("panel").hidden = $("barra").hidden = $("salir").hidden = false; pintar();
  } catch (x) { err(x.message); } finally { $("entrar").disabled = false; $("entrar").textContent = "Entrar"; }
};
$("salir").onclick = () => { const f = () => { guardado = JSON.stringify(datos); codigoCambio = false; location.reload(); }; cambios() ? preguntar("¿Salir sin guardar?", "Perderás los cambios que hiciste.", "Salir", f) : f(); };
addEventListener("beforeunload", e => { if (cambios() || ocupado) e.preventDefault(); });

// guardar
$("guardar").onclick = async () => {
  ocupado = true; barra("Guardando…");
  const foto = JSON.stringify(datos), nuevo = codigoCambio;
  try {
    const t = await cerrar({ version: 2, aviso: datos.aviso, servidores: datos.servidores }, codigo);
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
  $("region").value = s ? s.region : ""; $("clave").type = "password"; $("ojo").textContent = "Ver"; $("d-servidor").showModal();
}
$("borrar").onclick = () => { const s = editando; $("d-servidor").close(); preguntar("¿Borrar " + s.nombre + "?", "Se quita de la app de todo el grupo. También se guardan los demás cambios que tengas pendientes.", "Borrar y guardar", () => { datos.servidores.splice(datos.servidores.indexOf(s), 1); pintar(); $("guardar").click(); }); };
$("anadir").onclick = () => editar(null);
$("ojo").onclick = () => { const v = $("clave").type === "password"; $("clave").type = v ? "text" : "password"; $("ojo").textContent = v ? "Ocultar" : "Ver"; };
$("url").oninput = () => { const d = desdeM3u($("url").value); if (!d) return; ponerTipo(true); for (const k in d) $(k).value = d[k]; $("detectado").hidden = false; };
$("f-servidor").onsubmit = e => {
  e.preventDefault();
  const err = t => $("error-servidor").textContent = t, x = tipo();
  const s = { id: editando ? editando.id : id(), nombre: $("nombre").value.trim(), region: $("region").value, xtream: x, url: direccion($("url").value, x),
    usuario: x ? $("usuario").value.trim() : "", clave: x ? $("clave").value.trim() : "", activo: editando ? editando.activo : true };
  if (!s.nombre) return err("Ponle un nombre.");
  if (!s.url) return err("La dirección no es válida.");
  if (x && (!s.usuario || !s.clave)) return err("Escribe el usuario y la clave.");
  if (datos.servidores.some(o => o !== editando && mismo(o, s))) return err("Ese servidor ya está en la lista.");
  if (editando) Object.assign(editando, s); else datos.servidores.push(s);
  $("d-servidor").close(); pintar();
};

// importar
$("importar").onclick = () => { $("texto").value = ""; $("error-importar").textContent = ""; $("d-importar").showModal(); };
$("f-importar").onsubmit = async e => {
  e.preventDefault();
  let d; try { d = normal(await abrir($("texto").value, codigo)); } catch { return $("error-importar").textContent = "No se pudo abrir. Copia el texto completo y usa el mismo código de la app."; }
  const n = d.servidores.filter(s => !datos.servidores.some(o => mismo(o, s)));
  datos.servidores.push(...n); $("d-importar").close(); pintar();
  barra(n.length ? `${n.length === 1 ? "1 servidor importado" : n.length + " servidores importados"}. Falta guardar` : "Esos servidores ya estaban");
};

// aviso y código
$("aviso").oninput = () => { datos.aviso = $("aviso").value.trim(); barra(); };
$("mostrar").onclick = () => { const v = $("mostrar").textContent === "Mostrar"; $("ver-codigo").textContent = v ? codigo : "••••-••••-••••"; $("mostrar").textContent = v ? "Ocultar" : "Mostrar"; };
$("copiar").onclick = async () => { try { await navigator.clipboard.writeText(codigo); $("copiar").textContent = "Copiado"; setTimeout(() => $("copiar").textContent = "Copiar", 2000); } catch { $("ver-codigo").textContent = codigo; $("mostrar").textContent = "Ocultar"; } };
$("cambiar").onclick = () => preguntar("¿Cambiar el código?", "Cuando guardes, el código viejo deja de servir y a todos se les quitan estos servidores hasta que escriban el nuevo. Si alguien ya vio tus claves, cámbialas también con tu proveedor.", "Cambiar", () => {
  codigo = nuevoCodigo(); codigoCambio = true; $("ver-codigo").textContent = codigo; $("mostrar").textContent = "Ocultar"; barra("Apunta el código nuevo y guarda");
});

$("entrada").hidden = false; pedirLlave(!leerGuardada());
if (!crypto.subtle) $("error-entrar").textContent = "Abre el panel con https para poder usarlo.";
