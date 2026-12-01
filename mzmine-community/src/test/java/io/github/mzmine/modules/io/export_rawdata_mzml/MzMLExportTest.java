package io.github.mzmine.modules.io.export_rawdata_mzml;

import com.google.common.collect.Range;
import io.github.mzmine.datamodel.Frame;
import io.github.mzmine.datamodel.MassSpectrumType;
import io.github.mzmine.datamodel.MobilityType;
import io.github.mzmine.datamodel.PolarityType;
import io.github.mzmine.datamodel.RawDataFile;
import io.github.mzmine.datamodel.Scan;
import io.github.mzmine.datamodel.data_access.EfficientDataAccess.ScanDataType;
import io.github.mzmine.datamodel.features.rawfiletypes.InstrumentModelType;
import io.github.mzmine.datamodel.features.rawfiletypes.SampleNameType;
import io.github.mzmine.datamodel.features.rawfiletypes.IonSourcesType;
import io.github.mzmine.datamodel.features.rawfiletypes.SourceFileSha1Type;
import io.github.mzmine.datamodel.impl.BuildingMobilityScan;
import io.github.mzmine.datamodel.impl.DDAMsMsInfoImpl;
import io.github.mzmine.datamodel.impl.DIAImsMsMsInfoImpl;
import io.github.mzmine.datamodel.impl.PasefMsMsInfoImpl;
import io.github.mzmine.datamodel.impl.SimpleFrame;
import io.github.mzmine.datamodel.impl.SimpleScan;
import io.github.mzmine.datamodel.impl.masslist.SimpleMassList;
import io.github.mzmine.datamodel.msms.ActivationMethod;
import io.github.mzmine.datamodel.msms.DDAMsMsInfo;
import io.github.mzmine.datamodel.msms.DIAMsMsInfoImpl;
import io.github.mzmine.gui.DesktopService;
import io.github.mzmine.gui.HeadLessDesktop;
import io.github.mzmine.main.MZmineCore;
import io.github.mzmine.parameters.parametertypes.selectors.RawDataFilesSelection;
import io.github.mzmine.project.ProjectService;
import io.github.mzmine.project.impl.IMSRawDataFileImpl;
import io.github.mzmine.project.impl.RawDataFileImpl;
import io.github.mzmine.taskcontrol.Task;
import io.github.mzmine.taskcontrol.TaskStatus;
import io.github.mzmine.util.ExitCode;
import io.mzio.mzmine.startup.MZmineCoreArgumentParser;
import io.mzio.users.user.CurrentUserService;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import javax.xml.xpath.XPathFactory;
import javax.xml.xpath.XPathNodes;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.xml.sax.InputSource;
import testutils.MZmineTestUtil;

class MzMLExportTest {

  @TempDir
  Path temp;

  @BeforeAll
  static void init() throws Exception {
    DesktopService.setDesktop(new HeadLessDesktop());
    MZmineCore.getInstance().startUp(new MZmineCoreArgumentParser(new String[]{"-r"}));
  }

  @AfterEach
  void clean() {
    MZmineTestUtil.cleanProject();
  }

