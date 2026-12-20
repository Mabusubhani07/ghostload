package io.ghostload.controlplane.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.ghostload.controlplane.config.AuthenticatedUser;
import io.ghostload.controlplane.domain.EnvironmentEntity;
import io.ghostload.controlplane.domain.FindingEntity;
import io.ghostload.controlplane.domain.GeneratedReportEntity;
import io.ghostload.controlplane.repository.FindingRepository;
import io.ghostload.controlplane.repository.GeneratedReportRepository;
import io.ghostload.controlplane.service.AuditService;
import io.ghostload.controlplane.service.CostIntelligenceEngine;
import io.ghostload.controlplane.service.OverviewService;
import io.ghostload.controlplane.service.TenantAccessService;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/reports")
public class ReportController {

    private final TenantAccessService tenantAccessService;
    private final OverviewService overviewService;
    private final CostIntelligenceEngine costEngine;
    private final FindingRepository findingRepository;
    private final GeneratedReportRepository reportRepository;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    public ReportController(TenantAccessService tenantAccessService,
                            OverviewService overviewService,
                            CostIntelligenceEngine costEngine,
                            FindingRepository findingRepository,
                            GeneratedReportRepository reportRepository,
                            AuditService auditService,
                            ObjectMapper objectMapper) {
        this.tenantAccessService = tenantAccessService;
        this.overviewService = overviewService;
        this.costEngine = costEngine;
        this.findingRepository = findingRepository;
        this.reportRepository = reportRepository;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
    }

