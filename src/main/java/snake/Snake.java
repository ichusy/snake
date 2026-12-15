package snake;

import com.googlecode.lanterna.SGR;
import com.googlecode.lanterna.TerminalSize;
import com.googlecode.lanterna.TextCharacter;
import com.googlecode.lanterna.TextColor;
import com.googlecode.lanterna.graphics.TextGraphics;
import com.googlecode.lanterna.input.KeyStroke;
import com.googlecode.lanterna.input.KeyType;
import com.googlecode.lanterna.screen.Screen;
import com.googlecode.lanterna.terminal.DefaultTerminalFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Random;

/**
 * Snake dans le terminal, avec Lanterna.
 *
 * Commandes : flèches, ZQSD ou WASD pour bouger
 *             P ou Espace : pause   |   R : rejouer   |   Échap : quitter
 */
public class Snake {

    // ---- Réglages du jeu -------------------------------------------------
    private static final int WIDTH = 20;           // largeur du plateau (en cases)
    private static final int HEIGHT = 20;          // hauteur du plateau (en cases)
    private static final int START_DELAY_MS = 150; // vitesse de départ
    private static final int MIN_DELAY_MS = 60;    // vitesse maximale
    private static final Path HIGHSCORE_FILE =
            Path.of(System.getProperty("user.home"), ".snake_highscore");

    // Chaque case du plateau fait 2 caractères de large pour paraître carrée.
    private static final int CELL_W = 2;
    private static final int OFFSET_X = 2;
    private static final int OFFSET_Y = 2;

    // ---- Directions ------------------------------------------------------
    private enum Dir {
        UP(0, -1), DOWN(0, 1), LEFT(-1, 0), RIGHT(1, 0);
        final int dx, dy;
        Dir(int dx, int dy) { this.dx = dx; this.dy = dy; }
        boolean isOpposite(Dir o) { return dx == -o.dx && dy == -o.dy; }
    }

    private record Point(int x, int y) {}

    // ---- État de la partie -----------------------------------------------
    private final Deque<Point> body = new ArrayDeque<>(); // tête = premier élément
    private final Deque<Dir> pendingDirs = new ArrayDeque<>();
    private final Random random = new Random();
    private Dir dir;
    private Point food;
    private int score;
    private int highscore;
    private boolean gameOver;
    private boolean paused;
    private boolean running = true;

    private final Screen screen;

    public Snake(Screen screen) {
        this.screen = screen;
        this.highscore = loadHighscore();
        reset();
    }

    private void reset() {
        body.clear();
        pendingDirs.clear();
        int cx = WIDTH / 2, cy = HEIGHT / 2;
        body.addFirst(new Point(cx - 2, cy));
        body.addFirst(new Point(cx - 1, cy));
        body.addFirst(new Point(cx, cy));
        dir = Dir.RIGHT;
        score = 0;
        gameOver = false;
        paused = false;
        spawnFood();
    }

    private void spawnFood() {
        Point p;
        do {
            p = new Point(random.nextInt(WIDTH), random.nextInt(HEIGHT));
        } while (body.contains(p));
        food = p;
    }

    // ---- Boucle principale -----------------------------------------------
    public void run() throws IOException, InterruptedException {
        while (running) {
            long start = System.currentTimeMillis();

            handleInput();
            if (!gameOver && !paused) {
                step();
            }
            draw();

            // Le jeu accélère à mesure que le score augmente
            int delay = Math.max(MIN_DELAY_MS, START_DELAY_MS - score * 3);
            long elapsed = System.currentTimeMillis() - start;
            if (elapsed < delay) Thread.sleep(delay - elapsed);
        }
    }

    private void handleInput() throws IOException {
        KeyStroke key;
        while ((key = screen.pollInput()) != null) {
            KeyType type = key.getKeyType();

            if (type == KeyType.Escape || type == KeyType.EOF) {
                running = false;
                return;
            }

            Dir d = switch (type) {
                case ArrowUp -> Dir.UP;
                case ArrowDown -> Dir.DOWN;
                case ArrowLeft -> Dir.LEFT;
                case ArrowRight -> Dir.RIGHT;
                default -> null;
            };

            if (type == KeyType.Character) {
                char c = Character.toLowerCase(key.getCharacter());
                switch (c) {
                    case 'z', 'w' -> d = Dir.UP;
                    case 's' -> d = Dir.DOWN;
                    case 'q', 'a' -> d = Dir.LEFT;
                    case 'd' -> d = Dir.RIGHT;
                    case 'p', ' ' -> { if (!gameOver) paused = !paused; }
                    case 'r' -> { if (gameOver) reset(); }
                    default -> { }
                }
            }

            if (d != null && !paused && !gameOver) queueDirection(d);
        }
    }

    /**
     * On garde les changements de direction dans une petite file :
     * si le joueur tape "haut" puis "gauche" très vite, les deux sont pris en compte
     * sur deux tours, et on empêche le demi-tour sur soi-même.
     */
    private void queueDirection(Dir d) {
        Dir last = pendingDirs.isEmpty() ? dir : pendingDirs.peekLast();
        if (d != last && !d.isOpposite(last) && pendingDirs.size() < 2) {
            pendingDirs.addLast(d);
        }
    }

