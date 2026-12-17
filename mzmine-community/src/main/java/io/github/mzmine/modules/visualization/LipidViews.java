package io.github.mzmine.modules.visualization;

import io.github.mzmine.datamodel.features.FeatureList;
import io.github.mzmine.gui.mainwindow.MZmineTab;
import io.github.mzmine.javafx.dialogs.DialogLoggerUtil;
import io.github.mzmine.main.MZmineCore;
import io.github.mzmine.taskcontrol.DelegatedExecution;
import io.github.mzmine.util.ExitCode;
import java.util.ArrayList;
import java.util.function.Function;
import javafx.scene.control.Alert.AlertType;
import org.jetbrains.annotations.NotNull;

/** Opens lipid views for annotated lists and reports skipped inputs once per invocation. */
public final class LipidViews {

  private static final int MAX_LISTS_IN_WARNING = 10;

  private LipidViews() {
  }

  /**
   * @param title name of the requested view
   * @param lists feature lists in selection order
   * @param createTab creates a tab for one annotated feature list
   * @return OK if at least one tab opened
   */
  public static @NotNull ExitCode open(final @NotNull String title,
      final @NotNull FeatureList[] lists,
      final @NotNull Function<FeatureList, MZmineTab> createTab) {
    final var execution = DelegatedExecution.current();
    final var skipped = new ArrayList<String>();
    int opened = 0;
    for (int i = 0; i < lists.length; i++) {
      final FeatureList list = lists[i];
      if (list.getRows().stream().anyMatch(row -> !row.getLipidMatches().isEmpty())) {
        MZmineCore.getDesktop().addTab(createTab.apply(list));
        opened++;
      } else if (skipped.size() < MAX_LISTS_IN_WARNING) {
        // A selection may come from a pattern or all lists. Keep actual names on the desktop.
        skipped.add(execution == null ? list.getName() : Integer.toString(i + 1));
      }
    }

    if (opened > 0 && opened == lists.length) {
      return ExitCode.OK;
    }
    final String message;
    if (lists.length == 0) {
      message = "Select a feature list with lipid annotations.";
    } else {
      final int count = lists.length - opened;
      final String labels = String.join(", ", skipped) + (count > skipped.size() ? ", ..." : "");
      final String targets = execution == null ? labels
          : (count == 1 ? "input " : "inputs ") + labels;
      final String reason = lists.length == 1 ? "No lipid annotations found."
          : "Found no lipid annotations in %d of %d selected feature lists."
              .formatted(count, lists.length);
      message = reason + " Skipped " + targets + ". Run Lipid Annotation first.";
    }
    if (execution != null) {
      execution.reportWarning(message);
    }
    DialogLoggerUtil.showDialog(AlertType.WARNING, title, message, false);
    return opened == 0 ? ExitCode.ERROR : ExitCode.OK;
  }
}
