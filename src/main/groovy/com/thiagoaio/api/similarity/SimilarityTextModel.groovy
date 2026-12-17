package com.thiagoaio.api.similarity

import jakarta.persistence.*

@Entity(name = 'similarity_texts')
class SimilarityTextModel {

    @Id
    @GeneratedValue
    UUID id

    @Column(nullable = false)
    Integer position

    @Column
    String label

    @Column(nullable = false, columnDefinition = 'TEXT')
    String content
}
