package com.aeroops.workarea;

import java.util.UUID;

public record WorkAreaCapabilityView(UUID id, String roleOrType, String resourceKind, String serviceMode) {

    public static WorkAreaCapabilityView from(WorkAreaCapability capability) {
        return new WorkAreaCapabilityView(
                capability.getId(), capability.getRoleOrType(), capability.getResourceKind(), capability.getServiceMode());
    }
}
