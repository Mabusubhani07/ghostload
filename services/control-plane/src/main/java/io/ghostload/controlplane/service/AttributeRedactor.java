package io.ghostload.controlplane.service;

import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Component
public class AttributeRedactor {

    private static final Set<String> SENSITIVE_TOKENS = Set.of(
            "password", "passwd", "secret", "token", "authorization",
            "cookie", "api_key", "apikey", "credit_card", "card_number", "ssn", "private_key"
    );

    public Map<String, String> redact(Map<String, String> input) {
        if (input == null || input.isEmpty()) {
            return Map.of();
        }
        Map<String, String> out = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : input.entrySet()) {
            if (entry.getKey() == null) continue;
            String lower = entry.getKey().toLowerCase(Locale.ROOT);
            boolean sensitive = SENSITIVE_TOKENS.stream().anyMatch(lower::contains);
            out.put(entry.getKey(), sensitive ? "[REDACTED]" : entry.getValue());
        }
        return out;
    }
}
