/*
 * Copyright 2017 National Bank of Belgium
 *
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

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import nbbrd.io.Resource;
import nbbrd.io.function.IOSupplier;
import nbbrd.io.xml.Sax;
import nbbrd.io.zip.Zip;
import org.jspecify.annotations.NonNull;
import org.xml.sax.Attributes;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;
import spreadsheet.xlsx.XlsxPackage;

/**
 * @author Philippe Charles
 */
@lombok.RequiredArgsConstructor
public final class ZipPackage implements XlsxPackage {

    @lombok.NonNull private final Resource.Loader<String> resource;

    private Map<String, String> relationships = null;

    @Override
    public @NonNull InputStream getWorkbook() throws IOException {
        return resource.load(WORKBOOK_ENTRY_NAME);
    }

    @Override
    public @NonNull InputStream getSharedStrings() throws IOException {
        // An inline-only workbook need not declare a shared string table.
        if (!getRelationships().containsValue(SHARED_STRINGS_ENTRY_NAME)) {
            return new ByteArrayInputStream("<sst/>".getBytes(StandardCharsets.UTF_8));
        }
        return resource.load(SHARED_STRINGS_ENTRY_NAME);
    }

    @Override
    public @NonNull InputStream getStyles() throws IOException {
        return resource.load(STYLES_ENTRY_NAME);
    }

    @Override
    public @NonNull InputStream getSheet(@NonNull String relationId) throws IOException {
        String target = getRelationships().get(relationId);
        if (target == null) {
            throw new IOException("Cannot find target for '" + relationId + "'");
        }
        return resource.load(target);
    }

    @Override
    public void close() throws IOException {
        resource.close();
    }

    private Map<String, String> getRelationships() throws IOException {
        if (relationships == null) {
            relationships = parseRelationships(() -> resource.load(RELATIONSHIPS_ENTRY_NAME));
        }
        return relationships;
    }

    private static final String RELATIONSHIPS_ENTRY_NAME = "xl/_rels/workbook.xml.rels";
    private static final String WORKBOOK_ENTRY_NAME = "xl/workbook.xml";
    private static final String SHARED_STRINGS_ENTRY_NAME = "xl/sharedStrings.xml";
    private static final String STYLES_ENTRY_NAME = "xl/styles.xml";

    private static Map<String, String> parseRelationships(IOSupplier<? extends InputStream> byteSource)
            throws IOException {
        Map<String, String> result = new HashMap<>();
        return Sax.Parser.<Map<String, String>>builder()
                .factory(() -> SaxEntryParser.disableNamespaces(Sax.createReader()))
                .contentHandler(new RelationshipsSaxEventHandler(result::put))
                .after(IOSupplier.of(result))
                .build()
                .parseStream(byteSource);
    }

    @lombok.AllArgsConstructor
    private static final class RelationshipsSaxEventHandler extends DefaultHandler {

        private static final String RELATIONSHIP_TAG = "Relationship";
        private static final String ID_ATTRIBUTE = "Id";
        private static final String TARGET_ATTRIBUTE = "Target";

        private final BiConsumer<String, String> visitor;

        @Override
        public void startElement(String uri, String localName, String qName, Attributes attributes)
                throws SAXException {
            switch (qName) {
                case RELATIONSHIP_TAG:
                    String target = attributes.getValue(TARGET_ATTRIBUTE);
                    if (target != null) {
                        // Workbook relationships may be relative to xl/ or rooted at the package.
                        String path = target.startsWith("/xl/") ? target.substring(1) : "xl/" + target;
                        visitor.accept(attributes.getValue(ID_ATTRIBUTE), path);
                    }
                    break;
            }
        }
    }

    static boolean isUsefulEntryName(String name) {
        switch (name) {
            case RELATIONSHIPS_ENTRY_NAME:
            case WORKBOOK_ENTRY_NAME:
            case SHARED_STRINGS_ENTRY_NAME:
            case STYLES_ENTRY_NAME:
                return true;
            default:
                return name.startsWith("xl/worksheets/") && !name.endsWith(".rels");
        }
    }

    public static final XlsxPackage.Factory FACTORY = ZipPackageFactory.INSTANCE;

    private enum ZipPackageFactory implements XlsxPackage.Factory {
        INSTANCE;

        @Override
        public @NonNull XlsxPackage open(@NonNull InputStream stream) throws IOException {
            return open(() -> Zip.loaderCopyOf(stream, ZipPackageFactory::isUsefulEntry));
        }

        @Override
        public @NonNull XlsxPackage open(@NonNull Path path) throws IOException {
            Optional<File> file = Resource.getFile(path);
            return file.isPresent() ? open(file.get()) : open(Files.newInputStream(path));
        }

        @Override
        public @NonNull XlsxPackage open(@NonNull File file) throws IOException {
            try {
                return open(() -> Zip.loaderOf(file));
            } catch (ZipException ex) {
                if (!ex.getMessage().contains(file.getPath())) {
                    ZipException ex2 = new ZipException(ex.getMessage() + ": " + file.getPath());
                    ex2.addSuppressed(ex);
                    throw ex2;
                }
                throw ex;
            }
        }

        private XlsxPackage open(IOSupplier<Resource.Loader<String>> source) throws IOException {
            return new ZipPackage(source.getWithIO());
        }

        private static boolean isUsefulEntry(ZipEntry entry) {
            return ZipPackage.isUsefulEntryName(entry.getName());
        }
    }
}
