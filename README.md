# Snake (Java + Lanterna)

## Lancer le jeu

Il faut Java 17+ et Maven.

```bash
cd snake
mvn package
java -jar target/snake.jar
```

Lance-le depuis un vrai terminal (Terminal macOS, iTerm, terminal Linux, Windows Terminal).
Si tu le lances depuis un IDE ou une console qui ne gère pas le mode « terminal brut »,
Lanterna ouvre automatiquement sa propre petite fenêtre : c'est normal.

## Commandes

| Touche | Action |
|---|---|
| Flèches, ZQSD ou WASD | Bouger |
| P ou Espace | Pause |
| R | Rejouer après un game over |
| Échap | Quitter |

Le record est sauvegardé dans `~/.snake_highscore`.

## Idées pour aller plus loin

- Changer `WIDTH`, `HEIGHT` ou `START_DELAY_MS` en haut de `Snake.java`
- Ajouter des obstacles au milieu du plateau
- Faire traverser les murs (le serpent réapparaît de l'autre côté)
- Ajouter un bonus qui apparaît quelques secondes et rapporte plus de points
- Un mode 2 joueurs (flèches contre ZQSD)
