package io.ghostload.controlplane.domain;

public enum Role {
    ORGANIZATION_OWNER,
    ADMINISTRATOR,
    ENGINEERING_MANAGER,
    SITE_RELIABILITY_ENGINEER,
    DEVELOPER,
    FINANCIAL_ANALYST,
    READ_ONLY_VIEWER;

    public boolean canManageOrg() {
        return this == ORGANIZATION_OWNER || this == ADMINISTRATOR;
    }

    public boolean canManageCredentials() {
        return this == ORGANIZATION_OWNER || this == ADMINISTRATOR || this == SITE_RELIABILITY_ENGINEER || this == DEVELOPER;
    }

    public boolean canTriageFindings() {
        return this != READ_ONLY_VIEWER && this != FINANCIAL_ANALYST;
    }
}
