package io.ghostload.controlplane.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "finding_comments")
public class FindingCommentEntity {
    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "organization_id", nullable = false, length = 36)
    private String organizationId;

    @Column(name = "finding_id", nullable = false, length = 36)
    private String findingId;

    @Column(name = "author_user_id", nullable = false, length = 36)
    private String authorUserId;

    @Column(name = "author_email", nullable = false, length = 255)
    private String authorEmail;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String body;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public FindingCommentEntity() {}

    public FindingCommentEntity(String id, String organizationId, String findingId, String authorUserId,
                                String authorEmail, String body, Instant createdAt) {
        this.id = id;
        this.organizationId = organizationId;
        this.findingId = findingId;
        this.authorUserId = authorUserId;
        this.authorEmail = authorEmail;
        this.body = body;
        this.createdAt = createdAt;
    }

    public String getId() { return id; }
    public String getOrganizationId() { return organizationId; }
    public String getFindingId() { return findingId; }
    public String getAuthorUserId() { return authorUserId; }
    public String getAuthorEmail() { return authorEmail; }
    public String getBody() { return body; }
    public Instant getCreatedAt() { return createdAt; }
}
