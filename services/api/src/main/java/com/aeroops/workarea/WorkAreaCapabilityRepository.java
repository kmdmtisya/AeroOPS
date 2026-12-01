package com.aeroops.workarea;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface WorkAreaCapabilityRepository extends JpaRepository<WorkAreaCapability, UUID> {

    List<WorkAreaCapability> findByInstanceId(UUID instanceId);

    List<WorkAreaCapability> findByInstanceIdIn(List<UUID> instanceIds);
}
