package com.aeroops.workarea;

import java.util.List;

public record WorkAreaImportResult(boolean applied, int created, int unchanged, int errorCount,
                                    List<WorkAreaImportRowResult> rows) {
}
