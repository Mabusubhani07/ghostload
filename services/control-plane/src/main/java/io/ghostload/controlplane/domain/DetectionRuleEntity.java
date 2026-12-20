package io.ghostload.controlplane.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "detection_rules")
public class DetectionRuleEntity {
    @Id
    @Column(name = "rule_id", length = 64)
    private String ruleId;

    @Column(nullable = false, length = 32)
    private String version;

    @Column(nullable = false, length = 160)
    private String name;

    @Column(nullable = false, length = 64)
    private String category;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    @Column(name = "required_telemetry", nullable = false, columnDefinition = "TEXT")
    private String requiredTelemetry;

    @Column(name = "known_limitations", nullable = false, columnDefinition = "TEXT")
    private String knownLimitations;

    @Column(name = "default_thresholds_json", nullable = false, columnDefinition = "TEXT")
    private String defaultThresholdsJson;

    @Column(name = "enabled_by_default", nullable = false)
    private boolean enabledByDefault = true;

    public DetectionRuleEntity() {}

    public String getRuleId() { return ruleId; }
    public String getVersion() { return version; }
    public String getName() { return name; }
    public String getCategory() { return category; }
    public String getDescription() { return description; }
    public String getRequiredTelemetry() { return requiredTelemetry; }
    public String getKnownLimitations() { return knownLimitations; }
    public String getDefaultThresholdsJson() { return defaultThresholdsJson; }
    public boolean isEnabledByDefault() { return enabledByDefault; }
}
