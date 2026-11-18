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
import io.github.mzmine.datamodel.Scan;
import io.github.mzmine.modules.dataprocessing.featdet_massdetection.MassDetectionParameters;
import io.github.mzmine.modules.dataprocessing.featdet_massdetection.MassDetectionTask;
import io.github.mzmine.modules.dataprocessing.featdet_massdetection.MassDetectors;
import io.github.mzmine.modules.dataprocessing.featdet_massdetection.SelectedScanTypes;
import io.github.mzmine.modules.io.import_rawdata_all.AdvancedSpectraImportParameters;
import io.github.mzmine.parameters.parametertypes.selectors.ScanSelection;
import io.github.mzmine.taskcontrol.TaskStatus;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import testutils.MZmineTestUtil;

@DisabledOnOs(OS.MAC)
class FactorOfLowestImsMassDetectorTdfTest {

  private static final double FACTOR = 2.5;
  private static final String FILE_A = "lc-tims-ms-pasef-a.d";
  private static final String FILE_B = "lc-tims-ms-pasef-b.d";
  private static final String SPOT = "tims_spot.d";

  @BeforeAll
  static void importFixtures() throws InterruptedException {
    MZmineTestUtil.startMzmineCore();
    MZmineTestUtil.cleanProject();
    MZmineTestUtil.importFiles(
        List.of(FILE_A, FILE_B, SPOT).stream().map(name -> "rawdatafiles/additional/" + name)
            .toList(), 120);
  }

  @AfterAll
  static void cleanProject() {
    MZmineTestUtil.cleanProject();
  }

  @Test
  @Disabled("Does not need to run every time.")
  void rawMs1FrameMinimaAndMobilityLevelsSupportTheCalibrationPremise() {
    final var file = (IMSRawDataFile) MZmineTestUtil.getRawFromProject(FILE_A);
    final var levelsByTime = new TreeMap<Float, TreeSet<Double>>();
    final var frameCounts = new TreeMap<Float, Integer>();
    for (final var frame : file.getFrames(1)) {
      final float time = frame.getInjectionTime();
      frameCounts.merge(time, 1, Integer::sum);
      final var levels = levelsByTime.computeIfAbsent(time, _ -> new TreeSet<>());
      final double frameMin = Arrays.stream(frame.getIntensityValues(new double[0]))
          .filter(i -> i > 0 && Double.isFinite(i)).min().orElseThrow();
      double mobilityMin = Double.POSITIVE_INFINITY;
      int nonempty = 0;
      int atFrameMin = 0;
      for (final var scan : frame.getMobilityScans()) {
        double scanMin = Double.POSITIVE_INFINITY;
        for (int i = 0; i < scan.getNumberOfDataPoints(); i++) {
          final double intensity = scan.getIntensityValue(i);
          if (intensity > 0 && Double.isFinite(intensity)) {
            scanMin = Math.min(scanMin, intensity);
            if (intensity <= 500) {
              levels.add(intensity);
            }
          }
        }
        if (Double.isFinite(scanMin)) {
          nonempty++;
          mobilityMin = Math.min(mobilityMin, scanMin);
          if (scanMin == frameMin) {
            atFrameMin++;
          }
        }
      }
      final String context = "MS1 frame " + frame.getFrameId();
      Assertions.assertEquals(52d, frameMin, context);
      Assertions.assertEquals(frameMin, mobilityMin, context);
      // In this fixture 36–48% of nonempty mobility scans in each frame reach the frame floor.
      Assertions.assertTrue(3 * atFrameMin > nonempty,
          context + ": " + atFrameMin + "/" + nonempty);
    }

    Assertions.assertEquals(Map.of(17.296f, 22, 17.390f, 20), frameCounts);
    // The two floors round to the same integer. Compare the first 64 occupied intensity levels
    // across the two time settings, ranked independently from the observed raw centroids.
    final var shorter = levelsByTime.firstEntry();
    final var longer = levelsByTime.lastEntry();
    final double timeRatio = (double) longer.getKey() / shorter.getKey();
    final double[] shortLevels = shorter.getValue().stream().limit(64)
        .mapToDouble(Double::doubleValue).toArray();
    final double[] longLevels = longer.getValue().stream().limit(64)
        .mapToDouble(Double::doubleValue).toArray();
    Assertions.assertEquals(64, shortLevels.length);
    Assertions.assertEquals(64, longLevels.length);
    // Each measured level is independently rounded within half an intensity unit.
    final double roundingTolerance = 0.5 * (1 + timeRatio);
    boolean resolvesTimeEffect = false;
    for (int i = 0; i < shortLevels.length; i++) {
      // Observed adjacent rungs are 5 or 6 units apart. A missing rung would shift the pairing.
      if (i > 0) {
        Assertions.assertEquals(5.5, shortLevels[i] - shortLevels[i - 1], 0.5);
        Assertions.assertEquals(5.5, longLevels[i] - longLevels[i - 1], 0.5);
      }
      Assertions.assertEquals(longLevels[i] * timeRatio, shortLevels[i], roundingTolerance,
          "Inverse-time prediction at intensity level " + i);
      resolvesTimeEffect |= shortLevels[i] - longLevels[i] > 1;
    }
    Assertions.assertTrue(resolvesTimeEffect,
        "The measured levels must distinguish inverse-time scaling from a constant scale");
  }

