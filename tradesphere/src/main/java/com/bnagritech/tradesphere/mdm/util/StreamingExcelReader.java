package com.bnagritech.tradesphere.mdm.util;

import org.apache.poi.openxml4j.opc.OPCPackage;
import org.apache.poi.xssf.eventusermodel.ReadOnlySharedStringsTable;
import org.apache.poi.xssf.eventusermodel.XSSFReader;
import org.apache.poi.xssf.eventusermodel.XSSFSheetXMLHandler;
import org.apache.poi.xssf.model.StylesTable;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.xssf.usermodel.XSSFComment;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.xml.sax.ContentHandler;
import org.xml.sax.InputSource;
import org.xml.sax.XMLReader;

import javax.xml.parsers.SAXParserFactory;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Reads .xlsx files using POI's SAX event model so the whole workbook never
 * lives in memory.  Returns lightweight string maps instead of POI Row objects.
 */
public final class StreamingExcelReader {

    private StreamingExcelReader() {}

    public record ParsedRow(int excelRowNum, Map<String, String> values) {}

    public record ParsedSheet(
            List<String> headers,
            Map<String, Integer> columnMap,
            List<ParsedRow> rows
    ) {}

    /**
     * Stream-reads the first sheet of the .xlsx file at the given path.
     *
     * @param filePath        path to the .xlsx file on disk
     * @param requiredHeaders normalised column names that must be present
     * @return a ParsedSheet with headers and all data rows
     */
    public static ParsedSheet read(Path filePath, List<String> requiredHeaders) {
        try (OPCPackage pkg = OPCPackage.open(filePath.toFile())) {
            ReadOnlySharedStringsTable sst = new ReadOnlySharedStringsTable(pkg);
            XSSFReader reader = new XSSFReader(pkg);
            StylesTable styles = reader.getStylesTable();

            RowCollector collector = new RowCollector();

            SAXParserFactory factory = SAXParserFactory.newInstance();
            factory.setNamespaceAware(true);
            XMLReader xmlReader = factory.newSAXParser().getXMLReader();

            ContentHandler handler = new XSSFSheetXMLHandler(styles, sst, collector, new DataFormatter(), false);
            xmlReader.setContentHandler(handler);

            // Read first sheet only
            XSSFReader.SheetIterator sheets = (XSSFReader.SheetIterator) reader.getSheetsData();
            if (sheets.hasNext()) {
                try (InputStream sheetStream = sheets.next()) {
                    xmlReader.parse(new InputSource(sheetStream));
                }
            }

            if (collector.columnMap.isEmpty()) {
                throw badRequest("The first row must contain the column names");
            }

            for (String required : requiredHeaders) {
                if (!collector.columnMap.containsKey(normalise(required))) {
                    throw badRequest("Missing column: " + required);
                }
            }

            return new ParsedSheet(collector.headers, collector.columnMap, collector.rows);
        } catch (ResponseStatusException e) {
            throw e;
        } catch (Exception e) {
            throw badRequest("The file could not be read. Is it a valid .xlsx or .csv file?");
        }
    }

    static String normalise(String column) {
        return column.replaceAll("[\\s_]", "").toLowerCase(Locale.ROOT);
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    // ========================================================================
    // SAX handler that collects rows as lightweight string maps
    // ========================================================================

    private static class RowCollector implements XSSFSheetXMLHandler.SheetContentsHandler {

        final List<String> headers = new ArrayList<>();
        final Map<String, Integer> columnMap = new LinkedHashMap<>();
        final List<ParsedRow> rows = new ArrayList<>();

        private Map<Integer, String> currentCells;
        private int currentRowNum;
        private boolean headerProcessed;

        @Override
        public void startRow(int rowNum) {
            currentRowNum = rowNum;
            currentCells = new HashMap<>();
        }

        @Override
        public void endRow(int rowNum) {
            if (!headerProcessed) {
                for (Map.Entry<Integer, String> entry : currentCells.entrySet()) {
                    String original = entry.getValue().trim();
                    if (!original.isEmpty()) {
                        headers.add(original);
                        columnMap.put(normalise(original), entry.getKey());
                    }
                }
                headerProcessed = true;
            } else {
                if (!isBlank()) {
                    Map<String, String> values = new HashMap<>();
                    for (Map.Entry<String, Integer> col : columnMap.entrySet()) {
                        String val = currentCells.get(col.getValue());
                        if (val != null) {
                            val = val.trim();
                            if (!val.isEmpty()) {
                                values.put(col.getKey(), val);
                            }
                        }
                    }
                    if (!values.isEmpty()) {
                        rows.add(new ParsedRow(currentRowNum + 1, values));
                    }
                }
            }
        }

        @Override
        public void cell(String cellReference, String formattedValue, XSSFComment comment) {
            if (formattedValue != null && !formattedValue.isEmpty()) {
                currentCells.put(colIndex(cellReference), formattedValue);
            }
        }

        @Override
        public void endSheet() {}

        private boolean isBlank() {
            return currentCells.values().stream()
                    .allMatch(v -> v == null || v.trim().isEmpty());
        }

        private static int colIndex(String cellRef) {
            int col = 0;
            for (char c : cellRef.toCharArray()) {
                if (Character.isLetter(c)) {
                    col = col * 26 + (Character.toUpperCase(c) - 'A' + 1);
                } else {
                    break;
                }
            }
            return col - 1;
        }
    }
}
