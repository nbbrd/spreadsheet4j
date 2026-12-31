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
import static org.assertj.core.api.Assertions.assertThatIOException;

import ec.util.spreadsheet.Book;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import spreadsheet.xlsx.XlsxReader;

class InlineWorkbookTest {

    @Test
    void inlineStringsWithRelativeTarget() throws IOException {
        try (Book book = new XlsxReader().read(workbook("worksheets/sheet1.xml", ""))) {
            assertThat(book.getSheet(0).getCellValue(0, 0)).isEqualTo("hello");
        }
    }

    @Test
    void inlineStringsWithAbsoluteTarget() throws IOException {
        try (Book book = new XlsxReader().read(workbook("/xl/worksheets/sheet1.xml", ""))) {
            assertThat(book.getSheet(0).getCellValue(0, 0)).isEqualTo("hello");
        }
    }

    @Test
    void missingDeclaredTable() throws IOException {
        String relationship = "<Relationship Id='rId2' Target='sharedStrings.xml'/>";
        try (Book book = new XlsxReader().read(workbook("worksheets/sheet1.xml", relationship))) {
            assertThatIOException().isThrownBy(() -> book.getSheet(0));
        }
    }

    private static ByteArrayInputStream workbook(String sheetTarget, String extraRelationship) throws IOException {
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(data)) {
            entry(
                    zip,
                    "xl/workbook.xml",
                    "<workbook xmlns:r='http://schemas.openxmlformats.org/officeDocument/2006/relationships'>"
                            + "<sheets><sheet name='Test' sheetId='1' r:id='rId1'/></sheets></workbook>");
            entry(
                    zip,
                    "xl/_rels/workbook.xml.rels",
                    "<Relationships><Relationship Id='rId1' Target='" + sheetTarget + "'/>" + extraRelationship
                            + "</Relationships>");
            entry(zip, "xl/styles.xml", "<styleSheet/>");
            entry(
                    zip,
                    "xl/worksheets/sheet1.xml",
                    "<worksheet><dimension ref='A1:A1'/><sheetData><row r='1'>"
                            + "<c r='A1' t='inlineStr'><is><t>hello</t></is></c></row></sheetData></worksheet>");
        }
        return new ByteArrayInputStream(data.toByteArray());
    }

    private static void entry(ZipOutputStream zip, String name, String xml) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(xml.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}
