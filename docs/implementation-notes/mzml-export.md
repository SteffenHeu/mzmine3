# mzML raw data export

## Intention

Export the mass spectra and acquisition metadata available in the project as indexed mzML 1.1. The tests re-import the files through `AllSpectralDataImportModule` and check spectrum offsets, IDs and the file checksum on small fixtures.

## Decisions

- Existing batches use raw scans. Mass-list export requires mass detection for every exported scan, or for the mobility scans of an IMS frame. An empty mass list is a valid result.
- Each IMS frame with points in the selected mobility scans is exported as one combined spectrum. Its m/z, intensity and mobility arrays share the same point order. Frames with no mobility points are omitted, including those with peaks only in the frame-summed spectrum. If no spectra remain, the export reports an error and leaves the destination untouched.
- Bruker bbCID has one frame-wide collision event. Export its isolation bounds and collision energy without assigning a selected ion. Re-import represents it with `DIAImsMsMsInfoImpl`. Bruker TIMS Auto MS/MS uses frame-wide DDA isolation and retains its selected ion, charge and isolation bounds. PASEF requires mobility-dependent precursor selection and is outside this export format’s current support.
- Preserve the DDA isolation target when available, and express the two window edges independently. A DIA interval has no independent target in the model, so its midpoint supplies the reference for the two offsets.
- A collision-energy value can originate from absolute or normalized collision energy. When the unit is ambiguous, export the value without a unit. Electron beam energy retains its dedicated CV term and eV unit.
- Instrument component names in file metadata may have lost their original accessions. Resolve known names using the bundled PSI-MS terms. Write free text for unknown names and incomplete instrument configurations. An inherited source checksum identifies the acquisition source and may differ from the checksum of the file that mzmine opened.
- Compare acquisition metadata with msconvert output. Check exported peaks against the selected mzmine representation since the converters can apply different centroiding algorithms.