  @ParameterizedTest
  @EnumSource(ScanDataType.class)
  void asymmetricDdaAndDiaWindows(@NotNull final ScanDataType source) throws Exception {
    final var file = new RawDataFileImpl("acquisition", null, null);
    file.setStartTimeStamp(LocalDateTime.of(2026, 1, 21, 10, 12));
    file.getFileMetadata().set(InstrumentModelType.class, "instrument A&B");
    file.getFileMetadata().set(SampleNameType.class, "Blutplasma μ");
    file.getFileMetadata().set(IonSourcesType.class, List.of("electrospray ionization"));
    file.getFileMetadata().set(SourceFileSha1Type.class, "a7bf52e6b4cc2739fb0b692fef6a27bb90c4f2ac");
    final var narrow = Range.closed(498.5, 500.5);
    final var wide = Range.closed(600d, 650d);
    final var dda = new DDAMsMsInfoImpl(500d, 2, 22f, null, null, 2, ActivationMethod.CID, narrow);
    final var dia = new DIAMsMsInfoImpl(30f, null, 2, ActivationMethod.CID, wide);
    for (final var info : List.of(dda, dia)) {
      final int n = file.getNumOfScans() + 1;
      // Source scan numbers can repeat across functions. The mzML index must still be unique.
      final var scan = new SimpleScan(file, 7, 2, n, info, new double[]{100, 101}, new double[]{2, 7},
          MassSpectrumType.PROFILE, PolarityType.NEGATIVE, "filter & " + n, Range.closed(80d, 900d), 8f);
      scan.addMassList(n == 1 ? new SimpleMassList(null, new double[]{101.25}, new double[]{6})
          : new SimpleMassList(null, new double[0], new double[0]));
      file.addScan(scan);
    }
    final Path output = temp.resolve("scans.mzML");
    final var read = roundTrip(file, source, output);
    final var xpath = XPathFactory.newDefaultInstance().newXPath();
    Assertions.assertEquals("2", xpath.evaluate(
        "count(//*[@accession='MS:1000045' and not(@unitAccession or @unitName or @unitCvRef)])",
        new InputSource(output.toUri().toString())));
    final var first = read.getScan(0);
    final var precursor = Assertions.assertInstanceOf(DDAMsMsInfo.class, first.getMsMsInfo());
    Assertions.assertEquals(narrow, precursor.getIsolationWindow());
    Assertions.assertEquals(500d, precursor.getIsolationMz());
    Assertions.assertEquals(2, precursor.getPrecursorCharge());
    Assertions.assertEquals(22f, precursor.getActivationEnergy());
    Assertions.assertEquals(ActivationMethod.CID, precursor.getActivationMethod());
    Assertions.assertEquals(wide, Assertions.assertInstanceOf(DIAMsMsInfoImpl.class, read.getScan(1).getMsMsInfo()).getIsolationWindow());
    Assertions.assertEquals(source == ScanDataType.RAW ? 2 : 0, read.getScan(1).getNumberOfDataPoints());
    Assertions.assertEquals(8f, first.getInjectionTime());
    Assertions.assertEquals(PolarityType.NEGATIVE, first.getPolarity());
    Assertions.assertEquals(Range.closed(80d, 900d), first.getScanningMZRange());
    Assertions.assertEquals("filter & 1", first.getScanDefinition());
    Assertions.assertEquals(file.getStartTimeStamp(), read.getStartTimeStamp());
    Assertions.assertEquals("instrument A&B", read.getFileMetadata().get(InstrumentModelType.class));
    Assertions.assertEquals("Blutplasma μ", read.getFileMetadata().get(SampleNameType.class));
    Assertions.assertEquals(file.getFileMetadata().get(IonSourcesType.class), read.getFileMetadata().get(IonSourcesType.class));
    Assertions.assertEquals(file.getFileMetadata().get(SourceFileSha1Type.class), read.getFileMetadata().get(SourceFileSha1Type.class));
    final boolean raw = source == ScanDataType.RAW;
    Assertions.assertEquals(raw ? MassSpectrumType.PROFILE : MassSpectrumType.CENTROIDED, first.getSpectrumType());
    Assertions.assertArrayEquals(raw ? new double[]{100, 101} : new double[]{101.25}, first.getMzValues(new double[first.getNumberOfDataPoints()]));
    Assertions.assertArrayEquals(raw ? new double[]{2, 7} : new double[]{6}, first.getIntensityValues(new double[first.getNumberOfDataPoints()]));
  }

