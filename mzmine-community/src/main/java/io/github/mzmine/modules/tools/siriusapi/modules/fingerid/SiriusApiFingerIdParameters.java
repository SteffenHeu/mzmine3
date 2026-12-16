/*
 * Copyright (c) 2004-2024 The MZmine Development Team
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

package io.github.mzmine.modules.tools.siriusapi.modules.fingerid;

import io.github.mzmine.datamodel.features.FeatureListRow;
import io.github.mzmine.datamodel.features.ModularFeatureList;
import io.github.mzmine.main.ConfigService;
import io.github.mzmine.parameters.Parameter;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.parameters.impl.SimpleParameterSet;
import io.github.mzmine.parameters.parametertypes.IntegerParameter;
import io.github.mzmine.parameters.parametertypes.OptionalParameter;
import io.github.mzmine.parameters.parametertypes.StringParameter;
import io.github.mzmine.parameters.parametertypes.selectors.FeatureListsParameter;
import io.github.mzmine.parameters.parametertypes.selectors.FeatureListsSelection;
import io.github.mzmine.util.FeatureUtils;
import java.util.List;
import java.util.Map;
import org.jetbrains.annotations.NotNull;

public class SiriusApiFingerIdParameters extends SimpleParameterSet {

  public static final FeatureListsParameter flist = new FeatureListsParameter(1, 1);

  public static final OptionalParameter<StringParameter> rowIds = new OptionalParameter<>(
      new StringParameter("Row IDs", """
          The ids of the rows to run Sirius for. If not selected, the whole feature list will be processed.
          Specify row IDs as ranges or lists: 1,5-8,10
          """), false);

  public static final OptionalParameter<IntegerParameter> maximumFeatureCount = new OptionalParameter<>(
      new IntegerParameter("Maximum feature count",
          "Maximum number of selected features authorized for SIRIUS computation in this run.",
          SiriusApiFingerIdTask.FEATURE_COUNT_THRESHOLD, 1, Integer.MAX_VALUE), false);

  public SiriusApiFingerIdParameters() {
    super(flist, rowIds, maximumFeatureCount);
  }

  /**
   * Restores the original warning behavior for saved methods without a feature limit.
   *
   * @param loadedParameters parameters present in the saved method
   * @param version saved parameter version
   */
  @Override
  public void handleLoadedParameters(final @NotNull Map<String, Parameter<?>> loadedParameters,
      final int version) {
    super.handleLoadedParameters(loadedParameters, version);
    if (!loadedParameters.containsKey(maximumFeatureCount.getName())) {
      setParameter(maximumFeatureCount, false);
    }
  }

  /**
   * @param rows selected rows of one feature list
   * @return settings for a new shortcut invocation
   */
  public static @NotNull SiriusApiFingerIdParameters of(
      final @NotNull List<? extends FeatureListRow> rows) {
    final var parameters = of((ModularFeatureList) rows.getFirst().getFeatureList());
    parameters.setParameter(rowIds, true, FeatureUtils.rowsToIdString(rows));
    return parameters;
  }

  /**
   * @param flist feature list selected for computation
   * @return settings for a new shortcut invocation without a previously approved feature limit
   */
  public static @NotNull SiriusApiFingerIdParameters of(final @NotNull ModularFeatureList flist) {
    final ParameterSet parameters = ConfigService.getConfiguration()
        .getModuleParameters(SiriusApiFingerIdModule.class).cloneParameterSet();

    parameters.setParameter(SiriusApiFingerIdParameters.flist, new FeatureListsSelection(flist));
    parameters.setParameter(rowIds, false, "");
    parameters.setParameter(maximumFeatureCount, false);
    return (SiriusApiFingerIdParameters) parameters;
  }
}
