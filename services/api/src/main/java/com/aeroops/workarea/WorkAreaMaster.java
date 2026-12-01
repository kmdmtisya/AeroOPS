package com.aeroops.workarea;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * One of the 33 unique supplied work-area source codes (see
 * docs/AEROOPS_WORKAREA_RESOURCE_ALLOCATION.md §2). {@link #sourceCode} is preserved exactly
 * as supplied and never re-derived; {@link #id} is the stable internal identity everything
 * else references. Most {@link #descriptionStatus} values start UNVERIFIED — this entity
 * must never silently imply a confirmed meaning for an undocumented abbreviation.
 */
@Entity
@Table(name = "work_area_master")
public class WorkAreaMaster {

    public static final String STATUS_PROPOSED = "PROPOSED";
    public static final String STATUS_UNVERIFIED = "UNVERIFIED";
    public static final String STATUS_CONFIRMED = "CONFIRMED";

    @Id
    private UUID id;

    @Column(name = "source_code", nullable = false)
    private String sourceCode;

    @Column(name = "display_label", nullable = false)
    private String displayLabel;

    private String aliases;

    @Column(name = "description_status", nullable = false)
    private String descriptionStatus;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "effective_from", nullable = false)
    private Instant effectiveFrom;

    @Column(name = "effective_to")
    private Instant effectiveTo;

    protected WorkAreaMaster() {
        // JPA
    }

    private WorkAreaMaster(UUID id, String sourceCode, String displayLabel, String descriptionStatus) {
        this.id = id;
        this.sourceCode = sourceCode;
        this.displayLabel = displayLabel;
        this.descriptionStatus = descriptionStatus;
        this.active = true;
        this.effectiveFrom = Instant.now();
    }

    public static WorkAreaMaster seed(String sourceCode, String displayLabel, String descriptionStatus) {
        return new WorkAreaMaster(UUID.randomUUID(), sourceCode, displayLabel, descriptionStatus);
    }

    public void relabel(String displayLabel, String aliases, String descriptionStatus) {
        this.displayLabel = displayLabel;
        this.aliases = aliases;
        this.descriptionStatus = descriptionStatus;
    }

    public void deactivate() {
        this.active = false;
        this.effectiveTo = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public String getSourceCode() {
        return sourceCode;
    }

    public String getDisplayLabel() {
        return displayLabel;
    }

    public String getAliases() {
        return aliases;
    }

    public String getDescriptionStatus() {
        return descriptionStatus;
    }

    public boolean isActive() {
        return active;
    }

    public Instant getEffectiveFrom() {
        return effectiveFrom;
    }

    public Instant getEffectiveTo() {
        return effectiveTo;
    }
}
