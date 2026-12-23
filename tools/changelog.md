## Chaos Gravestone 1.3.0 para Minecraft 1.20.1

Autor: **Goddark83**.

### Nuevo

- **Experiencia en la lápida.** Se guarda el 100 % al morir y se devuelve al abrirla. Se ajusta en `config/chaosgravestone.json` con `storeExperience` y `experiencePercent`.
- **Mods de accesorios.** Lo que llevas puesto va a la lápida y vuelve a su misma ranura. Todos son opcionales:
  - **Fabric:** Trinkets, Accessories y Traveler's Backpack.
  - **NeoForge:** Curios, Accessories, Traveler's Backpack y Cosmetic Armor Reworked.
  - **Forge:** Curios, Accessories, Ohmega, Traveler's Backpack y Cosmetic Armor Reworked.
- Nuevo icono del mod.

### Correcciones

- Los objetos ya no se descolocan al abrir la lápida.
- No se pierden objetos al morir en lava ni si falla la colocación de la lápida.
- Si otro mod cancela la muerte, el jugador conserva su inventario.

Requiere Java 17. Instalar en cliente y servidor. Fabric requiere Fabric API.
