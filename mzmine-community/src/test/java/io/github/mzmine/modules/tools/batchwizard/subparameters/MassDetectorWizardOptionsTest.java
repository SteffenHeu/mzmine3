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
import io.github.mzmine.modules.dataprocessing.featdet_massdetection.tims.FactorOfLowestImsMassDetectorParameters;
import io.github.mzmine.modules.io.import_rawdata_all.AdvancedSpectraImportParameters;
import io.github.mzmine.parameters.parametertypes.selectors.ScanSelection;
import java.util.List;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class MassDetectorWizardOptionsTest {

  @Test
  void imsOptionCreatesImsDetectorButImportsWithSpectrumLocalDetector() {
    final var md = MassDetectorWizardOptions.FACTOR_OF_LOWEST_SIGNAL_IMS.createMassDetectorParameters(
        5d);
    Assertions.assertEquals(MassDetectors.FACTOR_OF_LOWEST_IMS, md.value());
    Assertions.assertEquals(5d,
        md.parameters().getValue(FactorOfLowestImsMassDetectorParameters.noiseFactor));
    // the shared default parameters stay untouched
    Assertions.assertNotSame(MassDetectors.FACTOR_OF_LOWEST_IMS.getModuleParameters(),
        md.parameters());

    final var importParams = AdvancedSpectraImportParameters.create(
        MassDetectorWizardOptions.FACTOR_OF_LOWEST_SIGNAL_IMS, 5d, 2.5d, null,
        ScanSelection.ALL_SCANS, true);
    for (final var option : List.of(AdvancedSpectraImportParameters.msMassDetection,
        AdvancedSpectraImportParameters.ms2MassDetection)) {
      Assertions.assertEquals(MassDetectors.FACTOR_OF_LOWEST,
          importParams.getParameter(option).getEmbeddedParameter().getValue());
    }
  }
}