  @Test
  void standaloneDetectorUsesMs1ForAllOutputSelections() {
    verifyOutput(FILE_A, SelectedScanTypes.MOBLITY_SCANS, new ScanSelection(2), true);
    verifyOutput(FILE_A, SelectedScanTypes.FRAMES, new ScanSelection(1), false);
    verifyOutput(FILE_B, SelectedScanTypes.SCANS, ScanSelection.ALL_SCANS, false);
  }

  @Test
  void fragmentOnlyFileReportsMissingCalibration() {
    final var file = (IMSRawDataFile) MZmineTestUtil.getRawFromProject(SPOT);
    final var task = run(file, SelectedScanTypes.SCANS, new ScanSelection(2), false);
    Assertions.assertEquals(TaskStatus.ERROR, task.getStatus());
    Assertions.assertTrue(task.getErrorMessage().contains(SPOT));
    Assertions.assertTrue(task.getErrorMessage().contains("MS1"));
  }

  @Test
  void streamingImportOffersOnlySpectrumLocalDetectors() {
    for (final var option : List.of(AdvancedSpectraImportParameters.msMassDetection,
        AdvancedSpectraImportParameters.ms2MassDetection)) {
      final var parameter = option.getEmbeddedParameter();
      Assertions.assertEquals(MassDetectors.FACTOR_OF_LOWEST, parameter.getValue());
      Assertions.assertNull(parameter.getEmbeddedParameters(MassDetectors.FACTOR_OF_LOWEST_IMS));
    }
  }

  private static void verifyOutput(final @NotNull String name,
      final @NotNull SelectedScanTypes types, final @NotNull ScanSelection selection,
      final boolean denormalize) {
    final var file = (IMSRawDataFile) MZmineTestUtil.getRawFromProject(name);
    Assertions.assertNotNull(file);
    final double[] products = file.getFrames(1).stream().filter(f -> f.getNumberOfDataPoints() > 0)
        .mapToDouble(f -> Arrays.stream(f.getIntensityValues(new double[0]))
            .filter(i -> i > 0 && Double.isFinite(i)).min().orElseThrow() * f.getInjectionTime())
        .sorted().toArray();
    final double constant = products[(products.length - 1) / 2];
    final var task = run(file, types, selection, denormalize);
    Assertions.assertEquals(TaskStatus.FINISHED, task.getStatus(), task.getErrorMessage());
    int retained = 0;
    for (final var frame : file.getFrames()) {
      if (selection.matches(frame)) {
        final double threshold = FACTOR * (constant / frame.getInjectionTime());
        final double multiplier =
            denormalize && frame.getMSLevel() > 1 ? frame.getInjectionTime() : 1d;
        if (types != SelectedScanTypes.MOBLITY_SCANS) {
          retained += verifyCentroids(frame, threshold, multiplier);
        } else {
          Assertions.assertNull(frame.getMassList());
        }
        if (types != SelectedScanTypes.FRAMES) {
          for (final var scan : frame.getMobilityScans()) {
            retained += verifyCentroids(scan, threshold, multiplier);
          }
        } else {
          Assertions.assertNull(frame.getMobilityScan(0).getMassList());
        }
      }
    }
    Assertions.assertTrue(retained > 0);
  }

  private static @NotNull MassDetectionTask run(final @NotNull IMSRawDataFile file,
      final @NotNull SelectedScanTypes types, final @NotNull ScanSelection selection,
      final boolean denormalize) {
    final var params = new MassDetectionParameters().cloneParameterSet();
    params.setParameter(MassDetectionParameters.scanTypes, types);
    params.setParameter(MassDetectionParameters.scanSelection, selection);
    params.setParameter(MassDetectionParameters.denormalizeMSnScans, denormalize);
    params.getParameter(MassDetectionParameters.massDetector)
        .setOptionGetParameters(MassDetectors.FACTOR_OF_LOWEST_IMS)
        .setParameter(FactorOfLowestImsMassDetectorParameters.noiseFactor, FACTOR);
    final var errors = new ArrayList<String>();
    Assertions.assertTrue(params.checkParameterValues(errors, true), errors::toString);
    final var task = new MassDetectionTask(file, params, null, Instant.now());
    task.run();
    return task;
  }

  private static int verifyCentroids(final @NotNull Scan scan, final double threshold,
      final double multiplier) {
    final var result = scan.getMassList();
    Assertions.assertNotNull(result);
    int retained = 0;
    for (int i = 0; i < scan.getNumberOfDataPoints(); i++) {
      final double intensity = scan.getIntensityValue(i);
      if (intensity >= threshold) {
        Assertions.assertEquals(scan.getMzValue(i), result.getMzValue(retained));
        Assertions.assertEquals(intensity * multiplier, result.getIntensityValue(retained));
        retained++;
      }
    }
    Assertions.assertEquals(retained, result.getNumberOfDataPoints());
    return retained;
  }
}
