package io.github.mzmine.modules.io.export_rawdata_mzml;

import com.google.common.collect.Range;
import com.google.common.io.CountingOutputStream;
import io.github.mzmine.datamodel.Frame;
import io.github.mzmine.datamodel.MobilityType;
import io.github.mzmine.datamodel.RawDataFile;
import io.github.mzmine.datamodel.Scan;
import io.github.mzmine.datamodel.data_access.EfficientDataAccess.ScanDataType;
import io.github.mzmine.datamodel.impl.MSnInfoImpl;
import io.github.mzmine.datamodel.msms.ActivationMethod;
import io.github.mzmine.datamodel.msms.DDAMsMsInfo;
import io.github.mzmine.datamodel.msms.IonMobilityMsMsInfo;
import io.github.mzmine.datamodel.msms.MsMsInfo;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleConsumer;
import java.util.zip.DeflaterOutputStream;
import javax.xml.stream.XMLOutputFactory;
import javax.xml.stream.XMLStreamException;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** Streaming indexed mzML 1.1 export. Only one spectrum or packed mobility frame is buffered. */
final class MzMLWriter extends MzMLExportXml {

  private static final String MZ = "MS:1000040";
  private static final String COUNTS = "MS:1000131";
  private final CountingOutputStream bytes;
  private final MessageDigest digest;
  private final IdentityHashMap<Scan, String> spectrumIds = new IdentityHashMap<>();

  MzMLWriter(@NotNull final OutputStream out) throws XMLStreamException, NoSuchAlgorithmException {
    this(out, MessageDigest.getInstance("SHA-1"));
  }

  private MzMLWriter(@NotNull final OutputStream out, @NotNull final MessageDigest digest)
      throws XMLStreamException {
    this(new CountingOutputStream(new DigestOutputStream(out, digest)), digest);
  }

  private MzMLWriter(@NotNull final CountingOutputStream out, @NotNull final MessageDigest digest)
      throws XMLStreamException {
    super(XMLOutputFactory.newDefaultFactory().createXMLStreamWriter(out, "UTF-8"));
    bytes = out;
    this.digest = digest;
  }

  /**
   * @param file source acquisition
   * @param source signal representation to export
   * @param canceled returns true to abandon the temporary output
   * @param progress receives the fraction of selected spectra written
   */
  void write(@NotNull final RawDataFile file, @NotNull final ScanDataType source,
      @NotNull final BooleanSupplier canceled, @NotNull final DoubleConsumer progress)
      throws XMLStreamException, IOException {
    try {
      final List<Scan> scans = new ArrayList<>(file.getNumOfScans());
      for (final Scan scan : file.getScans()) {
        if (canceled.getAsBoolean()) {
          return;
        }
        if (scan instanceof Frame frame && MzMLPeaks.mobilityPointCount(frame, source) == 0) {
          // PASEF acquisitions remain unsupported even if their fragment frames have no peaks.
          framePrecursor(frame);
          continue;
        }
        scans.add(scan);
      }
      if (scans.isEmpty()) {
        throw new IllegalArgumentException("No spectra to export for " + file.getName()
            + " with the selected spectral data.");
      }
      final long[] offsets = new long[scans.size()];
      final var numbers = HashSet.<Integer>newHashSet(scans.size());
      final boolean useScanNumbers = scans.stream().mapToInt(Scan::getScanNumber)
          .allMatch(n -> n >= 0 && numbers.add(n));
      for (int i = 0; i < scans.size(); i++) {
        final Scan scan = scans.get(i);
        spectrumIds.put(scan, "scan=" + (useScanNumbers ? scan.getScanNumber() : i + 1));
      }
      xml.writeStartDocument("UTF-8", "1.0");
      start("indexedmzML");
      xml.writeDefaultNamespace("http://psi.hupo.org/ms/mzml");
      start("mzML", "id", "mzmine_run", "version", "1.1.0");
      new MzMLExportHeader(xml).write(file, source, scans);
      start("spectrumList", "count", Integer.toString(scans.size()), "defaultDataProcessingRef", "export");
      for (int i = 0; i < scans.size(); i++) {
        if (canceled.getAsBoolean()) {
          return;
        }
        final Scan scan = scans.get(i);
        offsets[i] = offset();
        spectrum(scan, i, source);
        progress.accept((i + 1d) / scans.size());
      }
      end();
      end();
      end();
      final long index = offset();
      start("indexList", "count", "1");
      start("index", "name", "spectrum");
      for (int i = 0; i < scans.size(); i++) {
        start("offset", "idRef", spectrumIds.get(scans.get(i)));
        xml.writeCharacters(Long.toString(offsets[i]));
        end();
      }
      end();
      end();
      start("indexListOffset");
      xml.writeCharacters(Long.toString(index));
      end();
      start("fileChecksum");
      // The checksum covers all bytes through the fileChecksum opening tag.
      xml.writeCharacters("");
      xml.flush();
      xml.writeCharacters(HexFormat.of().formatHex(digest.digest()));
      end();
      end();
      xml.writeEndDocument();
    } finally {
      xml.close();
    }
  }

