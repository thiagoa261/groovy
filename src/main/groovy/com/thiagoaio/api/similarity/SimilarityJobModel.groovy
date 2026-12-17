package com.thiagoaio.api.similarity

import jakarta.persistence.*
import org.hibernate.annotations.CreationTimestamp
import org.hibernate.annotations.JdbcTypeCode
import org.hibernate.type.SqlTypes

import java.time.LocalDateTime

@Entity(name = 'similarity_jobs')
class SimilarityJobModel {

    @Id
    @GeneratedValue
    UUID id

    @Column(nullable = false)
    UUID userId

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    SimilarityStatus status = SimilarityStatus.PENDING

    @Column(nullable = false)
    Integer minWords

    @Column(nullable = false)
    Integer maxGap = 2

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = 'jsonb')
    Map<String, Object> result

    @Column(columnDefinition = 'TEXT')
    String error

    @Column(nullable = false)
    Integer attempts = 0

    @CreationTimestamp
    LocalDateTime createdAt

    LocalDateTime startedAt

    LocalDateTime finishedAt

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @JoinColumn(name = 'job_id', nullable = false)
    @OrderBy('position ASC')
    List<SimilarityTextModel> texts = []
}
