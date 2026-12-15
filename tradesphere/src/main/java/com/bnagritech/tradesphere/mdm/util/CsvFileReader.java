package com.bnagritech.tradesphere.mdm.util;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class CsvFileReader {

    private CsvFileReader() {}

    public static StreamingExcelReader.ParsedSheet read(Path filePath, List<String> requiredHeaders) {
        try (InputStream in = Files.newInputStream(filePath)) {
            return read(in, requiredHeaders);
        } catch (ResponseStatusException e) {
            throw e;
        } catch (Exception e) {
            throw badRequest("The file could not be read. Is it a valid CSV file?");
        }
    }

    public static StreamingExcelReader.ParsedSheet read(InputStream inputStream, List<String> requiredHeaders) {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream, StandardCharsets.UTF_8));
             CSVParser parser = CSVFormat.DEFAULT.builder().setIgnoreEmptyLines(true).setTrim(true).build().parse(reader)) {

            List<String> headers = new ArrayList<>();
            Map<String, Integer> columnMap = new LinkedHashMap<>();
            List<StreamingExcelReader.ParsedRow> rows = new ArrayList<>();
            boolean headerProcessed = false;
            int rowNum = 0;

            for (CSVRecord record : parser) {
                rowNum++;
                if (!headerProcessed) {
                    for (int i = 0; i < record.size(); i++) {
                        String val = record.get(i).trim();
                        if (!val.isEmpty()) {
                            headers.add(val);
                            columnMap.put(normalise(val), i);
                        }
                    }
                    if (columnMap.isEmpty()) {
                        throw badRequest("The first row must contain the column names");
                    }
                    headerProcessed = true;
                } else {
                    Map<String, String> values = new HashMap<>();
                    for (Map.Entry<String, Integer> col : columnMap.entrySet()) {
                        if (col.getValue() < record.size()) {
                            String val = record.get(col.getValue()).trim();
                            if (!val.isEmpty()) {
                                values.put(col.getKey(), val);
                            }
                        }
                    }
                    if (!values.isEmpty()) {
                        rows.add(new StreamingExcelReader.ParsedRow(rowNum, values));
                    }
                }
            }

            for (String required : requiredHeaders) {
                if (!columnMap.containsKey(normalise(required))) {
                    throw badRequest("Missing column: " + required);
                }
            }

            return new StreamingExcelReader.ParsedSheet(headers, columnMap, rows);
        } catch (ResponseStatusException e) {
            throw e;
        } catch (Exception e) {
            throw badRequest("The file could not be read. Is it a valid CSV file?");
        }
    }

    static String normalise(String column) {
        return column.replaceAll("[\\s_]", "").toLowerCase(Locale.ROOT);
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
