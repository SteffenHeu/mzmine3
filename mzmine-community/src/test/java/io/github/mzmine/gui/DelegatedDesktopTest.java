package io.github.mzmine.gui;

import io.github.mzmine.taskcontrol.DelegatedExecution;
import java.util.List;
import javafx.scene.control.ButtonType;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class DelegatedDesktopTest {

  @Test
  void delegatedHeadlessOptOutDoesNotAcceptTheDecision() {
    final var execution = new DelegatedExecution();
    final var desktop = new HeadLessDesktop();
    Assertions.assertThrows(DelegatedExecution.DecisionRequiredException.class, () ->
        execution.call(() -> desktop.createAlertWithOptOut("Confirm", "private heading",
            "private input", "opt out", ignored -> Assertions.fail("unexpected opt-out"))));
    Assertions.assertFalse(execution.stopReason().contains("private input"));
    Assertions.assertEquals(ButtonType.YES,
        desktop.createAlertWithOptOut("Confirm", "native heading", "native input", "opt out",
            ignored -> Assertions.fail("unexpected opt-out")));
  }

  @Test
  void bothHeadlessDesktopsReportDelegatedConfirmations() {
    for (final var desktop : List.of(new HeadLessDesktop(), new DefaultHeadlessDesktop())) {
      final var execution = new DelegatedExecution();
      Assertions.assertThrows(DelegatedExecution.DecisionRequiredException.class, () ->
          execution.call(() -> desktop.displayConfirmation("Confirm", "private input",
              ButtonType.YES, ButtonType.NO)));
      Assertions.assertFalse(execution.stopReason().contains("private input"));
    }
  }
}
