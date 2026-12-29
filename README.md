# Boristream

App de IPTV para Android, tablet y Google TV. Funciona con cuentas Xtream y enlaces M3U que pone cada persona. Usa solo contenido que tengas derecho a ver.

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

- **`servidores.json`**: listas abiertas, sin cuenta (ahora está vacío). Ejemplo: `{"nombre": "Servidor 1", "region": "España", "tipo": "m3u", "abierto": true, "url": "https://…"}`. `region` pone el título y los colores de la tarjeta.
- **`grupo.txt`**: tus listas privadas, **cifradas**. En la app: Ajustes → *Compartir mis listas con el grupo* → copia el texto → pégalo aquí. Cada persona escribe el código una sola vez.

⚠️ Este repo es público. Nunca pongas en `servidores.json` usuarios, claves ni enlaces que los lleven, y nunca publiques el código del grupo.

## Publicar una versión
Cada cambio en `main` compila y publica la APK sola (GitHub Actions). La firma está en un borrador privado de Releases llamado **NO BORRAR: firma de la app**. No lo borres ni lo publiques: sin esa firma Android no deja actualizar.

## Código
`datos/` listas, base de datos y cifrado · `player/` reproductores · `sistema/` ajustes y actualizador · `ui/` pantallas · `pruebas/` recorrido automático en emulador
