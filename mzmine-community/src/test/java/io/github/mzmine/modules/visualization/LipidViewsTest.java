package io.github.mzmine.modules.visualization;

import io.github.mzmine.datamodel.features.ModularFeatureList;
import io.github.mzmine.datamodel.features.ModularFeatureListRow;
import io.github.mzmine.main.MZmineCore;
import io.github.mzmine.modules.MZmineRunnableModule;
import io.github.mzmine.modules.visualization.equivalentcarbonnumberplot.EquivalentCarbonNumberModule;
import io.github.mzmine.modules.visualization.equivalentcarbonnumberplot.EquivalentCarbonNumberParameters;
import io.github.mzmine.modules.visualization.lipidannotationsummary.LipidAnnotationSummaryModule;
import io.github.mzmine.modules.visualization.lipidannotationsummary.LipidAnnotationSummaryParameters;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.parameters.parametertypes.selectors.FeatureListsParameter;
import io.github.mzmine.parameters.parametertypes.selectors.FeatureListsSelection;
import io.github.mzmine.parameters.parametertypes.selectors.FeatureListsSelectionType;
import io.github.mzmine.project.ProjectService;
import io.github.mzmine.project.impl.MZmineProjectImpl;
import io.github.mzmine.util.ExitCode;
import java.util.stream.Stream;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class LipidViewsTest {

  /**
   * @return each view with its own parameter set and feature-list parameter
   */
  static @NotNull Stream<Arguments> views() {
    return Stream.of(Arguments.of(LipidAnnotationSummaryModule.class,
            new LipidAnnotationSummaryParameters().cloneParameterSet(),
            LipidAnnotationSummaryParameters.featureLists),
        Arguments.of(EquivalentCarbonNumberModule.class,
            new EquivalentCarbonNumberParameters().cloneParameterSet(),
            EquivalentCarbonNumberParameters.featureLists));
  }

  /**
   * @param module module to launch through mzmine core
   * @param parameters module parameters
   * @param selection feature-list parameter of the module
   */
  @ParameterizedTest
  @MethodSource("views")
  void emptyAndUnannotatedSelectionsFailWithoutJavaFx(
      final @NotNull Class<? extends MZmineRunnableModule> module,
      final @NotNull ParameterSet parameters, final @NotNull FeatureListsParameter selection) {
    final var manager = ProjectService.getProjectManager();
    final var previous = manager.getCurrentProject();
    final var project = new MZmineProjectImpl();
    try {
      manager.setCurrentProject(project);
      parameters.setParameter(selection,
          new FeatureListsSelection(FeatureListsSelectionType.ALL_FEATURELISTS));
      Assertions.assertEquals(ExitCode.ERROR,
          MZmineCore.runMZmineModule(module, parameters, null).exitCode());
      final var unannotated = new ModularFeatureList("Unannotated", null);
      unannotated.addRow(new ModularFeatureListRow(unannotated, 1));
      project.addFeatureList(unannotated);
      Assertions.assertEquals(ExitCode.ERROR,
          MZmineCore.runMZmineModule(module, parameters, null).exitCode());
    } finally {
      manager.setCurrentProject(previous);
    }
  }
}
