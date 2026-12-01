package com.aeroops.resourcing;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/** A generated, per-visit resource requirement. Only ever created by an explicit
 * "generate requirements" request (see VisitResourceService) — never silently regenerated
 * when a flight's times/registration/stand change afterward (spec §5's impact-review rule). */
@Entity
@Table(name = "requirement")
public class Requirement {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private String tenantId;

    @Column(name = "visit_id", nullable = false)
    private UUID visitId;

    @Column(name = "leg_id")
    private UUID legId;

    @Column(name = "task_ref")
    private String taskRef;

    @Column(name = "work_area_instance_id", nullable = false)
    private UUID workAreaInstanceId;

    @Column(name = "role_or_type", nullable = false)
    private String roleOrType;

    @Column(nullable = false)
    private int quantity;

    @Column(name = "window_start", nullable = false)
    private Instant windowStart;

    @Column(name = "window_end", nullable = false)
    private Instant windowEnd;

    @Column(name = "template_version")
    private Integer templateVersion;

    protected Requirement() {
        // JPA
    }

    private Requirement(UUID id, String tenantId, UUID visitId, UUID legId, String taskRef,
                         UUID workAreaInstanceId, String roleOrType, int quantity,
                         Instant windowStart, Instant windowEnd, Integer templateVersion) {
        this.id = id;
        this.tenantId = tenantId;
        this.visitId = visitId;
        this.legId = legId;
        this.taskRef = taskRef;
        this.workAreaInstanceId = workAreaInstanceId;
        this.roleOrType = roleOrType;
        this.quantity = quantity;
        this.windowStart = windowStart;
        this.windowEnd = windowEnd;
        this.templateVersion = templateVersion;
    }

    public static Requirement fromTemplate(String tenantId, UUID visitId, UUID legId, UUID workAreaInstanceId,
                                            String roleOrType, int quantity, Instant windowStart, Instant windowEnd,
                                            int templateVersion) {
        return new Requirement(UUID.randomUUID(), tenantId, visitId, legId, null, workAreaInstanceId,
                roleOrType, quantity, windowStart, windowEnd, templateVersion);
    }

    public UUID getId() {
        return id;
    }

    public String getTenantId() {
        return tenantId;
    }

    public UUID getVisitId() {
        return visitId;
    }

    public UUID getLegId() {
        return legId;
    }

    public String getTaskRef() {
        return taskRef;
    }

    public UUID getWorkAreaInstanceId() {
        return workAreaInstanceId;
    }

    public String getRoleOrType() {
        return roleOrType;
    }

    public int getQuantity() {
        return quantity;
    }

    public Instant getWindowStart() {
        return windowStart;
    }

    public Instant getWindowEnd() {
        return windowEnd;
    }

    public Integer getTemplateVersion() {
        return templateVersion;
    }
}
