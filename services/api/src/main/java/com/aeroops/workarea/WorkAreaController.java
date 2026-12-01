package com.aeroops.workarea;

import com.aeroops.tenancy.TenantContext;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Tenant is always resolved from {@link TenantContext}, never a request parameter — same
 * rule as every other controller in this codebase. GET endpoints are ungated (read-only);
 * mutating endpoints require PLANNER or TENANT_ADMIN, matching the project's existing
 * per-action role gating rather than a single blanket constant.
 */
@RestController
@RequestMapping("/v1/workareas")
public class WorkAreaController {

    private final WorkAreaService workAreaService;
    private final WorkAreaMasterRepository workAreaMasterRepository;
    private final WorkAreaInstanceRepository workAreaInstanceRepository;
    private final WorkAreaCapabilityRepository workAreaCapabilityRepository;
    private final WorkAreaCatalogueSeeder workAreaCatalogueSeeder;

    public WorkAreaController(WorkAreaService workAreaService,
                               WorkAreaMasterRepository workAreaMasterRepository,
                               WorkAreaInstanceRepository workAreaInstanceRepository,
                               WorkAreaCapabilityRepository workAreaCapabilityRepository,
                               WorkAreaCatalogueSeeder workAreaCatalogueSeeder) {
        this.workAreaService = workAreaService;
        this.workAreaMasterRepository = workAreaMasterRepository;
        this.workAreaInstanceRepository = workAreaInstanceRepository;
        this.workAreaCapabilityRepository = workAreaCapabilityRepository;
        this.workAreaCatalogueSeeder = workAreaCatalogueSeeder;
    }

    @GetMapping("/catalogue")
    public List<WorkAreaMasterView> catalogue() {
        return workAreaMasterRepository.findAllByOrderBySourceCodeAsc().stream()
                .map(WorkAreaMasterView::from)
                .toList();
    }

    @PostMapping("/catalogue/reseed")
    @PreAuthorize("hasAnyRole('TENANT_ADMIN')")
    public Map<String, Integer> reseed() {
        int inserted = workAreaCatalogueSeeder.seed();
        return Map.of("inserted", inserted, "total", WorkAreaCatalogueSeeder.catalogueSize());
    }

    @GetMapping("/instances")
    public List<WorkAreaInstanceView> instances() {
        String tenantId = TenantContext.get();
        List<WorkAreaInstance> instances = workAreaInstanceRepository.findByTenantIdOrderByMasterIdAsc(tenantId);
        Map<UUID, WorkAreaMaster> mastersById = workAreaMasterRepository.findAllById(
                instances.stream().map(WorkAreaInstance::getMasterId).distinct().toList())
                .stream().collect(java.util.stream.Collectors.toMap(WorkAreaMaster::getId, m -> m));
        Map<UUID, List<WorkAreaCapability>> capabilitiesByInstance = workAreaCapabilityRepository
                .findByInstanceIdIn(instances.stream().map(WorkAreaInstance::getId).toList())
                .stream().collect(java.util.stream.Collectors.groupingBy(WorkAreaCapability::getInstanceId));

        return instances.stream()
                .map(instance -> WorkAreaInstanceView.from(
                        instance, mastersById.get(instance.getMasterId()),
                        capabilitiesByInstance.getOrDefault(instance.getId(), List.of())))
                .toList();
    }

    @PostMapping("/instances")
    @PreAuthorize("hasAnyRole('PLANNER', 'TENANT_ADMIN')")
    public ResponseEntity<WorkAreaInstanceView> createInstance(@RequestBody CreateWorkAreaInstanceRequest request) {
        WorkAreaInstance instance = workAreaService.createInstance(request);
        WorkAreaMaster master = workAreaMasterRepository.findById(instance.getMasterId()).orElseThrow();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(WorkAreaInstanceView.from(instance, master, List.of()));
    }

    @PostMapping("/instances/{id}/active")
    @PreAuthorize("hasAnyRole('PLANNER', 'TENANT_ADMIN')")
    public WorkAreaInstanceView setActive(@PathVariable UUID id, @RequestParam boolean active) {
        WorkAreaInstance instance = workAreaService.setActive(id, active);
        WorkAreaMaster master = workAreaMasterRepository.findById(instance.getMasterId()).orElseThrow();
        List<WorkAreaCapability> capabilities = workAreaCapabilityRepository.findByInstanceId(id);
        return WorkAreaInstanceView.from(instance, master, capabilities);
    }

    @PostMapping("/instances/{id}/capabilities")
    @PreAuthorize("hasAnyRole('PLANNER', 'TENANT_ADMIN')")
    public ResponseEntity<WorkAreaCapabilityView> addCapability(@PathVariable UUID id,
                                                                  @RequestBody AddWorkAreaCapabilityRequest request) {
        WorkAreaCapability capability = workAreaService.addCapability(id, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(WorkAreaCapabilityView.from(capability));
    }

    @PostMapping("/instances/import/preview")
    @PreAuthorize("hasAnyRole('PLANNER', 'TENANT_ADMIN')")
    public WorkAreaImportResult importPreview(@RequestBody String csv) {
        return workAreaService.importInstances(WorkAreaImportRow.parseCsv(csv), false);
    }

    @PostMapping("/instances/import/apply")
    @PreAuthorize("hasAnyRole('PLANNER', 'TENANT_ADMIN')")
    public WorkAreaImportResult importApply(@RequestBody String csv) {
        return workAreaService.importInstances(WorkAreaImportRow.parseCsv(csv), true);
    }
}
