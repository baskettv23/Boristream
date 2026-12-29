# Boristream

App de IPTV para Android, tablet y Google TV. Los servidores (Xtream o M3U) los pone quien administra desde el panel; en la app solo se escribe un código. Usa solo contenido que tengas derecho a ver.

**Instalar:** baja `Boristream.apk` de [Releases](../../releases/latest).

## Qué hace
- TV en vivo, películas y series, con búsqueda por nombre
- Varios servidores a la vez: pantalla para elegir, búsqueda en todos y cambio de servidor sin salir del canal
- Favoritos (mantén presionada una tarjeta), seguir viendo y siguiente episodio automático
- Control parental con PIN: esconde las categorías de adultos y las que elijas
- ExoPlayer (Media3) con VLC de respaldo automático
- Avisa cuando hay una versión nueva y comprueba la descarga antes de instalar

## Servidores integrados
La app los lee de este repo al abrir; para cambiarlos no hace falta otra APK.

- **`servidores.json`**: listas abiertas para todos, sin código (ahora está vacío). Ejemplo: `{"nombre": "Servidor 1", "region": "España", "tipo": "m3u", "abierto": true, "url": "https://…"}`. `region` pone el título y los colores de la tarjeta.
- **`grupo.txt`**: tus listas privadas, **cifradas**. No se edita a mano: usa el panel, <https://baskettv23.github.io/Boristream/> (código en `docs/`).

El **código de administrador** abre el panel. Cada **persona** tiene su propio código para la app, con sus servidores y su fecha de vencimiento, y solo puede abrir su parte del archivo. Desde el panel también se cambian los colores, el aviso, las categorías (esconder, renombrar y poner arriba) y la versión mínima de la app.

El historial de GitHub conserva versiones viejas de `grupo.txt`, que se abren con el código que tenían. Si un código se filtra, cambia también las claves con tu proveedor.

⚠️ Este repo es público. Nunca pongas en `servidores.json` usuarios, claves ni enlaces que los lleven, y nunca publiques un código.

## Publicar una versión
Cada cambio en `main` compila y publica la APK sola (GitHub Actions). La firma está en un borrador privado de Releases llamado **NO BORRAR: firma de la app**. No lo borres ni lo publiques: sin esa firma Android no deja actualizar.

## Código
`datos/` listas, base de datos y cifrado · `player/` reproductores · `sistema/` ajustes y actualizador · `ui/` pantallas · `pruebas/` recorrido automático en emulador
