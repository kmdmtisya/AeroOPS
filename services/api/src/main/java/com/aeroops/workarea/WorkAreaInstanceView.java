package com.aeroops.workarea;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record WorkAreaInstanceView(
        UUID id,
        UUID masterId,
        String sourceCode,
        String displayLabel,
        String scope,
        String terminal,
        String organization,
        String serviceMode,
        boolean active,
        Instant effectiveFrom,
        Instant effectiveTo,
        List<WorkAreaCapabilityView> capabilities
) {

    public static WorkAreaInstanceView from(WorkAreaInstance instance, WorkAreaMaster master,
                                             List<WorkAreaCapability> capabilities) {
        return new WorkAreaInstanceView(
                instance.getId(), instance.getMasterId(), master.getSourceCode(), master.getDisplayLabel(),
                instance.getScope(), instance.getTerminal(), instance.getOrganization(), instance.getServiceMode(),
                instance.isActive(), instance.getEffectiveFrom(), instance.getEffectiveTo(),
                capabilities.stream().map(WorkAreaCapabilityView::from).toList());
    }
}
