package io.github.mzmine.javafx.concurrent.threading;

import io.github.mzmine.javafx.dialogs.DialogLoggerUtil;
import io.github.mzmine.taskcontrol.DelegatedExecution;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.LockSupport;
import javafx.application.Platform;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

class FxThreadTest {

  @Test
  @EnabledIfSystemProperty(named = "glass.platform", matches = "Headless")
  void delegatedDecisionOnJavaFxStopsTheWaitingWorker() {
    final var execution = new DelegatedExecution();
    Assertions.assertThrows(DelegatedExecution.DecisionRequiredException.class, () ->
        execution.call(() -> {
          FxThread.runOnFxThreadAndWait(() -> {
            Assertions.assertTrue(Platform.isFxApplicationThread());
            DialogLoggerUtil.showDialogYesNo("Confirm", "private dialog text");
          }, true);
          return null;
        }));
    Assertions.assertNotNull(execution.stopReason());
    Assertions.assertFalse(execution.stopReason().contains("private dialog text"));
  }

  @Test
  @EnabledIfSystemProperty(named = "glass.platform", matches = "Headless")
  void interruptingDelegatedWorkerCancelsItsQueuedFxAction() throws InterruptedException {
    FxThread.initJavaFx();
    final var fxBlocked = new CountDownLatch(1);
    final var releaseFx = new CountDownLatch(1);
    Platform.runLater(() -> {
      fxBlocked.countDown();
      try {
        releaseFx.await();
      } catch (InterruptedException interrupted) {
        Thread.currentThread().interrupt();
      }
    });
    final var execution = new DelegatedExecution();
    final var outcome = new AtomicReference<Throwable>();
    final var interrupted = new AtomicBoolean();
    final var fxActionStarted = new AtomicBoolean();
    final var worker = new Thread(() -> {
      try {
        execution.call(() -> {
          FxThread.runOnFxThreadAndWait(() -> fxActionStarted.set(true), true);
          return null;
        });
      } catch (RuntimeException exception) {
        outcome.set(exception);
        interrupted.set(Thread.currentThread().isInterrupted());
      }
    });

    try {
      Assertions.assertTrue(fxBlocked.await(5, TimeUnit.SECONDS));
      worker.start();
      final long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
      while (worker.getState() != Thread.State.WAITING && System.nanoTime() < deadline) {
        LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(1));
      }
      Assertions.assertEquals(Thread.State.WAITING, worker.getState());
      worker.interrupt();
      worker.join(5_000);
      Assertions.assertFalse(worker.isAlive());
      Assertions.assertInstanceOf(CancellationException.class, outcome.get());
      Assertions.assertTrue(interrupted.get());
    } finally {
      releaseFx.countDown();
    }

    final var queueDrained = new CountDownLatch(1);
    Platform.runLater(queueDrained::countDown);
    Assertions.assertTrue(queueDrained.await(5, TimeUnit.SECONDS));
    Assertions.assertFalse(fxActionStarted.get());
  }
}
