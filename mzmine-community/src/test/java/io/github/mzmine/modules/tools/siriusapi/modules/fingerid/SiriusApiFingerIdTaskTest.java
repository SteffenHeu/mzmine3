package io.github.mzmine.modules.tools.siriusapi.modules.fingerid;

import io.github.mzmine.datamodel.features.ModularFeatureList;
import io.github.mzmine.datamodel.features.ModularFeatureListRow;
import io.github.mzmine.gui.DefaultHeadlessDesktop;
import io.github.mzmine.gui.HeadLessDesktop;
import io.github.mzmine.javafx.dialogs.DialogLoggerUtil;
import io.github.mzmine.main.ConfigService;
import io.github.mzmine.modules.tools.siriusapi.MzmineToSirius;
import io.github.mzmine.modules.tools.siriusapi.Sirius;
import io.github.mzmine.parameters.parametertypes.selectors.FeatureListsSelection;
import io.github.mzmine.project.ProjectService;
import io.github.mzmine.taskcontrol.DelegatedExecution;
import io.github.mzmine.taskcontrol.TaskStatus;
import io.github.mzmine.util.XMLUtils;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import javafx.scene.control.ButtonType;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class SiriusApiFingerIdTaskTest {

  @Test
  void shortcutsDoNotReuseTheLastRunsFeatureLimit() {
    final var configuration = ConfigService.getConfiguration();
    final var module = SiriusApiFingerIdModule.class;
    final var previous = configuration.getModuleParameters(module);
    final var cached = previous.cloneParameterSet();
    final var limit = SiriusApiFingerIdParameters.maximumFeatureCount;
    cached.setParameter(limit, true, 100);
    final var table = new ModularFeatureList("Shortcut", null);
    final var row = new ModularFeatureListRow(table, 1);
    table.addRow(row);
    try {
      configuration.setModuleParameters(module, cached);
      final var rows = SiriusApiFingerIdParameters.of(List.of(row));
      final var all = SiriusApiFingerIdParameters.of(table);
      Assertions.assertTrue(rows.getOptionalValue(limit).isEmpty());
      Assertions.assertTrue(all.getOptionalValue(limit).isEmpty());
      Assertions.assertTrue(rows.getOptionalValue(SiriusApiFingerIdParameters.rowIds).isPresent());
      Assertions.assertTrue(all.getOptionalValue(SiriusApiFingerIdParameters.rowIds).isEmpty());
      Assertions.assertEquals(100, cached.getOptionalValue(limit).orElseThrow());
    } finally {
      configuration.setModuleParameters(module, previous);
    }
  }

  @Test
  void exportsOnlyTheRowsUsedForTheFeatureCountDecision() {
    final var list = new ModularFeatureList("Sirius decision fixture", null);
    final var task = task(51, list);
    final var exportedCount = new AtomicInteger();
    try (final var sirius = Mockito.mockConstruction(Sirius.class,
        (_, _) -> list.addRow(new ModularFeatureListRow(list, 52)));
        final var exporter = Mockito.mockStatic(MzmineToSirius.class)) {
      exporter.when(() -> MzmineToSirius.exportToSiriusUnique(Mockito.any(), Mockito.anyList()))
          .thenAnswer(call -> {
            exportedCount.set(call.<List<?>>getArgument(1).size());
            throw new IllegalStateException("Stop after recording the export inputs");
          });
      task.run();
      Assertions.assertEquals(51, exportedCount.get());
      Assertions.assertEquals(52, list.getNumberOfRows());
    }
  }

  @Test
  void stopsBeforeSubmissionWhenTheSelectedCountNeedsApproval() {
    final var execution = new DelegatedExecution();
    final var task = task(null);
    execution.call(() -> {
      task.run();
      return null;
    });

    Assertions.assertEquals(TaskStatus.ERROR, task.getStatus());
    Assertions.assertTrue(execution.stopReason().contains("SIRIUS selected 51 features"));
    Assertions.assertTrue(execution.stopReason().contains("Maximum feature count"));
  }

  @Test
  void explicitLimitAllowsTheSameCountButStopsALargerSelection() {
    final var execution = new DelegatedExecution();
    final var task = task(51);
    Assertions.assertTrue(execution.call(() -> task.checkFeatureCount(51)));
    Assertions.assertNull(execution.stopReason());
    Assertions.assertThrows(DelegatedExecution.DecisionRequiredException.class,
        () -> execution.call(() -> task.checkFeatureCount(52)));
    Assertions.assertTrue(execution.stopReason().contains("authorized maximum of 51"));
  }

  @Test
  void oldSavedMethodDoesNotInheritAnExplicitFeatureLimit() throws Exception {
    final var parameters = new SiriusApiFingerIdParameters().cloneParameterSet();
    parameters.setParameter(SiriusApiFingerIdParameters.maximumFeatureCount, true, 80);
    final var legacy = XMLUtils.newDocument().createElement("parameterset");
    parameters.loadValuesFromXML(legacy);
    Assertions.assertTrue(parameters.getOptionalValue(
        SiriusApiFingerIdParameters.maximumFeatureCount).isEmpty());
  }

  @Test
  void delegatedConfirmationsStopWithoutExposingNativeDialogContent() {
    final var execution = new DelegatedExecution();
    Assertions.assertThrows(DelegatedExecution.DecisionRequiredException.class, () ->
        execution.call(() -> DialogLoggerUtil.showDialogYesNo("Confirm", "private dialog text")));
    Assertions.assertFalse(execution.stopReason().contains("private dialog text"));
  }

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

  /**
   * @param maximum per-job feature limit, if selected
   * @return task configured with 51 synthetic features
   */
  private @NotNull SiriusApiFingerIdTask task(final @Nullable Integer maximum) {
    return task(maximum, new ModularFeatureList("Sirius decision fixture", null));
  }

  /**
   * @param maximum per-job feature limit, if selected
   * @param list synthetic list to populate
   * @return task configured with 51 synthetic features
   */
  private @NotNull SiriusApiFingerIdTask task(final @Nullable Integer maximum,
      final @NotNull ModularFeatureList list) {
    final var project = ProjectService.getProject();
    for (int i = 1; i <= 51; i++) {
      list.addRow(new ModularFeatureListRow(list, i));
    }
    final var parameters = new SiriusApiFingerIdParameters().cloneParameterSet();
    project.addFeatureList(list);
    try {
      parameters.setParameter(SiriusApiFingerIdParameters.flist, new FeatureListsSelection(list));
      if (maximum != null) {
        parameters.setParameter(SiriusApiFingerIdParameters.maximumFeatureCount, true, maximum);
      }
      return new SiriusApiFingerIdTask(null, Instant.now(), parameters, SiriusApiFingerIdModule.class);
    } finally {
      project.removeFeatureList(list);
    }
  }
}
