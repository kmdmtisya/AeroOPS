package com.aeroops.workarea;

import java.util.ArrayList;
import java.util.List;

/**
 * One parsed row of a work-area-instance bulk-import CSV:
 * {@code source_code,scope,terminal,organization,service_mode}. Parsing is intentionally a
 * small hand-rolled split (no new CSV-library dependency, matching this project's existing
 * preference for a library-free approach when a format is this simple) — it does not handle
 * quoted commas, which the plain source-code/terminal/organization vocabulary here never needs.
 */
public record WorkAreaImportRow(int rowNumber, String sourceCode, String scope, String terminal,
                                 String organization, String serviceMode) {

    public static List<WorkAreaImportRow> parseCsv(String csv) {
        List<WorkAreaImportRow> rows = new ArrayList<>();
        if (csv == null || csv.isBlank()) {
            return rows;
        }
        String[] lines = csv.replace("\r\n", "\n").split("\n");
        int startLine = 0;
        if (lines.length > 0 && lines[0].trim().toLowerCase().startsWith("source_code")) {
            startLine = 1; // header row, skip
        }
        int rowNumber = 1;
        for (int i = startLine; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty()) {
                continue;
            }
            String[] cols = line.split(",", -1);
            rows.add(new WorkAreaImportRow(
                    rowNumber++,
                    col(cols, 0),
                    col(cols, 1),
                    col(cols, 2),
                    col(cols, 3),
                    col(cols, 4)));
        }
        return rows;
    }

    private static String col(String[] cols, int index) {
        if (index >= cols.length) {
            return null;
        }
        String value = cols[index].trim();
        return value.isEmpty() ? null : value;
    }
}
