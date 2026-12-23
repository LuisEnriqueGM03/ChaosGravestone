# Validación de Chaos Gravestone 1.3.0 para Minecraft 26.3

Autor: **Goddark83**. Java **25**.

## Cargadores

- Fabric Loader 0.19.5 y Fabric API 0.170.0+26.3.
- NeoForge 26.3.0.119 (mínimo admitido: 26.3.0.76).
- Forge 66.0.10.

Las ramas `fabric-26.3`, `neoforge-26.3` y `forge-26.3` seleccionan su cargador mediante `default_loader`. Los metadatos se limitan a Minecraft 26.3 exacta.

## Pruebas

Las autopruebas crean una partida desechable por cargador y comprueban:

- Captura de inventario, armadura y mano secundaria; respeto de keepInventory.
- Guardado y carga de los componentes de objetos y restauración a las ranuras originales sin duplicados.
- Serialización de las brújulas pendientes de entrega.
- Rechazo de un destino obstruido y de una tumba cuyo UUID no coincide.
- Rotura por el dueño con contenido al suelo y eliminación de la brújula.
- Receta de ender vinculada, rechazo de un patrón incorrecto y teletransporte a un destino seguro.
- Capturas del texto de las lápidas, brújulas, variantes y partículas.

Los JAR se inspeccionan para comprobar autor, versión, Java 25, metadata, receta, servicios de plataforma y definiciones de brújula. Al no estar ofuscado Minecraft 26.3, no requieren refmap de obfuscación.
- Experiencia: la lápida guarda el 100 % por defecto y la devuelve una sola vez.
- Mods de accesorios (`-Pcompat=...`): objetos equipados en las ranuras de cada mod, muerte, contenido de la lápida, devolución a la misma ranura y ausencia de duplicados o pérdidas.

## Alcance

Las pruebas de juego usan un servidor integrado. No se ha realizado una sesión multijugador con dos jugadores. Las integraciones de accesorios se prueban con un solo jugador; Sophisticated Backpacks solo se carga junto al mod, sin una muerte con la mochila equipada.

## Repetir

```bash
./gradlew -Ploader=all build
./gradlew -Ploader=fabric :fabric:runSelftest
./gradlew -Ploader=neoforge :neoforge:runSelftest
./gradlew -Ploader=forge :forge:runClient -Pselftest
python tools/upload-releases.py --validate
```
