package io.github.mzmine.modules.io.export_rawdata_mzml;

import io.github.mzmine.datamodel.RawDataFile;
import io.github.mzmine.datamodel.Scan;
import io.github.mzmine.datamodel.data_access.EfficientDataAccess.ScanDataType;
import io.github.mzmine.datamodel.features.ModularDataModel;
import io.github.mzmine.datamodel.features.rawfiletypes.AcquisitionSoftwareType;
import io.github.mzmine.datamodel.features.rawfiletypes.AcquisitionSoftwareVersionType;
import io.github.mzmine.datamodel.features.rawfiletypes.CvTermType;
import io.github.mzmine.datamodel.features.rawfiletypes.DetectorsType;
import io.github.mzmine.datamodel.features.rawfiletypes.InstrumentModelType;
import io.github.mzmine.datamodel.features.rawfiletypes.InstrumentSerialNumberType;
import io.github.mzmine.datamodel.features.rawfiletypes.InstrumentVendorType;
import io.github.mzmine.datamodel.features.rawfiletypes.IonSourcesType;
import io.github.mzmine.datamodel.features.rawfiletypes.MassAnalyzersType;
import io.github.mzmine.datamodel.features.rawfiletypes.OperatorNameType;
import io.github.mzmine.datamodel.features.rawfiletypes.RawDataFileFormatType;
import io.github.mzmine.datamodel.features.rawfiletypes.SampleDescriptionType;
import io.github.mzmine.datamodel.features.rawfiletypes.SampleNameType;
import io.github.mzmine.datamodel.features.rawfiletypes.SourceFileSha1Type;
import io.github.mzmine.datamodel.features.types.DataType;
import io.github.mzmine.util.io.SemverVersionReader;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamWriter;
import org.jetbrains.annotations.NotNull;

/** Writes metadata retained on the raw file and opens its run. */
final class MzMLExportHeader extends MzMLExportXml {

  MzMLExportHeader(@NotNull final XMLStreamWriter xml) {
    super(xml);
  }

