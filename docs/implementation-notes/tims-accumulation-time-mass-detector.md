# IMS mass detection from MS1 frame minima

## Intention

The standalone Mass detection module offers **Factor of lowest signal (IMS)** for centroided IMS
data with frame accumulation times (e.g., TIMS). A sparse mobility scan may contain only peaks well
above the instrumental floor. The detector estimates the floor from MS1 frames and uses the actual
accumulation time to predict it for each target frame.

## Decisions

- Use MS1 frame-spectrum minima to estimate C. Across 27 studied files, C derived from centroided
  frames was within 2% of C derived from the lowest mobility-scan intensity in each frame for 24
  files. The largest difference was 4.64%. In the repository fixture `lc-tims-ms-pasef-a.d`, all 42
  MS1 frame minima exactly matched the lowest intensity across their constituent mobility scans.
  This agreement supports a frame-only calibration pass.
- For each imported raw centroided IMS MS1 frame, take the lowest finite positive intensity and
  multiply it by the frame’s accumulation time in milliseconds. Skip frames with missing or invalid
  times, unusable minima or nonfinite products. Each eligible frame contributes exactly one product.
  C is the nearest-rank median of these products, using the lower middle product for an even count.
  A file acquired at a single time can supply C.
- Keep centroids with reported intensity **≥ noise factor × (C / t)**. Here t is the parent frame’s
  actual accumulation time in milliseconds, including for MS2. Keep the threshold unrounded.
  Acquisition-side normalization is already reflected in the observed intensity scale.
- Each task has its own detector. On the first spectrum from a new file, the detector reads the raw
  MS1 frame spectra directly, independently of the output scan selection and its cursor. It logs C
  in intensity·ms and the used/skipped MS1 frame counts. Successive spectra from the same frame
  reuse its threshold. File identity determines when to recalibrate.
- The factor defaults to 2.5, consistent with the existing factor-of-lowest detector. Filtering
  remains active at factor 1. All three IMS output selections use the same rule. Optional fragment
  denormalization takes place after peak selection.
- Calibration requires an imported file with eligible MS1 data, so the option is available in
  standalone mass detection. The parameter check rejects files without an MS1 frame accumulation
  time or with selected frames lacking one. A missing calibration produces a file-specific error.
  Invalid target timing produces an error at the affected frame.

## Verification

The Java integration tests import the repository fixtures under
`mzmine-community/src/test/resources/rawdatafiles/additional/`. They compare frame and mobility mass
lists peak for peak against independent calculations from `lc-tims-ms-pasef-a.d` and
`lc-tims-ms-pasef-b.d`, including an MS2-only selection and fragment denormalization. The
fragment-only `tims_spot.d` covers missing calibration. In-memory tests cover exact threshold
equality at 100 and 500 ms, the lower middle product, invalid frames, sparse scans and calibration
reuse across detector instances and file switches.
