# Living Diamond (Paper, Minecraft 26.3)

Quand un joueur mine un minerai de diamant, il prend vie (un Allay qui tient un diamant),
frappe le joueur et le pousse dans un trou de 2 blocs de profondeur entouré de bedrock.
Impossible d'en sortir sans poser de blocs.

## Compilation et installation

Le projet nécessite Java 25 et Gradle 9.8.2 ou une version compatible.

```sh
./gradlew build
```

Le plugin compilé se trouve dans `build/libs/`. Place le fichier `.jar` dans le
dossier `plugins/` d'un serveur Paper 26.3.

Le workflow GitHub Actions compile le projet à chaque push ou pull request vers
`main`. Il peut aussi être lancé manuellement depuis l'onglet Actions.

Réglage : `chance` dans `plugins/LivingDiamond/config.yml` (1.0 = toujours).
