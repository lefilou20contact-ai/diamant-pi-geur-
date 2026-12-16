# Living Diamond (Fabric, Minecraft 26.3, serveur uniquement)

Quand un joueur mine un minerai de diamant, il prend vie (un Allay qui tient un diamant),
frappe le joueur et le pousse dans un trou de 2 blocs de profondeur entouré de bedrock.
Impossible d'en sortir sans poser de blocs.

## Compilation et installation

Le projet nécessite Java 25 et Gradle 9.8.2 ou une version compatible.

```sh
gradle build
```

Le mod compilé se trouve dans `build/libs/`. Place le fichier `.jar` dans le
dossier `mods/` du serveur Fabric, avec Fabric API.

Le workflow GitHub Actions compile le projet à chaque push ou pull request vers
`main`. Il peut aussi être lancé manuellement depuis l'onglet Actions.

Réglage : `CHANCE` dans `src/main/java/fr/example/livingdiamond/LivingDiamondMod.java` (1.0 = toujours).
