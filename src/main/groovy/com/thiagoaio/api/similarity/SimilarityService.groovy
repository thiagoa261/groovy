package com.thiagoaio.api.similarity

import com.thiagoaio.api.similarity.dto.SimilarityDto
import com.thiagoaio.api.user.UserService
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

import java.time.LocalDateTime

@Service
class SimilarityService {

    @Autowired
    private SimilarityRepository similarityRepository

    @Autowired
    private UserService userService

    ResponseEntity<?> createJob(UUID userId, SimilarityDto body) {
        try {
            SimilarityJobModel job = new SimilarityJobModel(
                    userId: userId,
                    minWords: body.minWords ?: 4,
                    maxGap: body.maxGap != null ? body.maxGap : 2,
                    status: SimilarityStatus.PENDING,
            )
            body.texts.eachWithIndex { text, int i ->
                job.texts << new SimilarityTextModel(position: i, label: text.label, content: text.content)
            }

            var saved = similarityRepository.save(job)
            return ResponseEntity.status(HttpStatus.ACCEPTED).body([id: saved.id, status: saved.status])
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(e.getMessage())
        }
    }

    @Transactional(readOnly = true)
    ResponseEntity<?> listJobs(UUID userId, int page, int size, UUID filterUserId) {
        try {
            if (page < 0) return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("page deve ser maior ou igual a 0.")
            if (size < 1 || size > 100) return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("size deve estar entre 1 e 100.")

            boolean admin = isAdmin(userId)
            if (!admin && filterUserId != null && filterUserId != userId)
                return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Acesso restrito a administradores.")

            UUID ownerId = admin ? filterUserId : userId
            var jobs = ownerId != null
                    ? similarityRepository.findAllByUserIdOrderByCreatedAtDesc(ownerId, PageRequest.of(page, size))
                    : similarityRepository.findAll(PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, 'createdAt')))
            return ResponseEntity.status(HttpStatus.OK).body([
                    content      : jobs.content.collect { toSummary(it) },
                    page         : jobs.number,
                    size         : jobs.size,
                    totalElements: jobs.totalElements,
                    totalPages   : jobs.totalPages,
            ])
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(e.getMessage())
        }
    }

    @Transactional(readOnly = true)
    ResponseEntity<?> getJob(UUID userId, UUID id) {
        try {
            var job = isAdmin(userId)
                    ? similarityRepository.findById(id).orElse(null)
                    : similarityRepository.findByIdAndUserId(id, userId)
            if (job == null) return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Análise não encontrada.")

            var response = toSummary(job)
            response.texts = job.texts.collect { [index: it.position, label: it.label, content: it.content] }
            response.result = job.result
            response.error = job.error
            return ResponseEntity.status(HttpStatus.OK).body(response)
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(e.getMessage())
        }
    }

    @Transactional
    UUID claimNextJob() {
        var job = similarityRepository.lockNextPending()
        if (job == null) return null

        job.status = SimilarityStatus.PROCESSING
        job.startedAt = LocalDateTime.now()
        job.attempts = job.attempts + 1
        similarityRepository.save(job)
        return job.id
    }

    @Transactional
    void processJob(UUID id) {
        var job = similarityRepository.findById(id).orElse(null)
        if (job == null || job.status != SimilarityStatus.PROCESSING) return

        try {
            job.result = SimilarityCalculator.calculate(
                    job.texts.collect { it.content },
                    job.texts.collect { it.label ?: "Texto ${it.position + 1}".toString() },
                    job.minWords,
                    job.maxGap,
            )
            job.status = SimilarityStatus.DONE
            job.error = null
        } catch (Exception e) {
            job.status = SimilarityStatus.FAILED
            job.error = e.getMessage() ?: e.class.simpleName
        }
        job.finishedAt = LocalDateTime.now()
        similarityRepository.save(job)
    }

    @Transactional
    int requeueStuckJobs(int timeoutMinutes, int maxAttempts) {
        return similarityRepository.requeueStuckJobs(timeoutMinutes, maxAttempts)
    }

    private boolean isAdmin(UUID userId) {
        var user = userService.findById(userId)
        return user != null && user.admin
    }

    private static Map<String, Object> toSummary(SimilarityJobModel job) {
        return [
                id        : job.id,
                userId    : job.userId,
                status    : job.status,
                minWords  : job.minWords,
                maxGap    : job.maxGap,
                createdAt : job.createdAt,
                startedAt : job.startedAt,
                finishedAt: job.finishedAt,
        ] as Map<String, Object>
    }
}
