package io.github.ghiloufibg.sol.game;

import io.github.ghiloufibg.sol.core.PackedImage;
import io.github.ghiloufibg.sol.core.SolLogging;
import io.github.ghiloufibg.sol.core.WorkerPool;
import io.github.ghiloufibg.sol.math.Vec3;
import io.github.ghiloufibg.sol.viewer.FrameStatistics;
import io.github.ghiloufibg.sol.viewer.InputState;
import io.github.ghiloufibg.sol.viewer.RenderWindow;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.event.KeyEvent;
import java.util.List;
import java.util.function.Consumer;

/**
 * Find all the gems of the maze as fast as possible.
 *
 * <p>{@code SolGame --demo} plays by itself, and {@code SolGame --measure} does so without a window
 * and prints how long frames take.
 */
public final class SolGame {

  private static final int WIDTH = 640;
  private static final int HEIGHT = 480;
  private static final int ZOOM = 2;
  private static final int[] FORWARD = {KeyEvent.VK_W, KeyEvent.VK_Z, KeyEvent.VK_UP};
  private static final int[] BACKWARD = {KeyEvent.VK_S, KeyEvent.VK_DOWN};
  private static final int[] LEFT = {KeyEvent.VK_A, KeyEvent.VK_Q, KeyEvent.VK_LEFT};
  private static final int[] RIGHT = {KeyEvent.VK_D, KeyEvent.VK_RIGHT};
  private static final int WARM_UP_GAMES = 2;
  private static final float STEP = 1 / 60f;

  private final Level level;
  private final GameView view;
  private final boolean demo;
  private GameSession session;
  private Autopilot autopilot;

  private SolGame(final WorkerPool pool, final boolean demo) {
    this.level = Level.load();
    this.view = new GameView(level, pool);
    this.demo = demo;
    restart();
  }

  public static void main(final String... arguments) {
    SolLogging.configure(false);
    final String mode = arguments.length == 0 ? "" : arguments[0];
    if (arguments.length > 1 || !List.of("", "--demo", "--measure").contains(mode)) {
      System.err.println("Usage: game [--demo | --measure]");
      System.exit(2);
    }
    try (WorkerPool pool = WorkerPool.ofAllProcessors()) {
      final SolGame game = new SolGame(pool, !mode.isEmpty());
      if (mode.equals("--measure")) {
        System.out.println(game.measure());
      } else {
        game.play();
      }
    }
  }

  private void restart() {
    session = new GameSession(level);
    autopilot = new Autopilot(session);
  }

  private void play() {
    final RenderWindow window = new RenderWindow("Sól", WIDTH, HEIGHT, ZOOM);
    window.capture(!demo);
    window.run(
        (input, seconds, target, statistics) -> {
          if (input.wasPressed(KeyEvent.VK_ESCAPE)) {
            window.close();
          }
          if (input.wasPressed(KeyEvent.VK_M)) {
            window.capture(!window.isCaptured());
          }
          return frame(input, seconds, target, statistics);
        });
  }

  private Consumer<Graphics2D> frame(
      final InputState.Snapshot input,
      final float seconds,
      final PackedImage target,
      final FrameStatistics statistics) {
    if (input.wasPressed(KeyEvent.VK_R)) {
      restart();
    }
    if (demo) {
      if (!session.isWon()) {
        autopilot.step(seconds);
      }
    } else {
      final Vec3 direction = new Vec3(input.axis(LEFT, RIGHT), 0, input.axis(FORWARD, BACKWARD));
      session.update(
          session.look().turn(input.mouseX(), input.mouseY()),
          direction,
          input.isDown(KeyEvent.VK_SHIFT),
          seconds);
    }
    view.render(session, target);
    return graphics -> drawOverlay(graphics, statistics);
  }

  private void drawOverlay(final Graphics2D graphics, final FrameStatistics statistics) {
    final int width = WIDTH * ZOOM;
    graphics.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 14));
    text(graphics, statistics.summary(), 12, 22);
    text(
        graphics,
        "WASD/arrows: move  Shift: run  M: mouse  R: restart  Esc: quit",
        12,
        HEIGHT * ZOOM - 14);
    graphics.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 26));
    final String gems = "Gems %d/%d".formatted(session.collectedCount(), level.gems().size());
    text(graphics, gems + "   " + session.clock(), width - 260, 36);
    if (session.isWon()) {
      graphics.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 48));
      final String message = "All gems found in " + session.clock();
      final int length = graphics.getFontMetrics().stringWidth(message);
      text(graphics, message, (width - length) / 2, HEIGHT * ZOOM / 2 - 40);
    }
  }

  private static void text(final Graphics2D graphics, final String text, final int x, final int y) {
    graphics.setColor(new Color(0, 0, 0, 160));
    graphics.drawString(text, x + 2, y + 2);
    graphics.setColor(Color.WHITE);
    graphics.drawString(text, x, y);
  }

  /** Plays whole games at a fixed pace, drawing every frame, and times the last one. */
  private String measure() {
    final PackedImage image = new PackedImage(WIDTH, HEIGHT);
    FrameStatistics statistics = new FrameStatistics(1);
    for (int game = 0; game <= WARM_UP_GAMES; game++) {
      restart();
      statistics = new FrameStatistics(100_000);
      while (!session.isWon() && autopilot.step(STEP)) {
        final long start = System.nanoTime();
        view.render(session, image);
        statistics.add(System.nanoTime() - start);
      }
    }
    return "%dx%d, %d threads: median %.1f ms, 99th percentile %.1f ms, %.0f fps on average"
        .formatted(
            WIDTH,
            HEIGHT,
            Runtime.getRuntime().availableProcessors(),
            statistics.percentileMilliseconds(0.5),
            statistics.percentileMilliseconds(0.99),
            statistics.framesPerSecond());
  }
}
