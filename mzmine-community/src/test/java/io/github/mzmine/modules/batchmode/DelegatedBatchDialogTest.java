package io.github.mzmine.modules.batchmode;

import io.github.mzmine.gui.DesktopService;
import io.github.mzmine.javafx.concurrent.threading.FxThread;
import io.github.mzmine.javafx.dialogs.DialogLoggerUtil;
import io.github.mzmine.modules.MZmineProcessingModule;
import io.github.mzmine.modules.impl.MZmineProcessingStepImpl;
import io.github.mzmine.parameters.impl.SimpleParameterSet;
import io.github.mzmine.project.ProjectService;
import io.github.mzmine.taskcontrol.DelegatedExecution;
import io.github.mzmine.taskcontrol.TaskStatus;
import io.github.mzmine.util.ExitCode;
import java.time.Instant;
import java.util.logging.Handler;
import java.util.logging.Logger;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.jetbrains.annotations.NotNull;
import org.mockito.Mockito;

class DelegatedBatchDialogTest {

  @Test
  void delegatedBatchReportsFailuresWithoutQueuingDesktopAlerts() {
    final var refuses = Mockito.mock(MZmineProcessingModule.class);
    Mockito.when(refuses.runModule(Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any()))
        .thenReturn(ExitCode.ERROR);
    final var needsDecision = Mockito.mock(MZmineProcessingModule.class);
    Mockito.when(needsDecision.runModule(Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any()))
        .thenAnswer(_ -> {
          DelegatedExecution.requireUserDecision("Confirm this test operation");
          return ExitCode.OK;
        });

    final var refused = createBatch(refuses);
    final var stopped = createBatch(needsDecision);
    final var logger = Logger.getLogger(DialogLoggerUtil.class.getName());
    final var messages = Mockito.mock(Handler.class);
    logger.addHandler(messages);
    try (final var desktop = Mockito.mockStatic(DesktopService.class);
        final var fx = Mockito.mockStatic(FxThread.class)) {
      desktop.when(DesktopService::isGUI).thenReturn(true);
      final var execution = new DelegatedExecution();
      execution.call(() -> {
        refused.run();
        stopped.run();
        return null;
      });
      Assertions.assertEquals(TaskStatus.ERROR, refused.getStatus());
      Assertions.assertEquals(TaskStatus.ERROR, stopped.getStatus());
      Assertions.assertEquals("Confirm this test operation", execution.stopReason());
      Mockito.verify(messages).publish(Mockito.argThat(record ->
          record.getMessage().contains("Batch processing error")));
      Mockito.verify(messages).publish(Mockito.argThat(record ->
          record.getMessage().contains("Confirm this test operation")));
      fx.verifyNoInteractions();
    } finally {
      logger.removeHandler(messages);
    }
  }

  private static @NotNull BatchTask createBatch(final @NotNull MZmineProcessingModule module) {
    final var queue = new BatchQueue();
    queue.add(new MZmineProcessingStepImpl<>(module, new SimpleParameterSet().cloneParameterSet()));
    final var parameters = new BatchModeParameters().cloneParameterSet();
    parameters.setParameter(BatchModeParameters.batchQueue, queue);
    return new BatchTask(ProjectService.getProject(), parameters, Instant.now());
  }
}
