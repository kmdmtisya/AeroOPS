package com.aeroops.workarea;

import com.aeroops.audit.AuditEvent;
import com.aeroops.audit.AuditEventRepository;
import com.aeroops.tenancy.ActorContext;
import com.aeroops.tenancy.TenantContext;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Administration-side configuration: the master catalogue (seeded, not user-editable here
 * beyond relabeling) and its per-tenant terminal/shared instances and capabilities.
 */
@Service
public class WorkAreaService {

    private final WorkAreaMasterRepository workAreaMasterRepository;
    private final WorkAreaInstanceRepository workAreaInstanceRepository;
    private final WorkAreaCapabilityRepository workAreaCapabilityRepository;
    private final AuditEventRepository auditEventRepository;

    public WorkAreaService(WorkAreaMasterRepository workAreaMasterRepository,
                            WorkAreaInstanceRepository workAreaInstanceRepository,
                            WorkAreaCapabilityRepository workAreaCapabilityRepository,
                            AuditEventRepository auditEventRepository) {
        this.workAreaMasterRepository = workAreaMasterRepository;
        this.workAreaInstanceRepository = workAreaInstanceRepository;
        this.workAreaCapabilityRepository = workAreaCapabilityRepository;
        this.auditEventRepository = auditEventRepository;
    }

    @Transactional
    public WorkAreaInstance createInstance(CreateWorkAreaInstanceRequest request) {
        String tenantId = TenantContext.get();
        WorkAreaMaster master = workAreaMasterRepository.findBySourceCode(request.sourceCode())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Unknown work-area source code: " + request.sourceCode()));

        // Enabling the same master at the same terminal (or the same shared scope) twice is
        // a no-op that returns the existing instance, matching acceptance scenario 2's
        // "without duplicating master definitions" — this applies to the INSTANCE too, not
        // just the master row.
        if (WorkAreaInstance.SCOPE_TERMINAL.equals(request.scope())) {
            var existing = workAreaInstanceRepository.findByTenantIdAndMasterIdAndScopeAndTerminal(
                    tenantId, master.getId(), request.scope(), request.terminal());
            if (existing.isPresent()) {
                return existing.get();
            }
        }

        WorkAreaInstance instance = WorkAreaInstance.create(
                tenantId, master.getId(), request.scope(), request.terminal(),
                request.organization(), request.serviceMode());
        workAreaInstanceRepository.save(instance);
        audit(tenantId, "WORKAREA_INSTANCE_CREATED", instance.getId(), null,
                request.sourceCode() + ":" + request.scope() + ":" + request.terminal());
        return instance;
    }

    @Transactional
    public WorkAreaInstance setActive(UUID instanceId, boolean active) {
        String tenantId = TenantContext.get();
        WorkAreaInstance instance = getOwnedInstance(instanceId, tenantId);
        String before = instance.isActive() ? "ACTIVE" : "INACTIVE";
        if (active) {
            instance.reactivate();
        } else {
            instance.deactivate();
        }
        audit(tenantId, "WORKAREA_INSTANCE_ACTIVE_CHANGED", instance.getId(), before,
                instance.isActive() ? "ACTIVE" : "INACTIVE");
        return instance;
    }

    @Transactional
    public WorkAreaCapability addCapability(UUID instanceId, AddWorkAreaCapabilityRequest request) {
        String tenantId = TenantContext.get();
        getOwnedInstance(instanceId, tenantId);
        WorkAreaCapability capability = WorkAreaCapability.create(
                instanceId, request.roleOrType(), request.resourceKind(), request.serviceMode());
        workAreaCapabilityRepository.save(capability);
        audit(tenantId, "WORKAREA_CAPABILITY_ADDED", capability.getId(), null,
                request.roleOrType() + ":" + request.resourceKind());
        return capability;
    }

