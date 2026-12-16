/*
 * Copyright (c) 2004-2026 The mzmine Development Team
 *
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

package io.github.mzmine.modules.batchmode;

import io.github.mzmine.datamodel.features.ModularFeatureList;
import io.github.mzmine.datamodel.features.SimpleFeatureListAppliedMethod;
import io.github.mzmine.gui.DesktopService;
import io.github.mzmine.javafx.concurrent.threading.FxThread;
import io.github.mzmine.javafx.dialogs.DialogLoggerUtil;
import io.github.mzmine.main.MZmineCore;
import io.github.mzmine.modules.MZmineProcessingModule;
import io.github.mzmine.modules.impl.MZmineProcessingStepImpl;
import io.github.mzmine.parameters.Parameter;
import io.github.mzmine.parameters.impl.SimpleParameterSet;
import io.github.mzmine.parameters.parametertypes.selectors.FeatureListsParameter;
import io.github.mzmine.parameters.parametertypes.selectors.FeatureListsSelection;
import io.github.mzmine.parameters.parametertypes.selectors.FeatureListsSelectionType;
import io.github.mzmine.parameters.parametertypes.selectors.RawDataFilesParameter;
import io.github.mzmine.parameters.parametertypes.selectors.RawDataFilesSelection;
import io.github.mzmine.parameters.parametertypes.selectors.RawDataFilesSelectionType;
import io.github.mzmine.project.ProjectService;
import io.github.mzmine.project.impl.MZmineProjectImpl;
import io.github.mzmine.taskcontrol.AbstractTask;
import io.github.mzmine.taskcontrol.DelegatedExecution;
import io.github.mzmine.taskcontrol.Task;
import io.github.mzmine.taskcontrol.TaskStatus;
import io.github.mzmine.util.ExitCode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Handler;
import java.util.logging.Logger;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.jetbrains.annotations.NotNull;
import org.mockito.Mockito;

class BatchInputSelectionTest {

  @ParameterizedTest
  @ValueSource(booleans = {false, true})
  void approvedBatchStopsBeforeTheNextStepWhenTheProjectChanges(final boolean desktopApproval) {
    final var manager = ProjectService.getProjectManager();
    final var previous = manager.getCurrentProject();
    final var approved = new MZmineProjectImpl();
    final var replacement = new MZmineProjectImpl();
    final var first = Mockito.mock(MZmineProcessingModule.class);
    final var next = Mockito.mock(MZmineProcessingModule.class);
    Mockito.when(first.runModule(Mockito.same(approved), Mockito.any(), Mockito.any(),
        Mockito.any())).thenAnswer(_ -> {
      manager.setCurrentProject(replacement);
      return ExitCode.OK;
    });

    try {
      manager.setCurrentProject(approved);
      final var execution = new DelegatedExecution();
      final BatchTask task;
      if (desktopApproval) {
        task = createBatch(true, first, next);
        task.run();
      } else {
        task = execution.call(() -> createBatch(false, first, next));
        execution.call(() -> {
          task.run();
          return null;
        });
      }

      Assertions.assertEquals(TaskStatus.CANCELED, task.getStatus(), task.getErrorMessage());
      Assertions.assertEquals(1, task.getCurrentStepNumber());
      Mockito.verify(next, Mockito.never()).runModule(Mockito.any(), Mockito.any(), Mockito.any(),
          Mockito.any());
    } finally {
      manager.setCurrentProject(previous);
    }
  }

  @Test
  void approvedBatchLastUsesOnlyTheInvokedStepsOutputs() {
    MZmineCore.getConfiguration().getPreferences();
    final var manager = ProjectService.getProjectManager();
    final var previous = manager.getCurrentProject();
    final var project = new MZmineProjectImpl();
    final var producer = Mockito.mock(MZmineProcessingModule.class);
    final var consumer = Mockito.mock(MZmineProcessingModule.class);
    final var produced = new ModularFeatureList("Produced by the batch step", null);
    final var unrelated = new ModularFeatureList("Produced by a separate invocation", null);
    final var batchLast = new FeatureListsParameter();
    batchLast.setValue(new FeatureListsSelection(FeatureListsSelectionType.BATCH_LAST_FEATURELISTS));
    final var producerParameters = new SimpleParameterSet().cloneParameterSet();
    final var consumerParameters = new SimpleParameterSet(batchLast).cloneParameterSet();
    final var consumed = new ArrayList<ModularFeatureList>();
    Mockito.when(producer.getName()).thenReturn("Produce feature list");
    Mockito.when(consumer.getName()).thenReturn("Consume feature list");
    Mockito.when(producer.runModule(Mockito.same(project), Mockito.any(), Mockito.any(),
        Mockito.any())).thenAnswer(call -> {
      final Instant callTime = call.getArgument(3);
      final Collection<Task> output = call.getArgument(2);
      output.add(new AbstractTask(null, callTime) {
        @Override public String getTaskDescription() { return "Produce one table"; }
        @Override public double getFinishedPercentage() { return 0; }
        @Override public void run() {
          setStatus(TaskStatus.PROCESSING);
          produced.addDescriptionOfAppliedTask(
              new SimpleFeatureListAppliedMethod(producer, producerParameters, callTime));
          // A separate run inherits the input table's applied method history.
          unrelated.addDescriptionOfAppliedTask(
              new SimpleFeatureListAppliedMethod(producer, producerParameters, callTime));
          unrelated.addDescriptionOfAppliedTask(
              new SimpleFeatureListAppliedMethod(producer, producerParameters, callTime.plusSeconds(1)));
          project.addFeatureList(produced);
          CompletableFuture.runAsync(() -> project.addFeatureList(unrelated)).join();
          setStatus(TaskStatus.FINISHED);
        }
      });
      return ExitCode.OK;
    });
    Mockito.when(consumer.runModule(Mockito.same(project), Mockito.any(), Mockito.any(),
        Mockito.any())).thenAnswer(call -> {
      consumed.addAll(List.of(consumerParameters.getValue(batchLast).getMatchingFeatureLists()));
      return ExitCode.OK;
    });

    try {
      manager.setCurrentProject(project);
      final var queue = new BatchQueue();
      queue.add(new MZmineProcessingStepImpl<>(producer, producerParameters));
      queue.add(new MZmineProcessingStepImpl<>(consumer, consumerParameters));
      final var parameters = (BatchModeParameters) new BatchModeParameters().cloneParameterSet();
      parameters.setParameter(BatchModeParameters.batchQueue, queue);
      parameters.setProjectBoundExecution(true);
      final var batch = new BatchTask(project, parameters, Instant.now());
      batch.run();

      Assertions.assertEquals(TaskStatus.FINISHED, batch.getStatus(), batch.getErrorMessage());
      Assertions.assertTrue(project.getCurrentFeatureLists().contains(unrelated));
      Assertions.assertEquals(List.of(produced), consumed);
      Assertions.assertEquals(List.of(produced), batch.getLatestCreatedFeatureLists());
    } finally {
      manager.setCurrentProject(previous);
    }
  }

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

    final var refused = createBatch(false, refuses);
    final var stopped = createBatch(false, needsDecision);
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

  /**
   * @param desktopApproval whether this is an approved project-specific desktop invocation
   * @param modules parameterless processing steps
   * @return the batch for the current project
   */
  private static @NotNull BatchTask createBatch(final boolean desktopApproval,
      final @NotNull MZmineProcessingModule... modules) {
    final var queue = new BatchQueue();
    for (final var module : modules) {
      queue.add(new MZmineProcessingStepImpl<>(module, new SimpleParameterSet().cloneParameterSet()));
    }
    final var parameters = (BatchModeParameters) new BatchModeParameters().cloneParameterSet();
    parameters.setParameter(BatchModeParameters.batchQueue, queue);
    parameters.setProjectBoundExecution(desktopApproval);
    return new BatchTask(ProjectService.getProject(), parameters, Instant.now());
  }

  @Test
  void leadingInPlaceStepPassesItsInputsToBatchLastSelections() throws Exception {
    MZmineCore.getConfiguration().getPreferences();
    final var manager = ProjectService.getProjectManager();
    final var previous = manager.getCurrentProject();
    final var project = new MZmineProjectImpl();
    final var file = MZmineCore.createNewFile("input.mzML", null, null);
    final var original = new ModularFeatureList("original", null, file);
    final var selectedLists = new ArrayList<List<ModularFeatureList>>();
    final var selectedFiles = new ArrayList<List<String>>();
    try {
      manager.setCurrentProject(project);
      project.addFile(file);
      project.addFeatureList(original);
      final var queue = new BatchQueue();
      for (int i = 0; i < 4; i++) {
        final var raw = new RawDataFilesParameter(new RawDataFilesSelection(i == 0
            ? RawDataFilesSelectionType.ALL_FILES : RawDataFilesSelectionType.BATCH_LAST_FILES));
        final var lists = new FeatureListsParameter();
        lists.setValue(switch (i) {
          case 0 -> new FeatureListsSelection(FeatureListsSelectionType.ALL_FEATURELISTS);
          case 2 -> new FeatureListsSelection(original);
          default -> new FeatureListsSelection(FeatureListsSelectionType.BATCH_LAST_FEATURELISTS);
        });
        final var params = new SimpleParameterSet(new Parameter[]{raw, lists}).cloneParameterSet();
        final var module = Mockito.mock(MZmineProcessingModule.class);
        Mockito.when(module.getName()).thenReturn("Observe step " + i);
        Mockito.when(module.runModule(Mockito.same(project), Mockito.same(params), Mockito.any(),
            Mockito.any())).thenAnswer(_ -> {
          selectedLists.add(List.of(params.getValue(lists).getMatchingFeatureLists()));
          selectedFiles.add(java.util.Arrays.stream(params.getValue(raw).getMatchingRawDataFiles())
              .map(f -> f.getName()).toList());
          return ExitCode.OK;
        });
        queue.add(new MZmineProcessingStepImpl<>(module, params));
      }
      final var parameters = new BatchModeParameters().cloneParameterSet();
      parameters.setParameter(BatchModeParameters.batchQueue, queue);
      final var batch = new BatchTask(project, parameters, Instant.now());
      batch.run();
      Assertions.assertEquals(TaskStatus.FINISHED, batch.getStatus(), batch.getErrorMessage());
      Assertions.assertEquals(java.util.Collections.nCopies(4, List.of(original)), selectedLists);
      Assertions.assertEquals(java.util.Collections.nCopies(4, List.of(file.getName())), selectedFiles);
      Assertions.assertEquals(List.of(original), batch.getLatestCreatedFeatureLists());
    } finally {
      manager.setCurrentProject(previous);
      file.close();
    }
  }
}
