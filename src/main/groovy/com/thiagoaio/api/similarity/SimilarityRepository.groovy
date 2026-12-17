package com.thiagoaio.api.similarity

import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param

interface SimilarityRepository extends JpaRepository<SimilarityJobModel, UUID> {

    Page<SimilarityJobModel> findAllByUserIdOrderByCreatedAtDesc(UUID userId, Pageable pageable)

    SimilarityJobModel findByIdAndUserId(UUID id, UUID userId)

    /**
     * Pega o próximo job pendente e trava a linha.
     * SKIP LOCKED faz com que vários workers (ou várias instâncias da API)
     * nunca peguem o mesmo job: quem chegar depois pula a linha travada.
     */
    @Query(value = """
        SELECT * FROM similarity_jobs
        WHERE status = 'PENDING'
        ORDER BY created_at
        LIMIT 1
        FOR UPDATE SKIP LOCKED
    """, nativeQuery = true)
    SimilarityJobModel lockNextPending()

    /**
     * Jobs que ficaram presos em PROCESSING (ex.: a API caiu no meio do processamento)
     * voltam para a fila, ou falham se já passaram do limite de tentativas.
     */
    @Modifying
    @Query(value = """
        UPDATE similarity_jobs
        SET status = CASE WHEN attempts >= :maxAttempts THEN 'FAILED' ELSE 'PENDING' END,
            error = CASE WHEN attempts >= :maxAttempts THEN 'Limite de tentativas excedido.' ELSE error END
        WHERE status = 'PROCESSING'
          AND started_at < now() - make_interval(mins => :timeoutMinutes)
    """, nativeQuery = true)
    int requeueStuckJobs(@Param('timeoutMinutes') int timeoutMinutes, @Param('maxAttempts') int maxAttempts)
}
