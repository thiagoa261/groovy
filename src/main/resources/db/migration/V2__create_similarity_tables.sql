CREATE TABLE similarity_jobs (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users (id),
    status VARCHAR(20) NOT NULL,
    min_words INTEGER NOT NULL,
    result JSONB,
    error TEXT,
    attempts INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMP DEFAULT now(),
    started_at TIMESTAMP,
    finished_at TIMESTAMP
);

-- usado pelo worker para buscar o próximo job da fila
CREATE INDEX idx_similarity_jobs_status_created ON similarity_jobs (status, created_at);
CREATE INDEX idx_similarity_jobs_user ON similarity_jobs (user_id, created_at DESC);

CREATE TABLE similarity_texts (
    id UUID PRIMARY KEY,
    job_id UUID NOT NULL REFERENCES similarity_jobs (id) ON DELETE CASCADE,
    position INTEGER NOT NULL,
    label VARCHAR(255),
    content TEXT NOT NULL
);

CREATE INDEX idx_similarity_texts_job ON similarity_texts (job_id, position);
