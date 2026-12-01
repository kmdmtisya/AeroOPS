package com.aeroops.workarea;

import java.time.Instant;
import java.util.UUID;

public record WorkAreaMasterView(
        UUID id,
        String sourceCode,
        String displayLabel,
        String aliases,
        String descriptionStatus,
        boolean active,
        Instant effectiveFrom,
        Instant effectiveTo
) {

    public static WorkAreaMasterView from(WorkAreaMaster master) {
        return new WorkAreaMasterView(
                master.getId(), master.getSourceCode(), master.getDisplayLabel(), master.getAliases(),
                master.getDescriptionStatus(), master.isActive(), master.getEffectiveFrom(), master.getEffectiveTo());
    }
}
