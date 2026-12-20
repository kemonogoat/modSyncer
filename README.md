# modSyncer

Sincroniza mods y resourcepacks entre un servidor de Minecraft y sus jugadores. Es **un solo jar** para Forge, NeoForge, Fabric y Quilt, de 1.7.10 a las versiones más recientes: 1.7.10, 1.12.2, 1.14.4, 1.16.5, 1.19.2, 1.20.1, 1.21.x…

## Cómo funciona

- **En el servidor:** sirve, por el **mismo puerto del juego**, la lista de mods y resourcepacks que necesitan los clientes. Funciona igual con playit.gg, ZeroTier, Tailscale o puertos abiertos.
- **En el cliente:** al abrir el juego, revisa los servidores de tu lista de Multijugador que tienen modSyncer. Si a alguno le falta algo, abre una ventana:
  - Los mods **obligatorios** se descargan siempre.
  - Los **opcionales** (minimapas, shaders, cosméticos, resourcepacks) los eliges tú; lo que rechaces no se vuelve a preguntar.
  - Si llegan mods nuevos, ofrece **reiniciar Minecraft** (Java 9 o más) o cerrarlo.
- **En NeoForge 1.21 / 1.21.1**, además, la sincronización ocurre al pulsar «Unirse». Los resourcepacks se aplican sin reiniciar y, tras reiniciar, vuelve a entrar al servidor solo.
- **Descargas:** primero de la fuente original (Modrinth o CurseForge) y, si no puede, del servidor. Cada archivo se comprueba con SHA-1 y las versiones viejas del mismo mod se borran.

Si el servidor no tiene modSyncer, no pasa nada: se conecta normal.

La lista la escribe [mc-server-tool](https://github.com/kemonogoat/mc-server-tool) en `modsyncer/manifest.txt`. Sin ese archivo, el servidor ofrece los `.jar` activos de `mods/`.

## Por qué funciona en todas las versiones

- **Servidor:** no usa clases de Minecraft. Busca el socket por reflexión (por tipos, no por nombres) y añade un handler de netty que atiende las peticiones `MSYN` y deja pasar todo lo demás.
- **Cliente:** el jar trae los metadatos de cada loader (`mods.toml`, `neoforge.mods.toml`, `fabric.mod.json`, `mcmod.info`) y está compilado en bytecode Java 8. La ventana corre en un proceso Java aparte.

## Compilar

```sh
./gradlew build
```

El jar queda en `build/libs/modsyncer-<versión>.jar`.
