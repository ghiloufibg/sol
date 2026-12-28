package io.github.ghiloufibg.sol.viewer;

import io.github.ghiloufibg.sol.core.PackedImage;
import io.github.ghiloufibg.sol.core.SolRenderException;
import java.awt.AWTException;
import java.awt.Canvas;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.EventQueue;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Robot;
import java.awt.Toolkit;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferStrategy;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.lang.reflect.InvocationTargetException;
import java.util.function.Consumer;
import javax.swing.JFrame;
import javax.swing.WindowConstants;

/**
 * A window showing images drawn by software, and collecting keyboard and mouse input.
 *
 * <p>Pixels are written straight into the array behind a {@link BufferedImage}. The frame loop runs
 * in the thread calling {@link #run}, not in the event thread.
 */
public final class RenderWindow {

  private static final int BUFFERS = 2;

  private final InputState input = new InputState();
  private final BufferedImage screen;
  private final PackedImage image;
  private final Canvas canvas;
  private final JFrame frame;
  private final Robot robot;

  private volatile boolean open = true;
  private volatile boolean captured;
  private Point lastMouse;

  /**
   * @param zoom size of an image pixel, in screen pixels
   */
  public RenderWindow(final String title, final int width, final int height, final int zoom) {
    this.screen = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
    final int[] pixels = ((DataBufferInt) screen.getRaster().getDataBuffer()).getData();
    this.image = new PackedImage(width, height, pixels);
    this.canvas = new Canvas();
    this.frame = new JFrame(title);
    this.robot = createRobot();
    try {
      EventQueue.invokeAndWait(() -> show(width * zoom, height * zoom));
    } catch (final InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new SolRenderException("Interrupted while opening the window", e);
    } catch (final InvocationTargetException e) {
      throw new SolRenderException("Cannot open the window", e);
    }
  }

  private static Robot createRobot() {
    try {
      return new Robot();
    } catch (final AWTException e) {
      throw new SolRenderException("This display does not allow controlling the mouse", e);
    }
  }

  private void show(final int width, final int height) {
    canvas.setPreferredSize(new Dimension(width, height));
    canvas.setBackground(Color.BLACK);
    canvas.setIgnoreRepaint(true);
    // Keeps Tab available as an ordinary key.
    canvas.setFocusTraversalKeysEnabled(false);
    listen();
    frame.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
    frame.add(canvas);
    frame.pack();
    frame.setLocationRelativeTo(null);
    frame.setVisible(true);
    canvas.createBufferStrategy(BUFFERS);
    canvas.requestFocusInWindow();
  }

  private void listen() {
    frame.addWindowListener(
        new WindowAdapter() {
          @Override
          public void windowClosing(final WindowEvent event) {
            close();
          }
        });
    canvas.addKeyListener(
        new KeyAdapter() {
          @Override
          public void keyPressed(final KeyEvent event) {
            input.press(event.getKeyCode());
          }

          @Override
          public void keyReleased(final KeyEvent event) {
            input.release(event.getKeyCode());
          }
        });
    canvas.addFocusListener(
        new FocusAdapter() {
          @Override
          public void focusLost(final FocusEvent event) {
            // Key releases go to another window from now on.
            input.releaseAll();
            capture(false);
          }
        });
    final MouseAdapter mouse = new Mouse();
    canvas.addMouseListener(mouse);
    canvas.addMouseMotionListener(mouse);
  }

  /** Hides the pointer and lets it turn without limit, or gives it back. */
  public void capture(final boolean capture) {
    captured = capture;
    EventQueue.invokeLater(
        () -> {
          canvas.setCursor(capture ? invisibleCursor() : null);
          lastMouse = null;
          if (capture) {
            center();
          }
        });
  }

  public boolean isCaptured() {
    return captured;
  }

  private static java.awt.Cursor invisibleCursor() {
    final BufferedImage empty = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
    return Toolkit.getDefaultToolkit().createCustomCursor(empty, new Point(), "invisible");
  }

  private void center() {
    if (canvas.isShowing()) {
      final Point origin = canvas.getLocationOnScreen();
      robot.mouseMove(origin.x + canvas.getWidth() / 2, origin.y + canvas.getHeight() / 2);
    }
  }

  public void close() {
    open = false;
  }

  /** Repeats a frame until the window is closed. */
  public void run(final FrameHandler handler) {
    final FrameStatistics statistics = new FrameStatistics(120);
    long previous = System.nanoTime();
    try {
      while (open) {
        final long now = System.nanoTime();
        statistics.add(now - previous);
        final Consumer<Graphics2D> overlay =
            handler.frame(input.take(), (now - previous) / 1e9f, image, statistics);
        previous = now;
        present(overlay);
      }
    } finally {
      frame.dispose();
    }
  }

  private void present(final Consumer<Graphics2D> overlay) {
    final BufferStrategy strategy = canvas.getBufferStrategy();
    do {
      final Graphics2D graphics = (Graphics2D) strategy.getDrawGraphics();
      try {
        graphics.drawImage(screen, 0, 0, canvas.getWidth(), canvas.getHeight(), null);
        overlay.accept(graphics);
      } finally {
        graphics.dispose();
      }
    } while (strategy.contentsRestored());
    strategy.show();
    Toolkit.getDefaultToolkit().sync();
  }

  /** Draws one frame. */
  @FunctionalInterface
  public interface FrameHandler {

    /**
     * @param seconds duration of the previous frame
     * @param target image to fill
     * @return draws on top of the image, in screen pixels
     */
    Consumer<Graphics2D> frame(
        InputState.Snapshot input, float seconds, PackedImage target, FrameStatistics statistics);
  }

  /** Turns pointer positions into movements: while captured, or while a button is held. */
  private final class Mouse extends MouseAdapter {

    @Override
    public void mousePressed(final MouseEvent event) {
      lastMouse = event.getPoint();
      canvas.requestFocusInWindow();
    }

    @Override
    public void mouseDragged(final MouseEvent event) {
      move(event.getPoint());
    }

    @Override
    public void mouseMoved(final MouseEvent event) {
      if (captured) {
        move(event.getPoint());
      }
    }

    private void move(final Point position) {
      final Point middle = new Point(canvas.getWidth() / 2, canvas.getHeight() / 2);
      if (lastMouse != null) {
        input.moveMouse(position.x - lastMouse.x, position.y - lastMouse.y);
      }
      lastMouse = position;
      if (captured && position.distance(middle) > Math.min(middle.x, middle.y) / 2.0) {
        // The jump back produces an event of its own, which must not count as a movement.
        lastMouse = middle;
        center();
      }
    }
  }
}
