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

import io.github.mzmine.datamodel.Frame;
import io.github.mzmine.datamodel.IMSRawDataFile;
import io.github.mzmine.datamodel.MassSpectrum;
import io.github.mzmine.datamodel.MassSpectrumType;
import io.github.mzmine.datamodel.MobilityScan;
import io.github.mzmine.datamodel.Scan;
import io.github.mzmine.datamodel.data_access.ScanDataAccess;
import io.github.mzmine.modules.dataprocessing.featdet_massdetection.MassDetector;
import io.github.mzmine.modules.dataprocessing.featdet_massdetection.centroid.CentroidMassDetector;
import io.github.mzmine.parameters.ParameterSet;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Estimates an IMS intensity floor from MS1 frames and applies it at each frame's accumulation
 * time.
 */
public final class FactorOfLowestImsMassDetector implements MassDetector {

  private final double noiseFactor;
  /**
   * Not final: {@link #takeOverFileCache(FactorOfLowestImsMassDetector)} replaces it with the
   * calibration of the previous preview detector.
   */
  private ImsFileCalibration calibration = new ImsFileCalibration();
  private @Nullable Frame lastFrame;
  private @Nullable CentroidMassDetector frameDetector;

  /**
   * Default instance for the module registry. Each task creates its own configured detector.
   */
  public FactorOfLowestImsMassDetector() {
    this(FactorOfLowestImsMassDetectorParameters.DEFAULT_FACTOR);
  }

  /**
   * @param noiseFactor positive multiplier for the predicted intensity floor
   */
  public FactorOfLowestImsMassDetector(final double noiseFactor) {
    if (!Double.isFinite(noiseFactor) || noiseFactor <= 0) {
      throw new IllegalArgumentException("The noise factor must be finite and positive.");
    }
    this.noiseFactor = noiseFactor;
  }

  /**
   * Shares the file-derived constant across preview parameter changes. Call on the new detector
   * before scheduling it. Each detector computes its own factor-dependent frame thresholds.
   *
   * @param previous detector of the preceding preview
   */
  public void takeOverFileCache(final @NotNull FactorOfLowestImsMassDetector previous) {
    calibration = previous.calibration;
  }

  @Override
  public @NotNull FactorOfLowestImsMassDetector create(final @NotNull ParameterSet parameters) {
    return new FactorOfLowestImsMassDetector(
        parameters.getValue(FactorOfLowestImsMassDetectorParameters.noiseFactor));
  }

  @Override
  public boolean filtersActive() {
    // Even at factor one, individual peaks can fall below the fitted reference.
    return true;
  }

  @Override
  public double @NotNull [][] getMassValues(final @NotNull MassSpectrum spectrum) {
    final MassSpectrum source =
        spectrum instanceof ScanDataAccess access ? access.getCurrentScan() : spectrum;
    final Frame frame = switch (source) {
      case Frame f -> f;
      case MobilityScan scan -> scan.getFrame();
      case Scan scan -> throw new IllegalArgumentException(
          "Expected an IMS frame in %s at scan %d.".formatted(scan.getDataFile(),
              scan.getScanNumber()));
      case null, default ->
          throw new IllegalArgumentException("IMS mass detection requires a frame.");
    };
    if (spectrum.getSpectrumType() != MassSpectrumType.CENTROIDED) {
      throw new IllegalArgumentException(
          "Expected centroided IMS data in %s at frame %d.".formatted(frame.getDataFile(),
              frame.getFrameId()));
    }
    if (frame != lastFrame || frameDetector == null) {
      if (!(frame.getDataFile() instanceof IMSRawDataFile file)) {
        throw new IllegalArgumentException(
            "Expected IMS data in %s at frame %d.".formatted(frame.getDataFile(),
                frame.getFrameId()));
      }
      final Float time = frame.getInjectionTime();
      if (time == null || !Float.isFinite(time) || time <= 0) {
        throw new IllegalArgumentException(
            "Missing or invalid accumulation time in %s at frame %d.".formatted(file.getName(),
                frame.getFrameId()));
      }
      frameDetector = new CentroidMassDetector(noiseFactor * (calibration.forFile(file) / time));
      lastFrame = frame;
    }
    return frameDetector.getMassValues(spectrum);
  }

  @Override
  public @NotNull String getName() {
    return "Factor of lowest signal (IMS)";
  }

  @Override
  public @NotNull Class<? extends ParameterSet> getParameterSetClass() {
    return FactorOfLowestImsMassDetectorParameters.class;
  }
}
