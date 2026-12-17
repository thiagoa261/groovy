package com.thiagoaio.api.similarity

import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Value
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component

/**
 * Consumidor da fila. A fila é a própria tabela similarity_jobs no Postgres:
 * a cada intervalo o worker esvazia os jobs PENDING, um por vez.
 * Pode rodar em várias instâncias da API ao mesmo tempo (FOR UPDATE SKIP LOCKED).
 */
@Component
class SimilarityWorker {

    private static final Logger log = LoggerFactory.getLogger(SimilarityWorker)

    @Autowired
    private SimilarityService similarityService

    @Value('${similarity.worker.timeout-minutes:10}')
    private int timeoutMinutes

    @Value('${similarity.worker.max-attempts:3}')
    private int maxAttempts

    @Scheduled(fixedDelayString = '${similarity.worker.delay-ms:2000}')
    void consume() {
        UUID id
        while ((id = similarityService.claimNextJob()) != null) {
            try {
                similarityService.processJob(id)
            } catch (Exception e) {
                // se falhar fora do cálculo (ex.: banco), o job fica em PROCESSING e é recuperado pelo requeue
                log.error("Erro ao processar análise {}", id, e)
            }
        }
    }

    @Scheduled(fixedDelayString = '${similarity.worker.requeue-delay-ms:60000}')
    void requeueStuck() {
        int count = similarityService.requeueStuckJobs(timeoutMinutes, maxAttempts)
        if (count > 0) log.warn("{} análise(s) travada(s) devolvida(s) para a fila", count)
    }
}
