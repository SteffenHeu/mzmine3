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

package io.github.mzmine.modules.dataprocessing.filter_diams2.rt_corr;

import com.google.common.collect.Range;
import com.google.common.collect.RangeMap;
import io.github.mzmine.datamodel.Scan;
import io.github.mzmine.datamodel.featuredata.IonTimeSeries;
import java.util.List;
import org.jetbrains.annotations.NotNull;

/**
 * Fragment chromatograms of one isolation window, only kept while features in its m/z range are
 * correlated.
 *
 * @param window the isolation window
 * @param scans  scans of this window in ascending RT order, used for apex-scan eligibility
 * @param eics   fragment chromatograms indexed by m/z
 */
record WindowChromatograms(@NotNull IsolationWindow window, @NotNull List<Scan> scans,
                           @NotNull RangeMap<Double, IonTimeSeries<?>> eics) {

  /**
   * @param window the isolation window
   * @return lowest m/z of the window, negative infinity for windows without m/z isolation
   */
  static double lowerMz(@NotNull final IsolationWindow window) {
    final Range<Double> mz = window.mzIsolation();
    return mz == null || !mz.hasLowerBound() ? Double.NEGATIVE_INFINITY : mz.lowerEndpoint();
  }

  /**
   * @param window the isolation window
   * @return highest m/z of the window, positive infinity for windows without m/z isolation
   */
  static double upperMz(@NotNull final IsolationWindow window) {
    final Range<Double> mz = window.mzIsolation();
    return mz == null || !mz.hasUpperBound() ? Double.POSITIVE_INFINITY : mz.upperEndpoint();
  }
}
