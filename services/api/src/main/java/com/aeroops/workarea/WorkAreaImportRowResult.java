package com.aeroops.workarea;

/**
 * One row's outcome from a work-area-instance bulk import. {@code error} is null when the
 * row is valid; preview never writes, apply only writes rows where {@code error} is null.
 */
public record WorkAreaImportRowResult(
        int rowNumber,
        String sourceCode,
        String scope,
        String terminal,
        String organization,
        String serviceMode,
        String error,
        boolean wouldCreate
) {
}