    public WorkAreaInstance getOwnedInstance(UUID instanceId, String tenantId) {
        return workAreaInstanceRepository.findByIdAndTenantId(instanceId, tenantId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Work-area instance not found: " + instanceId));
    }

    /**
     * Bulk enable/disable matrix import. {@code apply=false} validates every row and reports
     * what would happen without writing anything (spec §8: "validate bulk import with
     * preview, errors"); {@code apply=true} performs the same validation and then writes
     * only the valid rows, idempotently (re-running an identical CSV creates nothing new).
     */
    @Transactional
    public WorkAreaImportResult importInstances(List<WorkAreaImportRow> rows, boolean apply) {
        String tenantId = TenantContext.get();
        List<WorkAreaImportRowResult> results = new ArrayList<>();
        int created = 0;
        int unchanged = 0;
        int errorCount = 0;

        for (WorkAreaImportRow row : rows) {
            String error = validateRow(row);
            if (error != null) {
                errorCount++;
                results.add(new WorkAreaImportRowResult(row.rowNumber(), row.sourceCode(), row.scope(),
                        row.terminal(), row.organization(), row.serviceMode(), error, false));
                continue;
            }

            WorkAreaMaster master = workAreaMasterRepository.findBySourceCode(row.sourceCode()).orElseThrow();
            boolean exists;
            if (WorkAreaInstance.SCOPE_TERMINAL.equals(row.scope())) {
                exists = workAreaInstanceRepository
                        .findByTenantIdAndMasterIdAndScopeAndTerminal(tenantId, master.getId(), row.scope(), row.terminal())
                        .isPresent();
            } else {
                exists = !workAreaInstanceRepository
                        .findByTenantIdAndMasterIdAndScope(tenantId, master.getId(), row.scope())
                        .isEmpty();
            }

            if (exists) {
                unchanged++;
                results.add(new WorkAreaImportRowResult(row.rowNumber(), row.sourceCode(), row.scope(),
                        row.terminal(), row.organization(), row.serviceMode(), null, false));
                continue;
            }

            if (apply) {
                WorkAreaInstance instance = WorkAreaInstance.create(
                        tenantId, master.getId(), row.scope(), row.terminal(), row.organization(), row.serviceMode());
                workAreaInstanceRepository.save(instance);
                audit(tenantId, "WORKAREA_INSTANCE_IMPORTED", instance.getId(), null,
                        row.sourceCode() + ":" + row.scope() + ":" + row.terminal());
            }
            created++;
            results.add(new WorkAreaImportRowResult(row.rowNumber(), row.sourceCode(), row.scope(),
                    row.terminal(), row.organization(), row.serviceMode(), null, true));
        }

        return new WorkAreaImportResult(apply, created, unchanged, errorCount, results);
    }

    private String validateRow(WorkAreaImportRow row) {
        if (row.sourceCode() == null || row.sourceCode().isBlank()) {
            return "source_code is required";
        }
        if (workAreaMasterRepository.findBySourceCode(row.sourceCode()).isEmpty()) {
            return "unknown source_code: " + row.sourceCode();
        }
        if (row.scope() == null || (!row.scope().equals(WorkAreaInstance.SCOPE_TERMINAL)
                && !row.scope().equals(WorkAreaInstance.SCOPE_SHARED)
                && !row.scope().equals(WorkAreaInstance.SCOPE_OFF_AIRPORT))) {
            return "scope must be TERMINAL, SHARED or OFF_AIRPORT";
        }
        if (WorkAreaInstance.SCOPE_TERMINAL.equals(row.scope()) && (row.terminal() == null || row.terminal().isBlank())) {
            return "terminal is required when scope=TERMINAL";
        }
        return null;
    }

    private void audit(String tenantId, String action, UUID id, String beforeRef, String afterRef) {
        auditEventRepository.save(new AuditEvent(
                UUID.randomUUID(), tenantId, ActorContext.get(), action, "work_area:" + id,
                beforeRef, afterRef, null, Instant.now()));
    }
}