    private void step() {
        if (!pendingDirs.isEmpty()) dir = pendingDirs.pollFirst();

        Point head = body.peekFirst();
        Point next = new Point(head.x() + dir.dx, head.y() + dir.dy);

        // Collision avec un mur
        if (next.x() < 0 || next.x() >= WIDTH || next.y() < 0 || next.y() >= HEIGHT) {
            endGame();
            return;
        }

        boolean eats = next.equals(food);
        // Si on ne mange pas, la queue avance : on peut donc entrer dans sa case actuelle.
        if (!eats) body.removeLast();

        if (body.contains(next)) {
            endGame();
            return;
        }

        body.addFirst(next);

        if (eats) {
            score++;
            if (body.size() == WIDTH * HEIGHT) { endGame(); return; } // plateau rempli : victoire !
            spawnFood();
        }
    }

    private void endGame() {
        gameOver = true;
        if (score > highscore) {
            highscore = score;
            saveHighscore(highscore);
        }
    }

    // ---- Affichage -------------------------------------------------------
    private void draw() throws IOException {
        TerminalSize resized = screen.doResizeIfNecessary();
        if (resized != null) screen.clear();

        TextGraphics g = screen.newTextGraphics();
        g.setBackgroundColor(TextColor.ANSI.DEFAULT);
        g.fill(' ');

        int boardW = WIDTH * CELL_W;

        // Titre et score
        g.setForegroundColor(TextColor.ANSI.GREEN_BRIGHT);
        g.enableModifiers(SGR.BOLD);
        g.putString(OFFSET_X, 0, "S N A K E");
        g.disableModifiers(SGR.BOLD);
        g.setForegroundColor(TextColor.ANSI.WHITE);
        String scoreTxt = "Score: " + score + "   Record: " + highscore;
        g.putString(OFFSET_X + boardW + 2 - scoreTxt.length(), 0, scoreTxt);

        // Bordure
        g.setForegroundColor(TextColor.ANSI.BLUE_BRIGHT);
        int left = OFFSET_X - 1, right = OFFSET_X + boardW;
        int top = OFFSET_Y - 1, bottom = OFFSET_Y + HEIGHT;
        for (int x = left + 1; x < right; x++) {
            g.setCharacter(x, top, '─');
            g.setCharacter(x, bottom, '─');
        }
        for (int y = top + 1; y < bottom; y++) {
            g.setCharacter(left, y, '│');
            g.setCharacter(right, y, '│');
        }
        g.setCharacter(left, top, '┌');
        g.setCharacter(right, top, '┐');
        g.setCharacter(left, bottom, '└');
        g.setCharacter(right, bottom, '┘');

        // Nourriture
        drawCell(food, TextColor.ANSI.RED_BRIGHT);

        // Serpent (la tête d'une couleur plus vive)
        boolean first = true;
        for (Point p : body) {
            drawCell(p, first ? TextColor.ANSI.YELLOW_BRIGHT : TextColor.ANSI.GREEN);
            first = false;
        }

        // Aide en bas
        g.setBackgroundColor(TextColor.ANSI.DEFAULT);
        g.setForegroundColor(TextColor.ANSI.WHITE);
        g.putString(OFFSET_X, bottom + 1, "Flèches/ZQSD : bouger   P : pause   Échap : quitter");

        // Messages au centre
        if (paused) {
            centered(g, OFFSET_Y + HEIGHT / 2, " PAUSE ", TextColor.ANSI.YELLOW_BRIGHT);
        } else if (gameOver) {
            centered(g, OFFSET_Y + HEIGHT / 2 - 1, " GAME OVER ", TextColor.ANSI.RED_BRIGHT);
            centered(g, OFFSET_Y + HEIGHT / 2 + 1, " R pour rejouer ", TextColor.ANSI.WHITE);
        }

        screen.refresh();
    }

    private void drawCell(Point p, TextColor color) {
        int sx = OFFSET_X + p.x() * CELL_W;
        int sy = OFFSET_Y + p.y();
        TextCharacter block = TextCharacter.fromCharacter(' ')[0]
                .withBackgroundColor(color);
        for (int i = 0; i < CELL_W; i++) screen.setCharacter(sx + i, sy, block);
    }

    private void centered(TextGraphics g, int y, String text, TextColor color) {
        int x = OFFSET_X + (WIDTH * CELL_W - text.length()) / 2;
        g.setForegroundColor(TextColor.ANSI.BLACK);
        g.setBackgroundColor(color);
        g.putString(x, y, text);
        g.setBackgroundColor(TextColor.ANSI.DEFAULT);
    }

    // ---- Meilleur score (sauvegardé dans ~/.snake_highscore) --------------
    private static int loadHighscore() {
        try {
            return Integer.parseInt(Files.readString(HIGHSCORE_FILE).trim());
        } catch (Exception e) {
            return 0;
        }
    }

    private static void saveHighscore(int value) {
        try {
            Files.writeString(HIGHSCORE_FILE, Integer.toString(value));
        } catch (IOException ignored) {
            // pas grave si on ne peut pas sauvegarder
        }
    }

    // ---- Point d'entrée --------------------------------------------------
    public static void main(String[] args) throws Exception {
        DefaultTerminalFactory factory = new DefaultTerminalFactory()
                .setInitialTerminalSize(new TerminalSize(WIDTH * CELL_W + 6, HEIGHT + 5))
                .setTerminalEmulatorTitle("Snake");

        Screen screen = factory.createScreen();
        try {
            screen.startScreen();
            screen.setCursorPosition(null); // cache le curseur
            new Snake(screen).run();
        } finally {
            screen.stopScreen(); // remet le terminal dans son état normal
        }
        System.exit(0);
    }
}