    @GetMapping
    public List<GeneratedReportEntity> history(@AuthenticationPrincipal AuthenticatedUser user,
                                               @RequestParam String environmentId) {
        EnvironmentEntity env = tenantAccessService.requireEnvironmentAccess(user, environmentId);
        return reportRepository.findByOrganizationIdAndEnvironmentIdOrderByCreatedAtDesc(env.getOrganizationId(), env.getId());
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> export(@AuthenticationPrincipal AuthenticatedUser user,
                                         @RequestParam String environmentId,
                                         @RequestParam(defaultValue = "json") String format) throws Exception {
        EnvironmentEntity env = tenantAccessService.requireEnvironmentAccess(user, environmentId);
        String fmt = format.trim().toLowerCase(Locale.ROOT);

        Map<String, Object> overview = overviewService.getEnvironmentOverview(user, environmentId);
        Map<String, Object> cost = costEngine.calculateCostSummary(user, environmentId);
        List<FindingEntity> findings = findingRepository
                .findByOrganizationIdAndEnvironmentIdOrderByLastDetectedAtDesc(env.getOrganizationId(), env.getId(), PageRequest.of(0, 200));

        GeneratedReportEntity meta = new GeneratedReportEntity();
        meta.setId(UUID.randomUUID().toString());
        meta.setOrganizationId(env.getOrganizationId());
        meta.setEnvironmentId(env.getId());
        meta.setReportType("WASTE_INTELLIGENCE_INVESTIGATION");
        meta.setFormat(fmt.toUpperCase(Locale.ROOT));
        meta.setGeneratedByEmail(user.email());
        meta.setFindingsIncluded(findings.size());
        meta.setCreatedAt(Instant.now());
        reportRepository.save(meta);
        auditService.record(env.getOrganizationId(), user.userId(), user.email(), "REPORT_EXPORTED",
                "REPORT", meta.getId(), Map.of("format", meta.getFormat(), "findings", findings.size()));

        if ("csv".equals(fmt)) {
            StringBuilder csv = new StringBuilder();
            csv.append("finding_id,rule_id,rule_version,service,operation,severity,confidence,status,occurrences,post_cancel_ms,avoidable_cpu_ms,last_detected_at\n");
            for (FindingEntity f : findings) {
                csv.append(esc(f.getId())).append(',')
                        .append(esc(f.getRuleId())).append(',')
                        .append(esc(f.getRuleVersion())).append(',')
                        .append(esc(f.getServiceName())).append(',')
                        .append(esc(f.getOperationName())).append(',')
                        .append(f.getSeverity()).append(',')
                        .append(f.getConfidence()).append(',')
                        .append(f.getStatus()).append(',')
                        .append(f.getOccurrenceCount()).append(',')
                        .append(f.getPostCancelDurationMs() != null ? f.getPostCancelDurationMs() : "").append(',')
                        .append(f.getAvoidableCpuMs() != null ? f.getAvoidableCpuMs() : "").append(',')
                        .append(f.getLastDetectedAt()).append('\n');
            }
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"ghostload-report-" + env.getSlug() + ".csv\"")
                    .contentType(MediaType.parseMediaType("text/csv; charset=utf-8"))
                    .body(csv.toString().getBytes(StandardCharsets.UTF_8));
        }

        if ("pdf".equals(fmt)) {
            byte[] pdf = buildValidPdfReport(env, overview, cost, findings);
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"ghostload-report-" + env.getSlug() + ".pdf\"")
                    .contentType(MediaType.APPLICATION_PDF)
                    .body(pdf);
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("reportId", meta.getId());
        payload.put("generatedAt", meta.getCreatedAt().toString());
        payload.put("generatedBy", user.email());
        payload.put("environment", Map.of("id", env.getId(), "name", env.getName(), "workloadLab", env.isWorkloadLab()));
        payload.put("overview", overview);
        payload.put("costSummary", cost);
        payload.put("findings", findings);

        byte[] json = objectMapper.writerWithDefaultPrettyPrinter().writeValueAsBytes(payload);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"ghostload-report-" + env.getSlug() + ".json\"")
                .contentType(MediaType.APPLICATION_JSON)
                .body(json);
    }

    private String esc(String v) {
        if (v == null) return "";
        if (v.contains(",") || v.contains("\"") || v.contains("\n")) {
            return "\"" + v.replace("\"", "\"\"") + "\"";
        }
        return v;
    }

    /**
     * Generates a standards-compliant PDF 1.4 binary document directly from real persisted telemetry.
     */
    private byte[] buildValidPdfReport(EnvironmentEntity env, Map<String, Object> overview,
                                       Map<String, Object> cost, List<FindingEntity> findings) {
        List<String> lines = new ArrayList<>();
        lines.add("GHOSTLOAD INFRASTRUCTURE INTELLIGENCE REPORT");
        lines.add("Environment: " + env.getName() + " (" + env.getEnvType() + ")" + (env.isWorkloadLab() ? " [WORKLOAD LAB]" : ""));
        lines.add("Generated At: " + Instant.now());
        lines.add("----------------------------------------------------------------------");
        lines.add("Active Services: " + overview.get("activeServices") + " | Monitored Operations: " + overview.get("totalMonitoredOperations"));
        lines.add("Open Findings: " + overview.get("openFindings") + " | Confirmed Avoidable CPU: " + overview.get("confirmedAvoidableCpuMs") + " ms");
        lines.add("Currency: " + cost.get("currency") + " | Estimated Avoidable Cost: " + cost.get("estimatedAvoidableCost")
                + " | Potential Reclaimable: " + cost.get("potentialReclaimableSavings"));
        lines.add("----------------------------------------------------------------------");
        lines.add("VERIFIED FINDINGS (" + findings.size() + "):");
        int count = 0;
        for (FindingEntity f : findings) {
            if (++count > 25) break;
            lines.add(count + ". [" + f.getRuleId() + " / " + f.getConfidence() + " / " + f.getSeverity() + "] "
                    + f.getServiceName() + " - " + truncate(f.getTitle(), 72));
        }
        if (findings.isEmpty()) {
            lines.add("No computational waste findings recorded in this environment.");
        }

        StringBuilder stream = new StringBuilder();
        stream.append("BT\n/F1 10 Tf\n48 760 Td\n14 TL\n");
        for (String line : lines) {
            String safe = line.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)").replaceAll("[^\\x20-\\x7E]", " ");
            stream.append("(").append(safe).append(") Tj T*\n");
        }
        stream.append("ET\n");
        byte[] contentBytes = stream.toString().getBytes(StandardCharsets.US_ASCII);

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        List<Integer> offsets = new ArrayList<>();
        writeAscii(baos, "%PDF-1.4\n");

        offsets.add(baos.size());
        writeAscii(baos, "1 0 obj << /Type /Catalog /Pages 2 0 R >> endobj\n");
        offsets.add(baos.size());
        writeAscii(baos, "2 0 obj << /Type /Pages /Kids [3 0 R] /Count 1 >> endobj\n");
        offsets.add(baos.size());
        writeAscii(baos, "3 0 obj << /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Contents 4 0 R /Resources << /Font << /F1 5 0 R >> >> >> endobj\n");
        offsets.add(baos.size());
        writeAscii(baos, "4 0 obj << /Length " + contentBytes.length + " >> stream\n");
        baos.writeBytes(contentBytes);
        writeAscii(baos, "endstream endobj\n");
        offsets.add(baos.size());
        writeAscii(baos, "5 0 obj << /Type /Font /Subtype /Type1 /BaseFont /Courier >> endobj\n");

        int xrefOffset = baos.size();
        writeAscii(baos, "xref\n0 " + (offsets.size() + 1) + "\n0000000000 65535 f \n");
        for (int off : offsets) {
            writeAscii(baos, String.format("%010d 00000 n \n", off));
        }
        writeAscii(baos, "trailer << /Size " + (offsets.size() + 1) + " /Root 1 0 R >>\nstartxref\n" + xrefOffset + "\n%%EOF\n");
        return baos.toByteArray();
    }

    private void writeAscii(ByteArrayOutputStream out, String s) {
        out.writeBytes(s.getBytes(StandardCharsets.US_ASCII));
    }

    private String truncate(String s, int max) {
        return s.length() > max ? s.substring(0, max - 3) + "..." : s;
    }
}
