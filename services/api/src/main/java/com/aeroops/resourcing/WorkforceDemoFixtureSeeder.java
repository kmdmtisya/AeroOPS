package com.aeroops.resourcing;

import com.aeroops.stands.Stand;
import com.aeroops.stands.StandRepository;
import com.aeroops.tenancy.ActorContext;
import com.aeroops.tenancy.TenantContext;
import com.aeroops.workarea.WorkAreaCatalogueSeeder;
import com.aeroops.workarea.WorkAreaInstance;
import com.aeroops.workarea.WorkAreaInstanceRepository;
import com.aeroops.workarea.WorkAreaMaster;
import com.aeroops.workarea.WorkAreaMasterRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Seeds clearly-labelled, isolated example fixtures (resources, a pool, a requirement
 * template) demonstrating the workflow end to end on real demo-tenant data — never presented
 * as a real staffing standard (spec §13: "the implementation can proceed with configurable
 * defaults and labelled demo fixtures"). Off by default, same on/off convention as
 * {@code SIMULATED_FEED_ENABLED}; this is a one-time idempotent seed (unlike
 * SimulatedFeedScheduler's recurring tick), so it's a plain {@code ApplicationRunner}, not a
 * {@code @Scheduled} component.
 */
@Component
@Order(20) // after WorkAreaCatalogueSeeder's own run (order not otherwise guaranteed), though
           // this class also calls seed() itself defensively — see run() below.
public class WorkforceDemoFixtureSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(WorkforceDemoFixtureSeeder.class);

    private final boolean enabled;
    private final String tenantId;

    private final WorkAreaCatalogueSeeder workAreaCatalogueSeeder;
    private final WorkAreaMasterRepository workAreaMasterRepository;
    private final WorkAreaInstanceRepository workAreaInstanceRepository;
    private final ResourceRepository resourceRepository;
    private final ResourcePoolRepository resourcePoolRepository;
    private final RequirementTemplateRepository requirementTemplateRepository;
    private final StandRepository standRepository;

    public WorkforceDemoFixtureSeeder(@Value("${aeroops.workforce.demo-fixtures-enabled:false}") boolean enabled,
                                       @Value("${aeroops.workforce.demo-tenant-id:demo-airport}") String tenantId,
                                       WorkAreaCatalogueSeeder workAreaCatalogueSeeder,
                                       WorkAreaMasterRepository workAreaMasterRepository,
                                       WorkAreaInstanceRepository workAreaInstanceRepository,
                                       ResourceRepository resourceRepository,
                                       ResourcePoolRepository resourcePoolRepository,
                                       RequirementTemplateRepository requirementTemplateRepository,
                                       StandRepository standRepository) {
        this.enabled = enabled;
        this.tenantId = tenantId;
        this.workAreaCatalogueSeeder = workAreaCatalogueSeeder;
        this.workAreaMasterRepository = workAreaMasterRepository;
        this.workAreaInstanceRepository = workAreaInstanceRepository;
        this.resourceRepository = resourceRepository;
        this.resourcePoolRepository = resourcePoolRepository;
        this.requirementTemplateRepository = requirementTemplateRepository;
        this.standRepository = standRepository;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!enabled) {
            log.info("Workforce demo fixtures disabled (aeroops.workforce.demo-fixtures-enabled=false).");
            return;
        }
        TenantContext.set(tenantId);
        ActorContext.set("workforce-demo-seed");
        try {
            seed();
        } finally {
            TenantContext.clear();
            ActorContext.clear();
        }
    }

    @Transactional
    public void seed() {
        workAreaCatalogueSeeder.seed();

        WorkAreaMaster ramp = workAreaMasterRepository.findBySourceCode("RAMP").orElseThrow();
        WorkAreaMaster loadControl = workAreaMasterRepository.findBySourceCode("CLC _ LOADCONTROL").orElseThrow();

        List<String> realTerminals = standRepository.findByTenantId(tenantId).stream()
                .map(Stand::getTerminal)
                .filter(t -> t != null && !t.isBlank())
                .distinct()
                .sorted()
                .toList();
        // Prefer the tenant's own real terminal codes (never invent one that looks real);
        // only fall back to an explicitly-fictitious label if fewer than two real terminals
        // are configured for this tenant's stands.
        String terminalA = realTerminals.size() > 0 ? realTerminals.get(0) : "DEMO-T1";
        String terminalB = realTerminals.size() > 1 ? realTerminals.get(1) : "DEMO-T2";

        WorkAreaInstance rampAtA = getOrCreateInstance(ramp.getId(), WorkAreaInstance.SCOPE_TERMINAL, terminalA, "Ground Handling Co. (demo)");
        WorkAreaInstance rampAtB = getOrCreateInstance(ramp.getId(), WorkAreaInstance.SCOPE_TERMINAL, terminalB, "Ground Handling Co. (demo)");
        WorkAreaInstance sharedLoadControl = getOrCreateInstance(loadControl.getId(), WorkAreaInstance.SCOPE_SHARED, null, "Central Load Control (demo)");

        seedRampAgentsIfAbsent(rampAtA.getId());
        seedPoolIfAbsent(rampAtA.getId());
        seedRequirementTemplateIfAbsent(ramp.getId());

        log.info("Workforce demo fixtures seeded: RAMP@{}, RAMP@{}, shared {} (instance {}).",
                terminalA, terminalB, loadControl.getSourceCode(), sharedLoadControl.getId());
    }

    private WorkAreaInstance getOrCreateInstance(java.util.UUID masterId, String scope, String terminal, String organization) {
        if (WorkAreaInstance.SCOPE_TERMINAL.equals(scope)) {
            Optional<WorkAreaInstance> existing = workAreaInstanceRepository
                    .findByTenantIdAndMasterIdAndScopeAndTerminal(tenantId, masterId, scope, terminal);
            if (existing.isPresent()) {
                return existing.get();
            }
        } else {
            List<WorkAreaInstance> existing = workAreaInstanceRepository
                    .findByTenantIdAndMasterIdAndScope(tenantId, masterId, scope);
            if (!existing.isEmpty()) {
                return existing.get(0);
            }
        }
        WorkAreaInstance instance = WorkAreaInstance.create(tenantId, masterId, scope, terminal, organization, Allocation.LOCATION_AT_STAND);
        workAreaInstanceRepository.save(instance);
        return instance;
    }

    private void seedRampAgentsIfAbsent(java.util.UUID homeInstanceId) {
        List<Resource> existing = resourceRepository.findByTenantIdOrderByDisplayNameAsc(tenantId);
        boolean alreadySeeded = existing.stream().anyMatch(r -> "Demo Ramp Agent 1".equals(r.getDisplayName()));
        if (alreadySeeded) {
            return;
        }
        for (int i = 1; i <= 6; i++) {
            resourceRepository.save(Resource.create(tenantId, Resource.KIND_PERSON, "Ground Handling Co. (demo)",
                    "RAMP_AGENT", "Demo Ramp Agent " + i, null, null, homeInstanceId));
        }
    }

    private void seedPoolIfAbsent(java.util.UUID rampInstanceId) {
        List<ResourcePool> existing = resourcePoolRepository.findByTenantIdAndWorkAreaInstanceId(tenantId, rampInstanceId);
        if (!existing.isEmpty()) {
            return;
        }
        Instant now = Instant.now();
        resourcePoolRepository.save(ResourcePool.create(tenantId, rampInstanceId, "RAMP_AGENT", 5,
                now.minusSeconds(3600), now.plusSeconds(30L * 24 * 3600)));
    }

    private void seedRequirementTemplateIfAbsent(java.util.UUID rampMasterId) {
        List<RequirementTemplate> existing = requirementTemplateRepository.findByTenantId(tenantId);
        boolean alreadySeeded = existing.stream().anyMatch(t -> rampMasterId.equals(t.getWorkAreaMasterId())
                && "GENERIC".equals(t.getAircraftCategory()));
        if (alreadySeeded) {
            return;
        }
        // Example only — not a staffing standard (acceptance scenario 3's own wording).
        requirementTemplateRepository.save(RequirementTemplate.demoFixture(
                tenantId, "GENERIC", "TURNAROUND", rampMasterId, "RAMP_AGENT", 4, 0, 30, 1));
        requirementTemplateRepository.save(RequirementTemplate.demoFixture(
                tenantId, "GENERIC", "ARRIVAL", rampMasterId, "RAMP_AGENT", 4, 0, 30, 1));
        requirementTemplateRepository.save(RequirementTemplate.demoFixture(
                tenantId, "GENERIC", "DEPARTURE", rampMasterId, "RAMP_AGENT", 4, 0, 30, 1));
    }
}
