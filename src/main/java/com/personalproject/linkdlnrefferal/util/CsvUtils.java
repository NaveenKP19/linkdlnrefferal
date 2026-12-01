package com.personalproject.linkdlnrefferal.util;

import java.util.ArrayList;
import java.util.List;

public final class CsvUtils {

    private CsvUtils() {
    }

    public static List<List<String>> parse(String content) {
        if (content == null || content.isEmpty()) {
            return List.of();
        }

        String value = content.startsWith("\uFEFF") ? content.substring(1) : content;
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean inQuotes = false;

        for (int index = 0; index < value.length(); index++) {
            char current = value.charAt(index);

            if (inQuotes) {
                if (current == '"') {
                    if (index + 1 < value.length() && value.charAt(index + 1) == '"') {
                        field.append('"');
                        index++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    field.append(current);
                }
                continue;
            }

            if (current == '"') {
                if (field.length() == 0) {
                    inQuotes = true;
                } else {
                    field.append(current);
                }
            } else if (current == ',') {
                row.add(field.toString());
                field.setLength(0);
            } else if (current == '\r' || current == '\n') {
                if (current == '\r' && index + 1 < value.length() && value.charAt(index + 1) == '\n') {
                    index++;
                }
                row.add(field.toString());
                field.setLength(0);
                rows.add(row);
                row = new ArrayList<>();
            } else {
                field.append(current);
            }
        }

        if (inQuotes) {
            throw new IllegalArgumentException("CSV contains an unclosed quoted field");
        }

        if (field.length() > 0 || !row.isEmpty()) {
            row.add(field.toString());
            rows.add(row);
        }

        return rows;
    }

    public static String formatRow(List<String> values) {
        return values.stream()
                .map(CsvUtils::formatValue)
                .reduce((left, right) -> left + "," + right)
                .orElse("");
    }

    private static String formatValue(String value) {
        String safeValue = value == null ? "" : value;
        if (safeValue.indexOf(',') < 0
                && safeValue.indexOf('"') < 0
                && safeValue.indexOf('\r') < 0
                && safeValue.indexOf('\n') < 0) {
            return safeValue;
        }

        return '"' + safeValue.replace("\"", "\"\"") + '"';
    }
}
