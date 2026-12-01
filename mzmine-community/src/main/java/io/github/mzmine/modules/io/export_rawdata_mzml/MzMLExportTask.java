/*
 * Copyright (c) 2004-2025 The mzmine Development Team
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

package io.github.mzmine.modules.io.export_rawdata_mzml;

import io.github.msdk.MSDKMethod;
import io.github.msdk.io.netcdf.NetCDFFileExportMethod;
import io.github.mzmine.datamodel.RawDataFile;
import io.github.mzmine.datamodel.data_access.EfficientDataAccess.ScanDataType;
import io.github.mzmine.datamodel.impl.MZmineToMSDKRawDataFile;
import io.github.mzmine.taskcontrol.AbstractTask;
import io.github.mzmine.taskcontrol.TaskStatus;
import java.io.BufferedOutputStream;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.Locale;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.jetbrains.annotations.NotNull;

public class MzMLExportTask extends AbstractTask {

  private static final Logger logger = Logger.getLogger(MzMLExportTask.class.getName());

  private final RawDataFile dataFile;

  private final File outFilename;
  private final ScanDataType spectra;
  private volatile int scansWritten;

  private volatile MSDKMethod<?> msdkMethod;

  /**
   * @param dataFile file to export
   * @param outFilename destination file
   * @param moduleCallDate invocation timestamp
   */
  public MzMLExportTask(@NotNull final RawDataFile dataFile, @NotNull final File outFilename,
      @NotNull final Instant moduleCallDate) {
    this(dataFile, outFilename, ScanDataType.RAW, moduleCallDate);
  }

  /**
   * @param dataFile acquisition to export
   * @param outFilename destination mzML file
   * @param spectra selected signal source
   * @param moduleCallDate invocation timestamp
   */
  public MzMLExportTask(@NotNull final RawDataFile dataFile, @NotNull final File outFilename,
      @NotNull final ScanDataType spectra, @NotNull final Instant moduleCallDate) {
    super(null, moduleCallDate);
    this.dataFile = dataFile;
    this.outFilename = outFilename;
    this.spectra = spectra;
  }

  /**
   * @see io.github.mzmine.taskcontrol.Task#getTaskDescription()
   */
  public @NotNull String getTaskDescription() {
    return "Exporting file " + dataFile + " to " + outFilename;
  }

  /**
   * @see io.github.mzmine.taskcontrol.Task#getFinishedPercentage()
   */
  public double getFinishedPercentage() {
    if ((msdkMethod == null) || (msdkMethod.getFinishedPercentage() == null)) {
      return scansWritten / (double) Math.max(1, dataFile.getNumOfScans());
    }
    return msdkMethod.getFinishedPercentage().doubleValue();
  }

  /**
   * @see Runnable#run()
   */
  public void run() {

    if (isCanceled()) {
      return;
    }
    try {
      setStatus(TaskStatus.PROCESSING);

      logger.info("Started export of file " + dataFile + " to " + outFilename);

      if (outFilename.getName().toLowerCase(Locale.ROOT).endsWith(".cdf")) {
        msdkMethod = new NetCDFFileExportMethod(new MZmineToMSDKRawDataFile(dataFile), outFilename);
        msdkMethod.execute();
      } else {
        final Path destination = outFilename.toPath().toAbsolutePath();
        final Path folder = Files.createDirectories(destination.getParent());
        final Path temporary = Files.createTempFile(folder, ".mzmine-", ".mzML");
        try {
          try (final var out = new BufferedOutputStream(Files.newOutputStream(temporary))) {
            new MzMLWriter(out).write(dataFile, spectra, this::isCanceled, n -> scansWritten = n);
          }
          if (isCanceled()) {
            return;
          }
          Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING);
        } finally {
          Files.deleteIfExists(temporary);
        }
      }
      if (isCanceled()) {
        return;
      }

      setStatus(TaskStatus.FINISHED);

      logger.info("Finished export of file " + dataFile + " to " + outFilename);

    } catch (Exception e) {
      logger.log(Level.WARNING, getTaskDescription(), e);
      setErrorMessage("Error in file export: " + e.getMessage());
      setStatus(TaskStatus.ERROR);
    }

  }

  @Override
  public void cancel() {
    super.cancel();
    if (msdkMethod != null) {
      msdkMethod.cancel();
    }
  }
}
