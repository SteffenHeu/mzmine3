package io.github.mzmine.modules.tools.siriusapi.modules.fingerid;

import io.github.mzmine.datamodel.features.ModularFeatureList;
import io.github.mzmine.datamodel.features.ModularFeatureListRow;
import io.github.mzmine.main.ConfigService;
import io.github.mzmine.parameters.parametertypes.selectors.FeatureListsSelection;
import io.github.mzmine.project.ProjectService;
import io.github.mzmine.taskcontrol.DelegatedExecution;
import io.github.mzmine.taskcontrol.TaskStatus;
import java.time.Instant;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class SiriusApiFingerIdTaskTest {

  @Test
  void delegatedSubmissionStopsBeforeConsultingTheDesktopOptOut() {
    final var project = ProjectService.getProject();
    final var list = new ModularFeatureList("Sirius decision fixture", null);
    final int count = SiriusApiFingerIdTask.FEATURE_COUNT_THRESHOLD + 1;
    for (int id = 1; id <= count; id++) {
      list.addRow(new ModularFeatureListRow(list, id));
    }
    final var parameters = new SiriusApiFingerIdParameters().cloneParameterSet();
    project.addFeatureList(list);
    try {
      parameters.setParameter(SiriusApiFingerIdParameters.flist, new FeatureListsSelection(list));
      final var task = new SiriusApiFingerIdTask(null, Instant.now(), parameters,
          SiriusApiFingerIdModule.class);
      final var execution = new DelegatedExecution();
      try (final var configuration = Mockito.mockStatic(ConfigService.class)) {
        execution.call(() -> {
          task.run();
          return null;
        });
        configuration.verifyNoInteractions();
      }
      Assertions.assertEquals(TaskStatus.ERROR, task.getStatus());
      Assertions.assertTrue(execution.stopReason().contains("SIRIUS selected " + count + " features"));
    } finally {
      project.removeFeatureList(list);
    }
  }
}
