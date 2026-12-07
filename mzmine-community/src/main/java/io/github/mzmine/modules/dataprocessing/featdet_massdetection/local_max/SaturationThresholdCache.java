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

package io.github.mzmine.modules.dataprocessing.featdet_massdetection.local_max;

import io.github.mzmine.datamodel.IMSRawDataFile;
import io.github.mzmine.datamodel.RawDataFile;
import java.util.HashMap;
import java.util.Map;
import java.util.function.DoubleSupplier;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * The file-derived saturation state of the {@link AdaptiveLocalMaxMassDetector} that consecutive
 * preview detectors can share. Caches the state of one raw file and resets on a different file.
 * Synchronized, so a detector sharing the cache waits for a running file scan instead of starting a
 * parallel one.
 */
final class SaturationThresholdCache {

  private @Nullable RawDataFile file;
  private final @NotNull Map<ThresholdKey, Double> thresholds = new HashMap<>();
  // mobility scan saturation plateau per ms level, also decides if frames are saturated
  private final @NotNull Map<Integer, Double> mobilityScanPlateaus = new HashMap<>();

  /**
   * @param target        raw file of the spectrum
   * @param mobilityScans mobility scans or frames and other scans
   * @param msLevel       ms level of the spectrum
   * @param option        saturation threshold option the threshold is resolved with
   * @param compute       resolves the threshold if it is not cached
   * @return the cached or computed threshold
   */
  synchronized double threshold(@NotNull final RawDataFile target, final boolean mobilityScans,
      final int msLevel, @NotNull final SaturationThresholdOption option,
      @NotNull final DoubleSupplier compute) {
    switchFile(target);
    return thresholds.computeIfAbsent(new ThresholdKey(mobilityScans, msLevel, option),
        key -> compute.getAsDouble());
  }

  /**
   * @return the saturation plateau of the mobility scans of the ms level or NaN
   */
  synchronized double mobilityScanPlateau(@NotNull final IMSRawDataFile target, final int msLevel) {
    switchFile(target);
    return mobilityScanPlateaus.computeIfAbsent(msLevel,
        level -> SaturationPlateauEstimator.estimateMobilityScanPlateau(target, level));
  }

  private void switchFile(@NotNull final RawDataFile target) {
    if (file != target) {
      file = target;
      thresholds.clear();
      mobilityScanPlateaus.clear();
    }
  }

  /**
   * Thresholds are resolved per spectrum type and ms level of a file. The plateaus only depend on
   * the data, the thresholds also on the option.
   *
   * @param mobilityScans mobility scans or frames and other scans
   */
  private record ThresholdKey(boolean mobilityScans, int msLevel,
                              @NotNull SaturationThresholdOption option) {

  }
}
