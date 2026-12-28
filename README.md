# Boristream

App de IPTV para Android, tablet y Google TV. Funciona con cuentas Xtream y enlaces M3U que pone cada persona. **No incluye canales ni listas**: usa solo contenido que tengas derecho a ver.

**Instalar:** baja `Boristream.apk` de [Releases](../../releases/latest).

## Qué hace
- TV en vivo, películas y series, con búsqueda por nombre
- Varios servidores a la vez: pantalla para elegir, búsqueda en todos y cambio de servidor sin salir del canal
- Favoritos (mantén presionada una tarjeta), seguir viendo y siguiente episodio automático
- Control parental con PIN: esconde las categorías de adultos y las que elijas
- ExoPlayer (Media3) con VLC de respaldo automático
- Avisa cuando hay una versión nueva y comprueba la descarga antes de instalar

## Cambiar la lista de servidores
Edita `servidores.json`. La app lo lee al añadir una cuenta:

```json
{
  "servidores": [
    { "nombre": "Mi servidor", "tipo": "xtream", "url": "http://servidor.com:8080" }
  ]
}
```

⚠️ Este repo es público. **Nunca pongas aquí usuarios, claves ni enlaces M3U que los lleven dentro.**

## Publicar una versión
Cada cambio en `main` compila y publica la APK sola (GitHub Actions). La firma está en un borrador privado de Releases llamado **NO BORRAR: firma de la app**. No lo borres ni lo publiques: sin esa firma Android no deja actualizar.

## Código
`datos/` listas, base de datos y cifrado · `player/` reproductores · `sistema/` ajustes y actualizador · `ui/` pantallas · `pruebas/` recorrido automático en emulador
