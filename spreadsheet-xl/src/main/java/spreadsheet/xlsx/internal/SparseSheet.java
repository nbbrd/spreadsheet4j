/*
 * Licensed under the EUPL, Version 1.1 or - as soon they will be approved
 * by the European Commission - subsequent versions of the EUPL (the "Licence");
 * You may not use this work except in compliance with the Licence.
 * You may obtain a copy of the Licence at:
 *
 * http://ec.europa.eu/idabc/eupl
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the Licence is distributed on an "AS IS" basis,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the Licence for the specific language governing permissions and
 * limitations under the Licence.
 */
package spreadsheet.xlsx.internal;

import ec.util.spreadsheet.Cell;
import ec.util.spreadsheet.Sheet;
import ec.util.spreadsheet.SheetConsumer;
import ec.util.spreadsheet.helpers.ArraySheet;
import java.io.Serializable;
import java.util.Arrays;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;
import lombok.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * Stores the populated cells of a sheet that would overflow the compact buffer.
 * The positions are sorted in row order. A single packed column supplies both
 * the values and the legacy Cell view without allocating the intervening gaps.
 */
final class SparseSheet extends Sheet implements Serializable {

    @lombok.Getter
    private final int rowCount;

    @lombok.Getter
    private final int columnCount;

    private final long[] positions;
    private final ArraySheet values;

    private SparseSheet(Builder builder) {
        rowCount = builder.rowCount;
        columnCount = builder.columnCount;
        positions = new long[builder.cells.size()];
        ArraySheet.Builder data = ArraySheet.builder(positions.length, 1).name(builder.name);
        int index = 0;
        for (Map.Entry<Long, Object> entry : builder.cells.entrySet()) {
            positions[index] = entry.getKey();
            data.value(index++, 0, entry.getValue());
        }
        values = data.build();
    }

    @Override
    public @NonNull String getName() {
        return values.getName();
    }

    @Override
    public @Nullable Object getCellValue(int row, int column) {
        int index = find(row, column);
        return index < 0 ? null : values.getCellValue(index, 0);
    }

    @Override
    @Deprecated
    public @Nullable Cell getCell(int row, int column) {
        int index = find(row, column);
        return index < 0 ? null : values.getCell(index, 0);
    }

    @Override
    public void forEachValue(@NonNull SheetConsumer<? super Object> action) {
        values.forEachValue((i, j, value) -> action.accept(row(positions[i]), column(positions[i]), value));
    }

    @Override
    @Deprecated
    public void forEach(@NonNull SheetConsumer<? super Cell> action) {
        values.forEach((i, j, cell) -> action.accept(row(positions[i]), column(positions[i]), cell));
    }

    private int find(int row, int column) {
        if (row < 0 || row >= rowCount || column < 0 || column >= columnCount) {
            throw new IndexOutOfBoundsException();
        }
        return Arrays.binarySearch(positions, position(row, column));
    }

    // The width may still be unknown when the first cells arrive.
    private static long position(int row, int column) {
        return ((long) row << Integer.SIZE) | column;
    }

    private static int row(long position) {
        return (int) (position >>> Integer.SIZE);
    }

    private static int column(long position) {
        return (int) position;
    }

    @lombok.RequiredArgsConstructor
    static final class Builder {

        private final String name;
        private final SortedMap<Long, Object> cells = new TreeMap<>();
        private int rowCount;
        private int columnCount;

        void value(int row, int column, Object value) {
            rowCount = Math.max(rowCount, row + 1);
            columnCount = Math.max(columnCount, column + 1);
            cells.put(position(row, column), value);
        }

        Sheet build() {
            if (CompactSheet.isOverflow(rowCount, columnCount)) {
                return new SparseSheet(this);
            }
            ArraySheet.Builder data = ArraySheet.builder(rowCount, columnCount).name(name);
            cells.forEach((position, value) -> data.value(row(position), column(position), value));
            return data.build();
        }
    }
}