  /** @return byte position of the next start tag, including all UTF-8 header bytes */
  private long offset() throws XMLStreamException {
    xml.writeCharacters("\n");
    xml.flush();
    return bytes.getCount();
  }

  /**
   * @param scan source scan or mobility frame
   * @param index zero-based spectrum index in the file
   * @param source selected signal representation
   */
  private void spectrum(@NotNull final Scan scan, final int index, @NotNull final ScanDataType source)
      throws XMLStreamException, IOException {
    final MsMsInfo info = scan instanceof Frame frame ? framePrecursor(frame) : scan.getMsMsInfo();
    final MzMLPeaks peaks = MzMLPeaks.of(scan, source);
    final int n = peaks.mz().length;
    start("spectrum", "id", spectrumIds.get(scan), "index", Integer.toString(index), "defaultArrayLength",
        Integer.toString(n));
    cv(scan.getMSLevel() == 1 ? "MS:1000579" : "MS:1000580");
    cv("MS:1000511", scan.getMSLevel(), null);
    switch (peaks.type()) {
      case CENTROIDED -> cv("MS:1000127");
      case PROFILE, THRESHOLDED -> cv("MS:1000128");
      case ANY, MIXED -> throw new IllegalArgumentException("Unspecified spectrum type in " + scan);
    }
    switch (scan.getPolarity()) {
      case POSITIVE -> cv("MS:1000130");
      case NEGATIVE -> cv("MS:1000129");
      case ANY, NEUTRAL, UNKNOWN -> { }
    }
    if (n > 0) {
      double min = peaks.mz()[0];
      double max = min;
      double tic = 0;
      int base = 0;
      for (int i = 0; i < n; i++) {
        min = Math.min(min, peaks.mz()[i]);
        max = Math.max(max, peaks.mz()[i]);
        tic += peaks.intensity()[i];
        if (peaks.intensity()[i] > peaks.intensity()[base]) {
          base = i;
        }
      }
      cv("MS:1000528", min, MZ);
      cv("MS:1000527", max, MZ);
      cv("MS:1000504", peaks.mz()[base], MZ);
      cv("MS:1000505", peaks.intensity()[base], COUNTS);
      cv("MS:1000285", tic, COUNTS);
    }
    start("scanList", "count", "1");
    cv("MS:1000795");
    start("scan");
    cv("MS:1000016", scan.getRetentionTime(), "UO:0000031");
    if (!scan.getScanDefinition().isBlank()) {
      cv("MS:1000512", scan.getScanDefinition(), null);
    }
    if (scan.hasInjectionTime()) {
      cv("MS:1000927", scan.getInjectionTime(), "UO:0000028");
    }
    final Range<Double> range = scan.getScanningMZRange();
    if (range != null) {
      start("scanWindowList", "count", "1");
      start("scanWindow");
      cv("MS:1000501", range.lowerEndpoint(), MZ);
      cv("MS:1000500", range.upperEndpoint(), MZ);
      end();
      end();
    }
    end();
    end();
    if (info != null) {
      final List<? extends MsMsInfo> stages = info instanceof MSnInfoImpl msn ? msn.getPrecursors()
          : List.of(info);
      start("precursorList", "count", Integer.toString(stages.size()));
      for (final var stage : stages) {
        precursor(stage, stages.size() > 1);
      }
      end();
    }
    start("binaryDataArrayList", "count", peaks.mobility() == null ? "2" : "3");
    binary("MS:1000514", MZ, peaks.mz());
    binary("MS:1000515", COUNTS, peaks.intensity());
    if (scan instanceof Frame frame) {
      switch (frame.getMobilityType()) {
        case TIMS -> binary("MS:1003008", "MS:1002814", peaks.mobility());
        case TRAVELING_WAVE, SLIM, DRIFT_TUBE -> binary("MS:1003153", "UO:0000028", peaks.mobility());
        case FAIMS, NONE, OTHER, MIXED ->
            throw new IllegalArgumentException("Unsupported mobility unit in " + frame);
      }
    }
    end();
    end();
  }