  @ParameterizedTest
  @CsvSource({"RAW,true", "MASS_LIST,true", "RAW,false", "MASS_LIST,false"})
  void frameWideTimsIsolation(@NotNull final ScanDataType source, final boolean broadband)
      throws Exception {
    final String mode = broadband ? "BROADBAND_CID" : "AUTO_MSMS";
    final var file = new IMSRawDataFileImpl(mode, null, null);
    final var range = Range.closed(90d, 900d);
    final var window = broadband ? range : Range.closed(149.5, 151d);
    final Float injectionTime = broadband ? null : 12.5f;
    final var frame = new SimpleFrame(file, 1, 2, 1.5f, new double[]{999}, new double[]{999},
        MassSpectrumType.CENTROIDED, PolarityType.POSITIVE, "TIMS - " + mode + " Frame #1", range,
        MobilityType.TIMS, null, injectionTime);
    frame.setMobilities(new double[]{1.5, 1.2});
    frame.setMobilityScans(List.of(
        new BuildingMobilityScan(0, new double[]{110, 150}, new double[]{2, 7}, MassSpectrumType.CENTROIDED),
        new BuildingMobilityScan(1, new double[]{120}, new double[]{5}, MassSpectrumType.CENTROIDED)), false);
    frame.getMobilityScanStorage().setMassLists(null, List.of(new double[][]{{150}, {6}}, new double[][]{{120}, {4}}));
    frame.addImsMsMsInfo(broadband ? new DIAImsMsMsInfoImpl(Range.closed(0, 1), 35f, frame, window)
        : new PasefMsMsInfoImpl(150d, Range.closed(0, 1), 2f, 2, null, frame, window));
    file.addScan(frame);
    final var result = Assertions.assertInstanceOf(Frame.class,
        roundTrip(file, source, temp.resolve(mode + ".mzML")).getScan(0));
    Assertions.assertEquals(injectionTime, result.getInjectionTime());
    Assertions.assertEquals(1, result.getImsMsMsInfos().size());
    final var info = result.getImsMsMsInfos().iterator().next();
    if (broadband) {
      Assertions.assertInstanceOf(DIAImsMsMsInfoImpl.class, info);
    } else {
      final var dda = Assertions.assertInstanceOf(DDAMsMsInfo.class, info);
      Assertions.assertEquals(150d, dda.getIsolationMz());
      Assertions.assertEquals(2, dda.getPrecursorCharge());
    }
    Assertions.assertEquals(window, info.getIsolationWindow());
    Assertions.assertEquals(Range.closed(0, 1), info.getSpectrumNumberRange());
    Assertions.assertEquals(broadband ? 35f : 2f, info.getActivationEnergy());
    Assertions.assertEquals(MobilityType.TIMS, result.getMobilityType());
    Assertions.assertEquals(2, result.getNumberOfMobilityScans());
    Assertions.assertEquals(1.5, result.getMobilityForMobilityScanNumber(0));
    Assertions.assertEquals(1.2, result.getMobilityForMobilityScanNumber(1));
    Assertions.assertEquals(source == ScanDataType.RAW ? 110d : 150d, result.getMobilityScan(0).getMzValue(0));
    Assertions.assertEquals(source == ScanDataType.RAW ? 5d : 4d, result.getMobilityScan(1).getIntensityValue(0));
  }

  @Test
  void skipsFramesWithEmptyMobilityMassLists() throws Exception {
    final var file = new IMSRawDataFileImpl("mobility", null, null);
    final Path output = temp.resolve("mass-lists.mzML");
    addFrameWithMassList(file, 1, new double[2][0]);
    addFrameWithMassList(file, 2, new double[][]{{101}, {4}});
    final var read = roundTrip(file, ScanDataType.MASS_LIST, output);
    Assertions.assertEquals(1, read.getNumOfScans());
    final var frame = Assertions.assertInstanceOf(Frame.class, read.getScan(0));
    Assertions.assertEquals(2f, frame.getRetentionTime());
    Assertions.assertEquals(101d, frame.getMobilityScan(0).getMzValue(0));
    final var xpath = XPathFactory.newDefaultInstance().newXPath();
    Assertions.assertEquals("1", xpath.evaluate(
        "count(//*[local-name()='spectrum' and @id='scan=2' and @index='0' and @defaultArrayLength='1'])",
        new InputSource(output.toUri().toString())));
  }

  @Test
  void preservesDestinationWhenAllMobilityMassListsAreEmpty() throws Exception {
    final var file = new IMSRawDataFileImpl("mobility", null, null);
    addFrameWithMassList(file, 1, new double[2][0]);
    final Path output = Files.writeString(temp.resolve("output.mzML"), "existing");
    final var task = new MzMLExportTask(file, output.toFile(), ScanDataType.MASS_LIST, Instant.now());
    task.run();
    Assertions.assertEquals(TaskStatus.ERROR, task.getStatus());
    Assertions.assertTrue(task.getErrorMessage().contains("No spectra to export"));
    Assertions.assertEquals("existing", Files.readString(output));
  }

  /**
   * @param file destination for the test frame
   * @param id source frame number and retention time
   * @param massList m/z and intensity arrays for the single mobility scan
   */
  private static void addFrameWithMassList(@NotNull final IMSRawDataFileImpl file, final int id,
      final double @NotNull [][] massList) {
    final var frame = new SimpleFrame(file, id, 1, id, new double[]{999}, new double[]{1},
        MassSpectrumType.CENTROIDED, PolarityType.POSITIVE, "", Range.closed(50d, 1000d),
        MobilityType.TIMS, null, null);
    frame.setMobilities(new double[]{1.2});
    frame.setMobilityScans(List.of(new BuildingMobilityScan(0, new double[]{100}, new double[]{7},
        MassSpectrumType.CENTROIDED)), false);
    frame.getMobilityScanStorage().setMassLists(null, List.<double[][]>of(massList));
    file.addScan(frame);
  }

