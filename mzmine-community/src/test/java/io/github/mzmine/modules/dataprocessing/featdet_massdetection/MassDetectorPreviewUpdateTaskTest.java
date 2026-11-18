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

package io.github.mzmine.modules.dataprocessing.featdet_massdetection;

import io.github.mzmine.datamodel.Frame;
import io.github.mzmine.datamodel.MobilityScan;
import io.github.mzmine.modules.visualization.spectra.simplespectra.SpectraPlot;
import io.github.mzmine.modules.visualization.spectra.simplespectra.SpectraVisualizerTab;
import io.github.mzmine.modules.visualization.spectra.simplespectra.datasets.MassListDataSet;
import java.util.List;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

class MassDetectorPreviewUpdateTaskTest {

  @Test
  void plotsSelectedMobilityScanFromFrameResult() {
    final var frame = Mockito.mock(Frame.class);
    final var scan = Mockito.mock(MobilityScan.class);
    final var scans = List.of(Mockito.mock(MobilityScan.class), scan);
    Mockito.when(scan.getFrame()).thenReturn(frame);
    Mockito.when(scan.getMobilityScanNumber()).thenReturn(1);
    Mockito.when(frame.getMobilityScans()).thenReturn(scans);
    final var detector = Mockito.mock(MassDetector.class);
    Mockito.when(detector.getMobilityScanMassValues(scans))
        .thenReturn(List.of(new double[][]{{100}, {10}}, new double[][]{{200}, {20}}));
    final var plot = Mockito.mock(SpectraPlot.class);
    final var task = new MassDetectorPreviewUpdateTask(plot, detector, null, scan);
    task.process();
    Mockito.verifyNoInteractions(plot);
    task.updateGuiModel();
    final var dataset = ArgumentCaptor.forClass(MassListDataSet.class);
    Mockito.verify(plot).addDataSet(dataset.capture(), Mockito.eq(SpectraVisualizerTab.peaksColor),
        Mockito.eq(false), Mockito.eq(true));
    Assertions.assertEquals(200d, dataset.getValue().getXValue(0, 0));
    Assertions.assertEquals(20d, dataset.getValue().getYValue(0, 0));
  }
}