  /**
   * @param frame frame to check for mobility-dependent isolation
   * @return frame-wide precursor, or null for a frame without precursor metadata
   */
  private static @Nullable MsMsInfo framePrecursor(@NotNull final Frame frame) {
    final var events = frame.getImsMsMsInfos();
    final String definition = frame.getScanDefinition().toUpperCase(Locale.ROOT);
    if (frame.getMobilityType() == MobilityType.TIMS && (definition.contains("PASEF")
        || definition.contains(" - DIA FRAME #") || definition.contains(" - PRM FRAME #"))) {
      throw new IllegalArgumentException("PASEF mzML export is unsupported: " + frame);
    }
    if (events.isEmpty()) {
      return frame.getMsMsInfo();
    }
    IonMobilityMsMsInfo first = null;
    for (final var event : events) {
      // Older frames can contain both an unbound isolation and a copy linked to this frame.
      final var bound = event.getMsMsFrame() == null ? event.createCopy() : event;
      if (bound != event) {
        bound.setMsMsScan(frame);
      }
      final var bins = event.getSpectrumNumberRange();
      if ((first != null && !first.equals(bound)) || (bins != null && !(bins.contains(0)
          && bins.contains(frame.getNumberOfMobilityScans() - 1)))) {
        throw new IllegalArgumentException("Cannot export mobility-dependent precursor isolation: " + frame);
      }
      first = bound;
    }
    return first;
  }

  /**
   * @param info one stage of precursor isolation and activation
   * @param multiStage whether to include the precursor stage for MSn reconstruction
   */
  private void precursor(@NotNull final MsMsInfo info, final boolean multiStage) throws XMLStreamException {
    start("precursor");
    final DDAMsMsInfo dda = info instanceof DDAMsMsInfo d ? d : null;
    final String parentId = dda == null ? null : spectrumIds.get(dda.getParentScan());
    if (parentId != null) {
      xml.writeAttribute("spectrumRef", parentId);
    }
    final Range<Double> window = info.getIsolationWindow();
    if (window != null || multiStage) {
      start("isolationWindow");
      if (window != null) {
        final double target = dda != null && window.contains(dda.getIsolationMz()) ? dda.getIsolationMz()
            : (window.lowerEndpoint() + window.upperEndpoint()) / 2;
        cv("MS:1000827", target, MZ);
        cv("MS:1000828", target - window.lowerEndpoint(), MZ);
        cv("MS:1000829", window.upperEndpoint() - target, MZ);
      }
      if (multiStage) {
        user("ms level", info.getMsLevel() - 1);
      }
      end();
    }
    if (dda != null) {
      start("selectedIonList", "count", "1");
      start("selectedIon");
      cv("MS:1000744", dda.getIsolationMz(), MZ);
      if (dda.getPrecursorCharge() != null && dda.getPrecursorCharge() != 0) {
        cv("MS:1000041", dda.getPrecursorCharge(), null);
      }
      end();
      end();
    }
    start("activation");
    final ActivationMethod method = info.getActivationMethod();
    switch (method) {
      case CID -> cv("MS:1000133");
      case HCD -> cv("MS:1000422");
      case ECD -> cv("MS:1000250");
      case ETD -> cv("MS:1000598");
      case ETHCD -> cv("MS:1002631");
      case EAD -> cv("MS:1003294");
      case UVPD -> cv("MS:1003246");
      case UNKNOWN -> { }
      case null -> { }
    }
    if (info.getActivationEnergy() != null) {
      // The model retains only the number for collision energy (absolute or normalized).
      final boolean electronBeam = method == ActivationMethod.EAD;
      cv(electronBeam ? "MS:1003410" : "MS:1000045", info.getActivationEnergy(),
          electronBeam ? "UO:0000266" : null);
    }
    end();
    end();
  }

  /**
   * @param type accession for the array quantity
   * @param unit accession for its unit
   * @param values values to encode as little-endian 64-bit floats with zlib compression
   */
  private void binary(@NotNull final String type, @NotNull final String unit, final double @NotNull [] values)
      throws XMLStreamException, IOException {
    final var bytes = new ByteArrayOutputStream();
    try (final var compressed = new DeflaterOutputStream(bytes)) {
      final var chunk = ByteBuffer.allocate(8192).order(ByteOrder.LITTLE_ENDIAN);
      for (final double value : values) {
        if (!chunk.hasRemaining()) {
          compressed.write(chunk.array());
          chunk.clear();
        }
        chunk.putDouble(value);
      }
      compressed.write(chunk.array(), 0, chunk.position());
    }
    final String encoded = Base64.getEncoder().encodeToString(bytes.toByteArray());
    start("binaryDataArray", "encodedLength", Integer.toString(encoded.length()));
    cv("MS:1000523");
    cv("MS:1000574");
    cv(type, null, unit);
    start("binary");
    xml.writeCharacters(encoded);
    end();
    end();
  }
}