  @Test
  void failedMassListExportPreservesDestination() throws Exception {
    final var file = new RawDataFileImpl("profile", null, null);
    file.addScan(new SimpleScan(file, 1, 1, 1f, null, new double[]{50}, new double[]{12},
        MassSpectrumType.PROFILE, PolarityType.POSITIVE, "", null));
    ProjectService.getProject().addFile(file);
    final var parameters = new MzMLExportParameters().cloneParameterSet();
    parameters.setParameter(MzMLExportParameters.spectra, ScanDataType.MASS_LIST);
    parameters.handleLoadedParameters(Map.of(), 1);
    Assertions.assertEquals(ScanDataType.RAW, parameters.getValue(MzMLExportParameters.spectra));
    parameters.setParameter(MzMLExportParameters.spectra, ScanDataType.MASS_LIST);
    parameters.setParameter(MzMLExportParameters.dataFiles, new RawDataFilesSelection(new RawDataFile[]{file}));
    parameters.setParameter(MzMLExportParameters.fileName, temp.toFile());
    final Path output = Files.writeString(temp.resolve("profile.mzML"), "existing");
    final List<Task> tasks = new ArrayList<>();
    Assertions.assertEquals(ExitCode.OK, new MzMLExportModule().runModule(ProjectService.getProject(),
        parameters, tasks, Instant.now()));
    final Task task = tasks.getFirst();
    task.run();
    Assertions.assertEquals(TaskStatus.ERROR, task.getStatus());
    Assertions.assertTrue(task.getErrorMessage().contains("Missing mass list"), task.getErrorMessage());
    Assertions.assertEquals("existing", Files.readString(output));
  }

  @Test
  @DisabledOnOs(OS.MAC)
  void rejectsPasefBeforePublishingOutput() throws Exception {
    importFile("rawdatafiles/additional/lc-tims-ms-pasef-a.d");
    final var file = ProjectService.getProject().getCurrentRawDataFiles().getFirst();
    final Path output = temp.resolve("pasef.mzML");
    final var task = new MzMLExportTask(file, output.toFile(), ScanDataType.RAW, Instant.now());
    task.run();
    Assertions.assertEquals(TaskStatus.ERROR, task.getStatus());
    Assertions.assertTrue(task.getErrorMessage().contains("PASEF"), task.getErrorMessage());
    Assertions.assertFalse(Files.exists(output));
  }

  @ParameterizedTest
  @ValueSource(strings = {
      "rawdatafiles/additional/gc_orbi_profile_21scans.mzML",
      "rawdatafiles/additional/orbi_idx_msn.mzML",
      "rawdatafiles/additional/sciex_no_mz_range_cv.mzML",
      "rawdatafiles/integration_tests/mse/mse_20180205_0125.mzML"
  })
  void roundTripsRepositoryAcquisition(@NotNull final String input) throws Exception {
    importFile(input);
    final var file = ProjectService.getProject().getCurrentRawDataFiles().getFirst();
    final var read = roundTrip(file, ScanDataType.RAW, temp.resolve("export.mzML"));
    assertScanMetadata(file.getScans(), read.getScans());
  }

  @Test
  @EnabledOnOs(OS.WINDOWS)
  void exportsOnlyPopulatedAgilentFrames() throws Exception {
    importFile("rawdatafiles/additional/agilent/ImsSynth_AllIons.d");
    final var file = ProjectService.getProject().getCurrentRawDataFiles().getFirst();
    final Path output = temp.resolve("export.mzML");
    final var read = roundTrip(file, ScanDataType.RAW, output);
    final var frames = file.getScans().stream().map(Frame.class::cast).toList();
    final var populated = frames.stream().filter(f -> f.getTotalMobilityScanRawDataPoints() > 0).toList();
    final var lengths = XPathFactory.newDefaultInstance().newXPath().evaluateExpression(
        "//*[local-name()='spectrum']/@defaultArrayLength", new InputSource(output.toUri().toString()),
        XPathNodes.class);
    Assertions.assertTrue(populated.size() < frames.size());
    Assertions.assertEquals(populated.size(), lengths.size());
    for (int i = 0; i < populated.size(); i++) {
      Assertions.assertEquals(populated.get(i).getTotalMobilityScanRawDataPoints(),
          Integer.parseInt(lengths.get(i).getNodeValue()));
    }
    assertScanMetadata(populated, read.getScans());
  }

