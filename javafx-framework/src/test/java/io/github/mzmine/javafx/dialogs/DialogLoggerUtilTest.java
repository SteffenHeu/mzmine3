package io.github.mzmine.javafx.dialogs;

import io.github.mzmine.taskcontrol.DelegatedExecution;
import javafx.scene.control.Alert.AlertType;
import javafx.scene.control.ButtonType;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class DialogLoggerUtilTest {

  @Test
  void noticesDoNotTurnADelegatedResultIntoADecision() {
    final var execution = new DelegatedExecution();
    execution.call(() -> {
      DialogLoggerUtil.showWarningDialog("Empty result", "No fragment scans");
      DialogLoggerUtil.showErrorDialog("Import failed", "Missing file");
      DialogLoggerUtil.showDialog(AlertType.INFORMATION, "Finished", "No rows", ButtonType.OK);
      return null;
    });
    Assertions.assertNull(execution.stopReason());
  }

  @Test
  void warningsWithChoicesAndDefaultConfirmationsStillStopDelegatedWork() {
    final var warning = new DelegatedExecution();
    Assertions.assertThrows(DelegatedExecution.DecisionRequiredException.class, () ->
        warning.call(() -> DialogLoggerUtil.showDialog(AlertType.WARNING, "Save", "Proceed?",
            ButtonType.YES, ButtonType.NO)));
    final var confirmation = new DelegatedExecution();
    Assertions.assertThrows(DelegatedExecution.DecisionRequiredException.class, () ->
        confirmation.call(() -> DialogLoggerUtil.showDialog(AlertType.CONFIRMATION, "Continue?",
            "Proceed?")));
  }

  @Test
  void delegatedConfirmationsStopWithoutExposingNativeDialogContent() {
    final var execution = new DelegatedExecution();
    Assertions.assertThrows(DelegatedExecution.DecisionRequiredException.class, () ->
        execution.call(() -> DialogLoggerUtil.showDialogYesNo("Confirm", "private dialog text")));
    Assertions.assertFalse(execution.stopReason().contains("private dialog text"));
  }
}
