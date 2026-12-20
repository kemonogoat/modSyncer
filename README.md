# modSyncer

Mod para **NeoForge 1.21.1** que sincroniza mods y resourcepacks entre un servidor y sus jugadores.

- **En el servidor:** sirve, por el **mismo puerto del juego**, la lista de mods y resourcepacks que necesitan los clientes. Funciona igual con playit.gg, ZeroTier, Tailscale o puertos abiertos.
- **En el cliente:** al pulsar «Unirse», antes de conectar:
  - Pide la lista y descarga los mods **obligatorios** que te faltan o están en otra versión.
  - Te deja **elegir los opcionales**: mods solo de cliente (minimapas, shaders, cosméticos) y resourcepacks. Lo que rechaces no se vuelve a preguntar en ese servidor.
  - Descarga primero de la fuente original (Modrinth o CurseForge), y si no puede, del servidor. Cada archivo se comprueba con SHA-1.
  - Los resourcepacks se aplican sin reiniciar. Si llegan mods nuevos, ofrece **reiniciar Minecraft**: se relanza con los mismos argumentos y vuelve a entrar al servidor solo.
- Si el servidor no tiene modSyncer, conecta normal.

La lista la escribe [mc-server-tool](https://github.com/kemonogoat/mc-server-tool) en `modsyncer/manifest.txt`. Sin ese archivo, el servidor ofrece los `.jar` activos de `mods/`.

## Compilar

```sh
./gradlew build
```

El jar queda en `build/libs/`.