  /**
   * @param original scans in acquisition order
   * @param imported scans after mzML re-import
   */
  private static void assertScanMetadata(@NotNull final List<? extends Scan> original,
      @NotNull final List<? extends Scan> imported) {
    Assertions.assertEquals(original.size(), imported.size());
    for (int i = 0; i < original.size(); i++) {
      final var before = original.get(i);
      final var after = imported.get(i);
      Assertions.assertEquals(before.getMSLevel(), after.getMSLevel());
      Assertions.assertEquals(before.getRetentionTime(), after.getRetentionTime(), 1e-5);
      Assertions.assertEquals(before.getPolarity(), after.getPolarity());
      Assertions.assertEquals(before.getScanDefinition(), after.getScanDefinition());
      if (before instanceof Frame frame) {
        final var copy = Assertions.assertInstanceOf(Frame.class, after);
        Assertions.assertEquals(frame.getInjectionTime(), copy.getInjectionTime());
        for (final var expected : frame.getImsMsMsInfos()) {
          Assertions.assertTrue(copy.getImsMsMsInfos().stream().anyMatch(actual ->
              expected.getClass() == actual.getClass()
                  && Objects.equals(expected.getIsolationWindow(), actual.getIsolationWindow())
                  && Objects.equals(expected.getActivationEnergy(), actual.getActivationEnergy())
                  && (!(expected instanceof DDAMsMsInfo dda) || (actual instanceof DDAMsMsInfo readDda
                  && Math.abs(dda.getIsolationMz() - readDda.getIsolationMz()) < 1e-8
                  && Objects.equals(Objects.requireNonNullElse(dda.getPrecursorCharge(), 0),
                      Objects.requireNonNullElse(readDda.getPrecursorCharge(), 0))))),
              "Missing IMS isolation in frame " + frame.getFrameId());
        }
      } else if (before.getMsMsInfo() != null) {
        Assertions.assertNotNull(after.getMsMsInfo());
        Assertions.assertEquals(before.getMsMsInfo().getIsolationWindow(), after.getMsMsInfo().getIsolationWindow());
        Assertions.assertEquals(before.getMsMsInfo().getActivationEnergy(), after.getMsMsInfo().getActivationEnergy());
      }
    }
  }

  /** Exercises the same format detection and vendor delegation as a batch import. */
  private static void importFile(@NotNull final String path) throws InterruptedException {
    Assumptions.assumeTrue(CurrentUserService.isValid(), "Spectral import requires a signed-in mzmine test profile");
    MZmineTestUtil.importFiles(List.of(path), 600);
  }

  private static @NotNull RawDataFile roundTrip(@NotNull final RawDataFile file, @NotNull final ScanDataType source,
      @NotNull final Path output) throws Exception {
    final var task = new MzMLExportTask(file, output.toFile(), source, Instant.now());
    task.run();
    Assertions.assertEquals(TaskStatus.FINISHED, task.getStatus(), task.getErrorMessage());
    if (Files.size(output) < 1_000_000) {
      final byte[] bytes = Files.readAllBytes(output);
      final String ascii = new String(bytes, StandardCharsets.ISO_8859_1);
      final int checksum = ascii.indexOf("<fileChecksum>") + "<fileChecksum>".length();
      Assertions.assertEquals(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1")
          .digest(Arrays.copyOf(bytes, checksum))), ascii.substring(checksum, checksum + 40));
      final var offsets = Pattern.compile("<offset idRef=\"([^\"]+)\">(\\d+)</offset>").matcher(ascii);
      final var indexedIds = new HashSet<String>();
      while (offsets.find()) {
        Assertions.assertTrue(indexedIds.add(offsets.group(1)), "Duplicate spectrum ID in index");
        Assertions.assertTrue(ascii.startsWith("<spectrum id=\"" + offsets.group(1) + "\"", Integer.parseInt(offsets.group(2))));
      }
      final var xpath = XPathFactory.newDefaultInstance().newXPath();
      Assertions.assertEquals(Integer.toString(indexedIds.size()), xpath.evaluate(
          "string(//*[local-name()='spectrumList']/@count)", new InputSource(output.toUri().toString())));
    }
    MZmineTestUtil.cleanProject();
    importFile(output.toString());
    return ProjectService.getProject().getCurrentRawDataFiles().getFirst();
  }
}
