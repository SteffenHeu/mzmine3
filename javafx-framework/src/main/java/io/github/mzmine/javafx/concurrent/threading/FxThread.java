/*
 * Copyright (c) 2004-2026 The mzmine Development Team
 * Permission is hereby granted, free of charge, to any person
 * obtaining a copy of this software and associated documentation
 * files (the "Software"), to deal in the Software without
 * restriction, including without limitation the rights to use,
 * copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the
 * Software is furnished to do so, subject to the following
 * conditions:
 *
 * The above copyright notice and this permission notice shall be
 * included in all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND,
 * EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES
 * OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND
 * NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT
 * HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY,
 * WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING
 * FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR
 * OTHER DEALINGS IN THE SOFTWARE.
 */

package io.github.mzmine.javafx.concurrent.threading;

import io.github.mzmine.gui.DesktopService;
import io.github.mzmine.taskcontrol.DelegatedExecution;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.logging.Level;
import java.util.logging.Logger;
import javafx.application.Platform;
import org.jetbrains.annotations.NotNull;

public class FxThread {

  private static final Logger logger = Logger.getLogger(FxThread.class.getName());
  private static boolean isFxInitialized = false;

  /** Fails fast for synchronous UI methods that require the JavaFX application thread. */
  public static void requireFxThread() {
    if (!Platform.isFxApplicationThread()) {
      throw new IllegalStateException(
          "This operation requires the JavaFX application thread; use FxThread.runLater");
    }
  }

  public static boolean isFxInitialized() {
    return isFxInitialized;
  }

  public static void setIsFxInitialized(boolean state) {
    isFxInitialized = state;
  }

  /**
   * @param r runnable to either run directly or on the JavaFX thread
   */
  public static void runLater(Runnable r) {
    if (DesktopService.isHeadLess() || Platform.isFxApplicationThread()) {
      r.run();
    } else {
      Platform.runLater(r);
    }
  }

  /**
   * Always defers execution to the next JavaFX pulse, even when already on the JavaFX thread. Use
   * this instead of {@link #runLater(Runnable)} whenever the runnable mutates the scene graph
   * (adding/removing children, replacing content) and may be triggered from a callback that itself
   * runs inside a CSS or layout pass. {@link #runLater(Runnable)} executes inline on the JavaFX
   * thread, so such a mutation can happen while {@link javafx.scene.Parent#layout()} is iterating a
   * cached snapshot of its children, which throws an {@link IndexOutOfBoundsException}.
   *
   * @param r runnable to run on the JavaFX thread, never inline
   */
  public static void runOnNextPulse(Runnable r) {
    if (DesktopService.isHeadLess()) {
      // no pulses in headless mode - keep the same semantics as runLater
      r.run();
    } else {
      Platform.runLater(r);
    }
  }

  /**
   * @param r runnable to either run directly or on the JavaFX thread
   */
  public static void runLaterEnsureFxInitialized(Runnable r) {
    if (Platform.isFxApplicationThread()) {
      r.run();
    } else {
      if (!isFxInitialized) {
        initJavaFx();
      }
      Platform.runLater(r);
    }
  }

  /**
   * Simulates Swing's invokeAndWait(). Based on
   * https://news.kynosarges.org/2014/05/01/simulating-platform-runandwait/. By default this method
   * does not enforce execution on the java fx thread in headless mode. If that is required use the
   * overloaded {@link #runOnFxThreadAndWait(Runnable, boolean)} instead.
   */
  public static void runOnFxThreadAndWait(@NotNull Runnable action) {
    runOnFxThreadAndWait(action, false);
  }

  /**
   * @param forceFxThread If true, the action is forced to run on the fx thread, even if in headless
   *                      mode.
   */
  public static void runOnFxThreadAndWait(@NotNull Runnable action, boolean forceFxThread) {
    if (!isFxInitialized) {
      initJavaFx();
    }
    // is headless mode or already runs synchronously on JavaFX thread
    if ((DesktopService.isHeadLess() && !forceFxThread) || Platform.isFxApplicationThread()) {
      action.run();
      return;
    }

    final var execution = DelegatedExecution.current();
    if (execution != null) {
      runDelegatedOnFxThreadAndWait(action, execution);
      return;
    }

    // queue on JavaFX thread and wait for completion
    final var doneLatch = new CountDownLatch(1);
    Platform.runLater(() -> {
      try {
        action.run();
      } finally {
        doneLatch.countDown();
      }
    });

    try {
      doneLatch.await();
    } catch (InterruptedException e) {
      logger.log(Level.WARNING, e.getMessage(), e);
    }
  }

  /**
   * @param action delegated action that needs the JavaFX thread
   * @param execution job scope to preserve across the thread handoff
   */
  private static void runDelegatedOnFxThreadAndWait(final @NotNull Runnable action,
      final @NotNull DelegatedExecution execution) {
    final var pending = new FutureTask<>(() -> execution.call(() -> {
      action.run();
      return null;
    }));
    Platform.runLater(pending);

    try {
      pending.get();
    } catch (InterruptedException interrupted) {
      // decision: skip a queued callback and let an already-running callback unwind on JavaFX.
      pending.cancel(false);
      Thread.currentThread().interrupt();
      throw new CancellationException("Interrupted while waiting for the delegated JavaFX action");
    } catch (ExecutionException failed) {
      switch (failed.getCause()) {
        case RuntimeException exception -> throw exception;
        case Error error -> throw error;
        case null, default -> throw new IllegalStateException(failed);
      }
    }
  }

  /**
   * Initializes the JavaFX toolkit once so JavaFX tasks can run without the standard launcher.
   */
  public static synchronized void initJavaFx() {
    if (isFxInitialized) {
      return;
    }

    try {
      Platform.startup(() -> {
      });
    } catch (IllegalStateException ignored) {
      // decision: if another bootstrap path already started JavaFX, only sync our state flag.
    }

    isFxInitialized = true;
  }
}
