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

package io.github.mzmine.modules.dataprocessing.featdet_massdetection.tims;

import io.github.mzmine.datamodel.IMSRawDataFile;
import io.github.mzmine.datamodel.MassSpectrumType;
import io.github.mzmine.datamodel.Scan;
import io.github.mzmine.datamodel.data_access.EfficientDataAccess;
import io.github.mzmine.datamodel.data_access.EfficientDataAccess.ScanDataType;
import io.github.mzmine.datamodel.data_access.ScanDataAccess;
import io.github.mzmine.parameters.parametertypes.selectors.ScanSelection;
import io.github.mzmine.util.scans.ScanUtils;
import java.util.Arrays;
import java.util.logging.Logger;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * The file-derived state that consecutive preview workers can share.
 */
final class ImsFileCalibration {

  private static final Logger logger = Logger.getLogger(ImsFileCalibration.class.getName());
  private @Nullable IMSRawDataFile file;
  private double constant;

  /**
   * @param target file supplying the raw MS1 frames
   * @return its calibrated constant, in intensity·ms
   */
  synchronized double forFile(final @NotNull IMSRawDataFile target) {
    if (target != file) {
      constant = calibrate(target);
      file = target;
    }
    return constant;
  }

  /**
   * @param file complete imported file, independent of the task's output scan selection
   * @return nearest-rank median of the positive MS1 minimum × accumulation time, in intensity·ms
   */
  private static double calibrate(final @NotNull IMSRawDataFile file) {
    int used = 0;
    final ScanDataAccess access = EfficientDataAccess.of(file, ScanDataType.RAW, ScanSelection.MS1);
    final double[] products = new double[access.getNumberOfScans()];
    while (access.hasNextScan()) {
      final Scan frame = access.nextScan();
      final Float time = frame.getInjectionTime();
      if (frame.getSpectrumType() != MassSpectrumType.CENTROIDED || time == null || !Float.isFinite(
          time) || time <= 0) {
        continue;
      }
      final Double minimum = ScanUtils.getLowestIntensity(frame);
      if (minimum != null) {
        final double product = minimum * time;
        if (Double.isFinite(product) && product > 0) {
          products[used++] = product;
        }
      }
    }
    if (used == 0) {
      throw new IllegalArgumentException(("Cannot calibrate %s: no centroided MS1 frame "
          + "has a positive intensity and a valid accumulation time.").formatted(file.getName()));
    }
    Arrays.sort(products, 0, used);
    // decision: give each frame one vote, using the lower middle product for an even count.
    final double constant = products[(used - 1) / 2];
    logger.info(
        "Factor of lowest calibration for %s: C=%s intensity·ms (%d MS1 frames used, %d skipped)".formatted(
            file.getName(), constant, used, access.getNumberOfScans() - used));
    return constant;
  }
}
