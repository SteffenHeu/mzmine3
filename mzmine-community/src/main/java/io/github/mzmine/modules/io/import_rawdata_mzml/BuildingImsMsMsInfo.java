/*
 * Copyright (c) 2004-2022 The MZmine Development Team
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

package io.github.mzmine.modules.io.import_rawdata_mzml;

import com.google.common.collect.Range;
import io.github.mzmine.datamodel.Frame;
import io.github.mzmine.datamodel.impl.DIAImsMsMsInfoImpl;
import io.github.mzmine.datamodel.impl.PasefMsMsInfoImpl;
import io.github.mzmine.datamodel.msms.IonMobilityMsMsInfo;
import java.util.Objects;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** One isolation event active over a contiguous range of mobility scans. */
final class BuildingImsMsMsInfo {

  private final @Nullable Double selectedMz;
  private final @Nullable Float energy;
  private final @Nullable Integer charge;
  private final @Nullable Range<Double> window;
  private final int first;
  private int last;

  BuildingImsMsMsInfo(@Nullable final Double selectedMz, @Nullable final Float energy,
      @Nullable final Integer charge, @Nullable final Range<Double> window, final int first) {
    this.selectedMz = selectedMz;
    this.energy = energy;
    this.charge = charge;
    this.window = window;
    this.first = first;
    last = first;
  }

  /** @return whether the next bin continues this same isolation event */
  boolean continues(@Nullable final Double mz, @Nullable final Float ce, @Nullable final Integer z,
      @Nullable final Range<Double> bounds, final int bin) {
    return last + 1 == bin && Objects.equals(selectedMz, mz) && Objects.equals(energy, ce)
        && Objects.equals(charge, z) && Objects.equals(window, bounds);
  }

  int getLastSpectrumNumber() {
    return last;
  }

  void setLastSpectrumNumber(final int bin) {
    last = bin;
  }

  /**
   * @param frame frame containing the isolation event
   * @return the isolation window and the mobility bins over which it was active
   */
  @NotNull IonMobilityMsMsInfo build(@NotNull final Frame frame) {
    final Range<Integer> bins = Range.closed(first, last);
    return selectedMz == null ? new DIAImsMsMsInfoImpl(bins, energy, frame, window)
        : new PasefMsMsInfoImpl(selectedMz, bins, energy, charge, null, frame, window);
  }
}
