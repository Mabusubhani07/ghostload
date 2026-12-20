package io.ghostload.controlplane.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "benchmark_experiments")
public class BenchmarkExperimentEntity {
    @Id @Column(length = 36) private String id;
    @Column(name = "organization_id", nullable = false, length = 36) private String organizationId;
    @Column(name = "environment_id", nullable = false, length = 36) private String environmentId;
    @Column(nullable = false, length = 160) private String name;
    @Column(nullable = false, length = 24) private String mode;
    @Column(name = "random_seed", nullable = false) private long randomSeed;
    @Column(name = "scenarios_executed", nullable = false) private int scenariosExecuted;
    @Column(name = "true_positives", nullable = false) private int truePositives;
    @Column(name = "false_positives", nullable = false) private int falsePositives;
    @Column(name = "false_negatives", nullable = false) private int falseNegatives;
    @Column(name = "true_negatives", nullable = false) private int trueNegatives;
    @Column(name = "precision_score") private Double precisionScore;
    @Column(name = "recall_score") private Double recallScore;
    @Column(name = "f1_score") private Double f1Score;
    @Column(name = "false_positive_rate") private Double falsePositiveRate;
    @Column(name = "total_measured_cpu_ms", nullable = false) private long totalMeasuredCpuMs;
    @Column(name = "avoidable_cpu_ms", nullable = false) private long avoidableCpuMs;
    @Column(name = "detection_latency_ms", nullable = false) private long detectionLatencyMs;
    @Column(name = "details_json", columnDefinition = "TEXT") private String detailsJson;
    @Column(name = "executed_by_email", nullable = false, length = 255) private String executedByEmail;
    @Column(name = "created_at", nullable = false) private Instant createdAt;

    public BenchmarkExperimentEntity() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getOrganizationId() { return organizationId; }
    public void setOrganizationId(String organizationId) { this.organizationId = organizationId; }
    public String getEnvironmentId() { return environmentId; }
    public void setEnvironmentId(String environmentId) { this.environmentId = environmentId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getMode() { return mode; }
    public void setMode(String mode) { this.mode = mode; }
    public long getRandomSeed() { return randomSeed; }
    public void setRandomSeed(long randomSeed) { this.randomSeed = randomSeed; }
    public int getScenariosExecuted() { return scenariosExecuted; }
    public void setScenariosExecuted(int scenariosExecuted) { this.scenariosExecuted = scenariosExecuted; }
    public int getTruePositives() { return truePositives; }
    public void setTruePositives(int truePositives) { this.truePositives = truePositives; }
    public int getFalsePositives() { return falsePositives; }
    public void setFalsePositives(int falsePositives) { this.falsePositives = falsePositives; }
    public int getFalseNegatives() { return falseNegatives; }
    public void setFalseNegatives(int falseNegatives) { this.falseNegatives = falseNegatives; }
    public int getTrueNegatives() { return trueNegatives; }
    public void setTrueNegatives(int trueNegatives) { this.trueNegatives = trueNegatives; }
    public Double getPrecisionScore() { return precisionScore; }
    public void setPrecisionScore(Double precisionScore) { this.precisionScore = precisionScore; }
    public Double getRecallScore() { return recallScore; }
    public void setRecallScore(Double recallScore) { this.recallScore = recallScore; }
    public Double getF1Score() { return f1Score; }
    public void setF1Score(Double f1Score) { this.f1Score = f1Score; }
    public Double getFalsePositiveRate() { return falsePositiveRate; }
    public void setFalsePositiveRate(Double falsePositiveRate) { this.falsePositiveRate = falsePositiveRate; }
    public long getTotalMeasuredCpuMs() { return totalMeasuredCpuMs; }
    public void setTotalMeasuredCpuMs(long totalMeasuredCpuMs) { this.totalMeasuredCpuMs = totalMeasuredCpuMs; }
    public long getAvoidableCpuMs() { return avoidableCpuMs; }
    public void setAvoidableCpuMs(long avoidableCpuMs) { this.avoidableCpuMs = avoidableCpuMs; }
    public long getDetectionLatencyMs() { return detectionLatencyMs; }
    public void setDetectionLatencyMs(long detectionLatencyMs) { this.detectionLatencyMs = detectionLatencyMs; }
    public String getDetailsJson() { return detailsJson; }
    public void setDetailsJson(String detailsJson) { this.detailsJson = detailsJson; }
    public String getExecutedByEmail() { return executedByEmail; }
    public void setExecutedByEmail(String executedByEmail) { this.executedByEmail = executedByEmail; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
