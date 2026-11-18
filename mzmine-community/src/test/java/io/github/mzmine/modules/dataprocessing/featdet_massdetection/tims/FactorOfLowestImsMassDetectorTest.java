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
import io.github.mzmine.datamodel.MobilityType;
import java.util.List;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class FactorOfLowestImsMassDetectorTest {

  @Test
  void calibratesOnceAndUsesTheActualTargetTime() {
    final var file = Mockito.mock(IMSRawDataFile.class);
    final Frame shortFrame = frame(file, 100f, 0, Double.NaN, 9, 44, 45);
    final Frame longFrame = frame(file, 500f, 8, 9, 10);
    // Two eligible products: 900 and 4000. The nearest-rank median is 900.
    final var calibrationFrames = List.of(shortFrame, longFrame, frame(file, 1f),
        frame(file, null, 1), frame(file, Float.NaN, 2), frame(file, 0f, 1),
        frame(file, 1f, Double.POSITIVE_INFINITY));
    setMs1Frames(file, calibrationFrames);
    final var detector = new FactorOfLowestImsMassDetector(5);
    final MobilityScan sparse = Mockito.mock(MobilityScan.class);
    Mockito.when(sparse.getFrame()).thenReturn(longFrame);
    spectrum(sparse, 11);
    Assertions.assertArrayEquals(new double[]{11}, detector.getMassValues(sparse)[1]);
    Assertions.assertArrayEquals(new double[]{9, 10}, detector.getMassValues(longFrame)[1]);
    Assertions.assertArrayEquals(new double[]{45}, detector.getMassValues(shortFrame)[1]);
    Assertions.assertEquals(0, detector.getMassValues(frame(file, 100f))[0].length);
    Assertions.assertThrows(IllegalArgumentException.class,
        () -> detector.getMassValues(frame(file, -1f, 10)));
    Mockito.verify(file).getMaxRawDataPoints();
  }

  @Test
  void invalidatesCalibrationAcrossFilesAndKeepsInstancesIndependent() {
    final var a = Mockito.mock(IMSRawDataFile.class);
    final var b = Mockito.mock(IMSRawDataFile.class);
    final Frame targetA = frame(a, 100f, 8, 9, 10);
    final Frame targetB = frame(b, 100f, 8, 9, 10);
    setMs1Frames(a, List.of(frame(a, 100f, 9)));
    setMs1Frames(b, List.of(frame(b, 100f, 10)));
    final var detector = new FactorOfLowestImsMassDetector(1);
    final var other = new FactorOfLowestImsMassDetector(1);
    Assertions.assertTrue(detector.filtersActive());
    Assertions.assertArrayEquals(new double[]{9, 10}, detector.getMassValues(targetA)[1]);
    Assertions.assertArrayEquals(new double[]{9, 10}, other.getMassValues(targetA)[1]);
    Assertions.assertArrayEquals(new double[]{10}, detector.getMassValues(targetB)[1]);
    Assertions.assertArrayEquals(new double[]{9, 10}, other.getMassValues(targetA)[1]);
    Assertions.assertArrayEquals(new double[]{9, 10}, detector.getMassValues(targetA)[1]);
    Mockito.verify(a, Mockito.times(3)).getMaxRawDataPoints();
    Mockito.verify(b).getMaxRawDataPoints();
  }

  @Test
  void carriesCalibrationAcrossSkippedPreviewAndFactorChange() {
    final var file = Mockito.mock(IMSRawDataFile.class);
    final Frame target = frame(file, 100f, 9, 45);
    setMs1Frames(file, List.of(target));
    final var first = new FactorOfLowestImsMassDetector(1);
    final var skipped = new FactorOfLowestImsMassDetector(2);
    final var latest = new FactorOfLowestImsMassDetector(5);
    skipped.takeOverFileCache(first);
    latest.takeOverFileCache(skipped);
    Assertions.assertArrayEquals(new double[]{9, 45}, first.getMassValues(target)[1]);
    Assertions.assertArrayEquals(new double[]{45}, latest.getMassValues(target)[1]);
    Mockito.verify(file).getMaxRawDataPoints();
  }

  /**
   * Supplies the indexed raw scans read by the calibration cursor.
   */
  private static void setMs1Frames(final @NotNull IMSRawDataFile file,
      final @NotNull List<Frame> frames) {
    Mockito.when(file.getNumOfScans()).thenReturn(frames.size());
    final int maxPoints = frames.stream().mapToInt(Frame::getNumberOfDataPoints).max().orElse(0);
    Mockito.when(file.getMaxRawDataPoints()).thenReturn(maxPoints);
    for (int i = 0; i < frames.size(); i++) {
      final Frame frame = frames.get(i);
      Mockito.when(frame.getMSLevel()).thenReturn(1);
      Mockito.when(file.getScan(i)).thenReturn(frame);
    }
  }

  private static @NotNull Frame frame(final @NotNull IMSRawDataFile file,
      final @Nullable Float time, final double @NotNull ... intensities) {
    final Frame frame = Mockito.mock(Frame.class);
    Mockito.when(frame.getDataFile()).thenReturn(file);
    Mockito.when(frame.getMobilityType()).thenReturn(MobilityType.TIMS);
    Mockito.when(frame.getInjectionTime()).thenReturn(time);
    spectrum(frame, intensities);
    return frame;
  }

  private static void spectrum(final @NotNull MassSpectrum spectrum,
      final double @NotNull ... intensities) {
    Mockito.when(spectrum.getSpectrumType()).thenReturn(MassSpectrumType.CENTROIDED);
    Mockito.when(spectrum.getNumberOfDataPoints()).thenReturn(intensities.length);
    for (int i = 0; i < intensities.length; i++) {
      Mockito.when(spectrum.getIntensityValue(i)).thenReturn(intensities[i]);
      Mockito.when(spectrum.getMzValue(i)).thenReturn(100d + i);
    }
  }
}
