package io.github.mzmine.modules.io.export_rawdata_mzml;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamWriter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** mzML elements and controlled vocabulary parameters shared by the header and spectrum writers. */
class MzMLExportXml {
  private static final Map<String, String> NAMES = new HashMap<>();
  private static final Map<String, String> ACCESSIONS = new HashMap<>();

  static {
    try (final var reader = new BufferedReader(new InputStreamReader(
        MzMLExportXml.class.getResourceAsStream("mzml-terms.tsv"), StandardCharsets.UTF_8))) {
      for (String line; (line = reader.readLine()) != null;) {
        if (line.startsWith("#")) {
          continue;
        }
        final String[] pair = line.split("\\t", 2);
        NAMES.put(pair[0], pair[1]);
        ACCESSIONS.put(pair[1], pair[0]);
      }
    } catch (IOException e) {
      throw new ExceptionInInitializerError(e);
    }
  }

  final XMLStreamWriter xml;

  MzMLExportXml(@NotNull final XMLStreamWriter xml) {
    this.xml = xml;
  }

  /**
   * @param tag element name in the mzML namespace
   * @param attributes alternating XML attribute names and values
   */
  void start(@NotNull final String tag, final String @NotNull ... attributes) throws XMLStreamException {
    xml.writeStartElement(tag);
    for (int i = 0; i < attributes.length; i += 2) {
      xml.writeAttribute(attributes[i], attributes[i + 1]);
    }
  }

  /** Closes the current mzML element. */
  void end() throws XMLStreamException {
    xml.writeEndElement();
  }

  /**
   * @param name description of a retained free-text field
   * @param value value of that field
   */
  void user(@NotNull final String name, @NotNull final Object value) throws XMLStreamException {
    start("userParam", "name", name, "value", value.toString());
    end();
  }

  /**
   * @param name retained instrument or component name
   * @return the PSI-MS accession if the name matches a term
   */
  static @Nullable String accession(@NotNull final String name) {
    return ACCESSIONS.get(name);
  }

  /** @param id PSI-MS accession of a term without a value */
  void cv(@NotNull final String id) throws XMLStreamException {
    cv(id, null, null);
  }

  /**
   * @param id PSI-MS accession
   * @param value numeric or text value, if applicable
   * @param unit accession of the unit, if known
   */
  void cv(@NotNull final String id, @Nullable final Object value, @Nullable final String unit)
      throws XMLStreamException {
    start("cvParam", "cvRef", "MS", "accession", id, "name", NAMES.get(id));
    if (value != null) {
      xml.writeAttribute("value", value.toString());
    }
    if (unit != null) {
      xml.writeAttribute("unitCvRef", unit.substring(0, 2));
      xml.writeAttribute("unitAccession", unit);
      xml.writeAttribute("unitName", NAMES.get(unit));
    }
    end();
  }
}
