package io.github.mzmine.javafx.concurrent.threading;

import io.github.mzmine.javafx.dialogs.DialogLoggerUtil;
import io.github.mzmine.taskcontrol.DelegatedExecution;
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
}
