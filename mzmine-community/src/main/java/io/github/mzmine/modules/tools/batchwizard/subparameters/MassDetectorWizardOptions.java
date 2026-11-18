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

package io.github.mzmine.modules.tools.batchwizard.subparameters;

import io.github.mzmine.modules.dataprocessing.featdet_massdetection.MassDetectors;
import io.github.mzmine.modules.dataprocessing.featdet_massdetection.auto.AutoMassDetectorParameters;
import io.github.mzmine.modules.dataprocessing.featdet_massdetection.factor_of_lowest.FactorOfLowestMassDetectorParameters;
import io.github.mzmine.modules.dataprocessing.featdet_massdetection.tims.FactorOfLowestImsMassDetectorParameters;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.parameters.parametertypes.submodules.ValueWithParameters;
import org.jetbrains.annotations.NotNull;

public enum MassDetectorWizardOptions {
  ABSOLUTE_NOISE_LEVEL, FACTOR_OF_LOWEST_SIGNAL, FACTOR_OF_LOWEST_SIGNAL_IMS;

  /**
   * Default MS1 factor when switching to {@link #FACTOR_OF_LOWEST_SIGNAL_IMS}
   */
  public static final double IMS_DEFAULT_MS1_FACTOR = 5d;
  /**
   * Default MS2..MSn factor when switching to {@link #FACTOR_OF_LOWEST_SIGNAL_IMS}
   */
  public static final double IMS_DEFAULT_MSN_FACTOR = 2.5d;

  @Override
  public String toString() {
    return switch (this) {
      case ABSOLUTE_NOISE_LEVEL -> "Absolute intensity";
      case FACTOR_OF_LOWEST_SIGNAL -> "Factor of lowest signal";
      case FACTOR_OF_LOWEST_SIGNAL_IMS -> "Factor of lowest signal (IMS)";
    };
  }

  /**
   * @return true if the noise levels are factors of a lowest signal instead of intensities
   */
  public boolean usesNoiseFactor() {
    return switch (this) {
      case ABSOLUTE_NOISE_LEVEL -> false;
      case FACTOR_OF_LOWEST_SIGNAL, FACTOR_OF_LOWEST_SIGNAL_IMS -> true;
    };
  }

  /**
   * The IMS detector calibrates on the whole file, so it cannot run during import.
   *
   * @return the option to use for mass detection during import
   */
  public @NotNull MassDetectorWizardOptions forImport() {
    return switch (this) {
      case ABSOLUTE_NOISE_LEVEL, FACTOR_OF_LOWEST_SIGNAL -> this;
      case FACTOR_OF_LOWEST_SIGNAL_IMS -> FACTOR_OF_LOWEST_SIGNAL;
    };
  }

  public ValueWithParameters<MassDetectors> createMassDetectorParameters(double noise) {
    return switch (this) {
      case ABSOLUTE_NOISE_LEVEL -> createAutoMassDetector(noise);
      case FACTOR_OF_LOWEST_SIGNAL -> createFactorOfLowestMassDetector(noise);
      case FACTOR_OF_LOWEST_SIGNAL_IMS -> createFactorOfLowestImsMassDetector(noise);
    };
  }

  /**
   * @param noiseFactor factor of the accumulation-time calibrated lowest signal
   * @return the IMS factor of lowest detector with its parameters
   */
  private @NotNull ValueWithParameters<MassDetectors> createFactorOfLowestImsMassDetector(
      final double noiseFactor) {
    final ParameterSet param = MassDetectors.FACTOR_OF_LOWEST_IMS.getModuleParameters()
        .cloneParameterSet();
    param.setParameter(FactorOfLowestImsMassDetectorParameters.noiseFactor, noiseFactor);
    return new ValueWithParameters<>(MassDetectors.FACTOR_OF_LOWEST_IMS, param);
  }

  private ValueWithParameters<MassDetectors> createAutoMassDetector(double noise) {
    ParameterSet param = MassDetectors.AUTO.getModuleParameters().cloneParameterSet();
    param.setParameter(AutoMassDetectorParameters.noiseLevel, noise);
    return new ValueWithParameters<>(MassDetectors.AUTO, param);
  }

  private ValueWithParameters<MassDetectors> createFactorOfLowestMassDetector(double noise) {
    ParameterSet param = MassDetectors.FACTOR_OF_LOWEST.getModuleParameters();
    param.setParameter(FactorOfLowestMassDetectorParameters.noiseFactor, noise);
    return new ValueWithParameters<>(MassDetectors.FACTOR_OF_LOWEST, param);
  }
}