  /**
   * @param file source of the acquisition and instrument metadata
   * @param source selected processing state of the exported signals
   * @param scans spectra included in the exported run
   */
  void write(@NotNull final RawDataFile file, @NotNull final ScanDataType source,
      @NotNull final List<Scan> scans) throws XMLStreamException {
    final var meta = file.getFileMetadata();
    start("cvList", "count", "2");
    start("cv", "id", "MS", "fullName", "Proteomics Standards Initiative Mass Spectrometry Ontology",
        "URI", "https://purl.obolibrary.org/obo/ms.obo", "version", "4.2.18");
    end();
    start("cv", "id", "UO", "fullName", "Unit Ontology", "URI", "https://purl.obolibrary.org/obo/uo.obo");
    end();
    end();
    start("fileDescription");
    start("fileContent");
    final long ms1 = scans.stream().filter(scan -> scan.getMSLevel() == 1).count();
    if (ms1 > 0) {
      cv("MS:1000579");
    }
    if (scans.size() > ms1) {
      cv("MS:1000580");
    }
    cv("MS:1000776");
    end();
    final var path = file.getAbsoluteFilePath().toPath();
    start("sourceFileList", "count", "1");
    start("sourceFile", "id", "source", "name", file.getFileName(), "location",
        file.getAbsolutePath() == null ? "" : path.toAbsolutePath().getParent().toUri().toASCIIString());
    final var sourceType = meta.get(RawDataFileFormatType.class);
    final String format = switch (sourceType) {
      case MZML, MZML_GZIP, MZML_ZIP -> "MS:1000584";
      case MZXML -> "MS:1000566";
      case MZDATA -> "MS:1000564";
      case THERMO_RAW -> "MS:1000563";
      case WATERS_RAW, WATERS_RAW_IMS -> "MS:1000526";
      case SCIEX_WIFF -> "MS:1000562";
      case SCIEX_WIFF2 -> "MS:1003448";
      case BRUKER_TDF -> "MS:1002817";
      case BRUKER_TSF -> "MS:1003282";
      case BRUKER_BAF -> "MS:1000815";
      case AGILENT_D, AGILENT_D_IMS -> "MS:1001509";
      case SHIMADZU_LCD -> "MS:1003009";
      case MBI -> "MS:1001185";
      case ICPMSMS_CSV, NETCDF, IMZML -> null;
      case null -> null;
    };
    if (format != null) {
      cv(format);
    }
    final String sha1 = meta.get(SourceFileSha1Type.class);
    if (sha1 != null) {
      // The imported digest describes the acquisition source, possibly several conversions earlier.
      user("original acquisition source SHA-1", sha1);
    }
    end();
    end();
    final String operator = meta.get(OperatorNameType.class);
    if (operator != null) {
      start("contact");
      cv("MS:1000586", operator, null);
      end();
    }
    end();

    final String sample = meta.get(SampleNameType.class);
    final String description = meta.get(SampleDescriptionType.class);
    if (sample != null || description != null) {
      start("sampleList", "count", "1");
      start("sample", "id", "sample");
      if (sample != null) {
        xml.writeAttribute("name", sample);
        cv("MS:1000002", sample, null);
      }
      if (description != null) {
        user("sample description", description);
      }
      end();
      end();
    }

    final String acquisition = meta.get(AcquisitionSoftwareType.class);
    start("softwareList", "count", acquisition == null ? "1" : "2");
    if (acquisition != null) {
      start("software", "id", "acquisition", "version",
          Objects.toString(meta.get(AcquisitionSoftwareVersionType.class), ""));
      cv("MS:1000799", acquisition, null);
      end();
    }
    start("software", "id", "mzmine", "version", SemverVersionReader.getMZmineVersion().toString());
    cv("MS:1002342");
    end();
    end();

    start("instrumentConfigurationList", "count", "1");
    start("instrumentConfiguration", "id", "instrument");
    final String model = meta.get(InstrumentModelType.class);
    final String modelId = model == null ? null : accession(model);
    if (modelId != null) {
      cv(modelId);
    }
    for (final DataType<?> type : meta.getTypes()) {
      if ((type instanceof InstrumentSerialNumberType || type instanceof InstrumentVendorType)
          && type instanceof CvTermType term) {
        cv(term.getCvAccession(), meta.get(type), null);
      }
    }
    if (model != null && modelId == null) {
      user("instrument model", model);
    }
    for (final DataType<?> type : meta.getTypes()) {
      if (!(type instanceof CvTermType || type instanceof SampleDescriptionType
          || type instanceof AcquisitionSoftwareVersionType || type instanceof RawDataFileFormatType)
          && meta.get(type) != null) {
        user(type.getHeaderString(), meta.getFormattedString(type));
      }
    }
    components(meta);
    if (acquisition != null) {
      start("softwareRef", "ref", "acquisition");
      end();
    }
    end();
    end();

    start("dataProcessingList", "count", "1");
    start("dataProcessing", "id", "export");
    start("processingMethod", "order", "0", "softwareRef", "mzmine");
    cv("MS:1000544");
    if (source == ScanDataType.MASS_LIST) {
      cv("MS:1000035");
    }
    end();
    end();
    end();
    start("run", "id", "run", "defaultInstrumentConfigurationRef", "instrument",
        "defaultSourceFileRef", "source");
    if (sample != null || description != null) {
      xml.writeAttribute("sampleRef", "sample");
    }
    if (file.getStartTimeStamp() != null) {
      xml.writeAttribute("startTimeStamp",
          DateTimeFormatter.ISO_LOCAL_DATE_TIME.format(file.getStartTimeStamp()));
    }
  }

  /** @param meta retained component names, whose original accessions are unavailable */
  private void components(@NotNull final ModularDataModel meta) throws XMLStreamException {
    final List<String> tags = List.of("source", "analyzer", "detector");
    final List<List<String>> groups = List.of(
        Objects.requireNonNullElse(meta.get(IonSourcesType.class), List.of()),
        Objects.requireNonNullElse(meta.get(MassAnalyzersType.class), List.of()),
        Objects.requireNonNullElse(meta.get(DetectorsType.class), List.of()));
    // A componentList requires at least one entry from each group.
    final boolean complete = groups.stream().noneMatch(List::isEmpty);
    int order = 0;
    if (complete) {
      start("componentList", "count", Integer.toString(groups.stream().mapToInt(List::size).sum()));
    }
    for (int i = 0; i < tags.size(); i++) {
      for (final String name : groups.get(i)) {
        if (complete) {
          start(tags.get(i), "order", Integer.toString(++order));
          final String id = accession(name);
          if (id == null) {
            user(tags.get(i), name);
          } else {
            cv(id);
          }
          end();
        } else {
          user(tags.get(i), name);
        }
      }
    }
    if (complete) {
      end();
    }
  }
}
