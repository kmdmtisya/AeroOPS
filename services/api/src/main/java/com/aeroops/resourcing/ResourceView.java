package com.aeroops.resourcing;

import java.time.Instant;
import java.util.UUID;

public record ResourceView(UUID id, String kind, String organization, String roleOrType, String displayName,
                            String qualifications, Instant qualificationExpiry, UUID homeWorkAreaInstanceId,
                            boolean active) {

    public static ResourceView from(Resource resource) {
        return new ResourceView(resource.getId(), resource.getKind(), resource.getOrganization(),
                resource.getRoleOrType(), resource.getDisplayName(), resource.getQualifications(),
                resource.getQualificationExpiry(), resource.getHomeWorkAreaInstanceId(), resource.isActive());
    }
}
