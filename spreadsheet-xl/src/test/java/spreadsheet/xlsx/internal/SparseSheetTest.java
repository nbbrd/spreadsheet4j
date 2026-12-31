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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.util.spreadsheet.Sheet;
import ec.util.spreadsheet.tck.SheetAssert;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import spreadsheet.xlsx.XlsxDataType;
import spreadsheet.xlsx.XlsxSheetBuilder;

class SparseSheetTest {

    @Test
    @SuppressWarnings("deprecation")
    void sparseRange() {
        XlsxSheetBuilder builder = builder().reset("sparse", "C3:XFD1048576");
        builder.put("XFD1048576", "1", XlsxDataType.SHARED_STRING, XlsxValueFactory.NULL_STYLE_INDEX);
        builder.put("C3", "0", XlsxDataType.SHARED_STRING, XlsxValueFactory.NULL_STYLE_INDEX);
        builder.put("F3", "42", XlsxDataType.NUMBER, XlsxValueFactory.NULL_STYLE_INDEX);
        Sheet sheet = builder.build();

        SheetAssert.assertThat(sheet)
                .hasName("sparse")
                .hasRowCount(1048576)
                .hasColumnCount(16384)
                .hasCellValue(2, 2, "first")
                .hasCellValue(2, 5, 42.0)
                .hasCellValue(1048575, 16383, "last");
        assertThat(sheet.getCellValue(0, 0)).isNull();
        assertThat(sheet.getCell(2, 3)).isNull();
        assertThat(sheet.getCell(2, 5).getDouble()).isEqualTo(42.0);
        assertThatThrownBy(() -> sheet.getCellValue(0, 16384)).isInstanceOf(IndexOutOfBoundsException.class);
        assertThatThrownBy(() -> sheet.getCellValue(1048576, 0)).isInstanceOf(IndexOutOfBoundsException.class);

        List<String> cells = new ArrayList<>();
        sheet.forEachValue((i, j, value) -> cells.add(i + "," + j + "=" + value));
        assertThat(cells).containsExactly("2,2=first", "2,5=42.0", "1048575,16383=last");
        cells.clear();
        sheet.forEach((i, j, cell) -> cells.add(i + "," + j + "=" + cell.getValue()));
        assertThat(cells).containsExactly("2,2=first", "2,5=42.0", "1048575,16383=last");
    }

    @Test
    void missingRange() {
        XlsxSheetBuilder builder = builder().reset("sparse", null);
        builder.put("XFD1", "first", XlsxDataType.STRING, XlsxValueFactory.NULL_STYLE_INDEX);
        builder.put("A1048576", "last", XlsxDataType.STRING, XlsxValueFactory.NULL_STYLE_INDEX);
        SheetAssert.assertThat(builder.build())
                .hasRowCount(1048576)
                .hasColumnCount(16384)
                .hasCellValue(0, 16383, "first")
                .hasCellValue(1048575, 0, "last");
    }

    @Test
    void singleAddress() {
        XlsxSheetBuilder builder = builder().reset("sparse", "XFD1048576");
        builder.put("XFD1048576", "first", XlsxDataType.STRING, XlsxValueFactory.NULL_STYLE_INDEX);
        builder.put("XFD1048576", "last", XlsxDataType.STRING, XlsxValueFactory.NULL_STYLE_INDEX);
        Sheet sheet = builder.build();
        assertThat(sheet.getCellValue(1048575, 16383)).isEqualTo("last");
        List<Object> cells = new ArrayList<>();
        sheet.forEachValue((i, j, value) -> cells.add(value));
        assertThat(cells).containsExactly("last");
    }

    private static XlsxSheetBuilder builder() {
        return DefaultSheetBuilder.of(DefaultDateSystem.X1900, Arrays.asList("first", "last"), new boolean[0]);
    }
}
