# Living Diamond (Fabric, Minecraft 26.3, serveur uniquement)

Quand un joueur mine un minerai de diamant, il prend vie (un Allay qui tient un diamant),
frappe le joueur et le pousse dans un trou de 2 blocs de profondeur entouré de bedrock.
Impossible d'en sortir sans poser de blocs.

## Utilisation
1. Génère un projet sur https://fabricmc.net/develop (Minecraft 26.3).
2. Copie `src/main/java/...` et `src/main/resources/fabric.mod.json` dans le projet.
3. `./gradlew build`, puis mets le `.jar` de `build/libs` dans `mods/` du serveur avec Fabric API.

Réglage : `CHANCE` dans `LivingDiamondMod.java` (1.0 = toujours).
