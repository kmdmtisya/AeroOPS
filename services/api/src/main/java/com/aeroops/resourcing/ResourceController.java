package com.aeroops.resourcing;

import com.aeroops.tenancy.TenantContext;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Read-only resource/pool listings that feed the Aircraft Resource Board's allocation
 * dropdowns — tenant always resolved from {@link TenantContext}. No {@code @PreAuthorize}:
 * read-only, same as every other GET in this codebase. Mutating resource/pool management
 * (CRUD beyond the demo seed) is intentionally not built yet — see
 * docs/AEROOPS_EXECUTION_PLAN_PHASE10.md's open items.
 */
@RestController
public class ResourceController {

    private final ResourceRepository resourceRepository;
    private final ResourcePoolRepository resourcePoolRepository;

    public ResourceController(ResourceRepository resourceRepository, ResourcePoolRepository resourcePoolRepository) {
        this.resourceRepository = resourceRepository;
        this.resourcePoolRepository = resourcePoolRepository;
    }

    @GetMapping("/v1/resources")
    public List<ResourceView> list() {
        String tenantId = TenantContext.get();
        return resourceRepository.findByTenantIdOrderByDisplayNameAsc(tenantId).stream()
                .map(ResourceView::from)
                .toList();
    }

    @GetMapping("/v1/resource-pools")
    public List<ResourcePoolView> listPools(@RequestParam(required = false) UUID workAreaInstanceId) {
        String tenantId = TenantContext.get();
        List<ResourcePool> pools = workAreaInstanceId == null
                ? resourcePoolRepository.findByTenantId(tenantId)
                : resourcePoolRepository.findByTenantIdAndWorkAreaInstanceId(tenantId, workAreaInstanceId);
        return pools.stream().map(ResourcePoolView::from).toList();
    }
}
