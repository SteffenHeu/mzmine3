package io.github.mzmine.modules.io.export_rawdata_mzml;

import io.github.mzmine.datamodel.Frame;
import io.github.mzmine.datamodel.MassSpectrumType;
import io.github.mzmine.datamodel.Scan;
import io.github.mzmine.datamodel.data_access.EfficientDataAccess.ScanDataType;
import io.github.mzmine.util.exceptions.MissingMassListException;
import java.util.Arrays;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** Arrays of one mzML spectrum, kept in acquisition (mobility bin) order. */
record MzMLPeaks(double @NotNull [] mz, double @NotNull [] intensity, double @Nullable [] mobility,
                 @NotNull MassSpectrumType type) {

  /**
   * @param frame frame containing the mobility scans
   * @param source selected signal representation
   * @return number of mobility-resolved points in the combined spectrum
   */
  static int mobilityPointCount(@NotNull final Frame frame, @NotNull final ScanDataType source) {
    return switch (source) {
      case RAW -> frame.getTotalMobilityScanRawDataPoints();
      case MASS_LIST -> frame.getTotalMobilityScanMassListDataPoints();
    };
  }

  /**
   * @param scan ordinary spectrum or IMS frame
   * @param source source of paired m/z and intensity values
   * @return the selected signals and, for a frame, one mobility coordinate per signal
   */
  static @NotNull MzMLPeaks of(@NotNull final Scan scan, @NotNull final ScanDataType source) {
    final boolean massList = source == ScanDataType.MASS_LIST;
    if (scan instanceof Frame frame) {
      final var storage = frame.getMobilityScanStorage();
      final int count = mobilityPointCount(frame, source);
      final double[] mz = new double[count];
      final double[] intensity = new double[count];
      final double[] mobility = new double[count];
      if (massList) {
        storage.getAllMassListMzValues(mz);
        storage.getAllMassListIntensityValues(intensity);
      } else {
        storage.getAllRawMobilityScanMzValues(mz);
        storage.getAllRawMobilityScanIntensityValues(intensity);
      }
      int offset = 0;
      for (int i = 0; i < frame.getNumberOfMobilityScans(); i++) {
        final int length = massList ? storage.getNumberOfMassListDatapoints(i)
            : storage.getNumberOfRawDatapoints(i);
        Arrays.fill(mobility, offset, offset + length, frame.getMobilityForMobilityScanNumber(i));
        offset += length;
      }
      return new MzMLPeaks(mz, intensity, mobility,
          massList ? MassSpectrumType.CENTROIDED : storage.getSpectrumType());
    }
    final var spectrum = massList ? scan.getMassList() : scan;
    if (spectrum == null) {
      throw new MissingMassListException(scan);
    }
    final int n = spectrum.getNumberOfDataPoints();
    return new MzMLPeaks(spectrum.getMzValues(new double[n]), spectrum.getIntensityValues(new double[n]),
        null, massList ? MassSpectrumType.CENTROIDED : scan.getSpectrumType());
  }
}
