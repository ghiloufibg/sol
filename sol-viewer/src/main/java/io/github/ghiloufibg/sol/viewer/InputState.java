package io.github.ghiloufibg.sol.viewer;

import java.util.BitSet;

/** Keys and mouse movements, written by the event thread and read by the rendering thread. */
public final class InputState {

  private final BitSet down = new BitSet();
  private final BitSet pressed = new BitSet();
  private int mouseX;
  private int mouseY;

  /** What happened since the previous snapshot. */
  public synchronized Snapshot take() {
    final Snapshot snapshot =
        new Snapshot((BitSet) down.clone(), (BitSet) pressed.clone(), mouseX, mouseY);
    pressed.clear();
    mouseX = 0;
    mouseY = 0;
    return snapshot;
  }

  public synchronized void press(final int keyCode) {
    // Holding a key makes the system repeat this event.
    if (!down.get(keyCode)) {
      down.set(keyCode);
      pressed.set(keyCode);
    }
  }

  public synchronized void release(final int keyCode) {
    down.clear(keyCode);
  }

  public synchronized void releaseAll() {
    down.clear();
  }

  public synchronized void moveMouse(final int dx, final int dy) {
    mouseX += dx;
    mouseY += dy;
  }

  /**
   * @param down keys currently held
   * @param pressed keys pressed since the previous snapshot, even if already released
   */
  public record Snapshot(BitSet down, BitSet pressed, int mouseX, int mouseY) {

    public static final Snapshot NONE = new Snapshot(new BitSet(), new BitSet(), 0, 0);

    public boolean isDown(final int... keyCodes) {
      for (final int keyCode : keyCodes) {
        if (down.get(keyCode)) {
          return true;
        }
      }
      return false;
    }

    public boolean wasPressed(final int keyCode) {
      return pressed.get(keyCode);
    }

    /** 1 when only the positive keys are held, −1 when only the negative ones are, else 0. */
    public int axis(final int[] negative, final int[] positive) {
      return (isDown(positive) ? 1 : 0) - (isDown(negative) ? 1 : 0);
    }
  }
}
