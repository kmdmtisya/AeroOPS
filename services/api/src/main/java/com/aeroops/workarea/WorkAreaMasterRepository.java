package com.aeroops.workarea;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WorkAreaMasterRepository extends JpaRepository<WorkAreaMaster, UUID> {

    Optional<WorkAreaMaster> findBySourceCode(String sourceCode);

    List<WorkAreaMaster> findAllByOrderBySourceCodeAsc();
}
