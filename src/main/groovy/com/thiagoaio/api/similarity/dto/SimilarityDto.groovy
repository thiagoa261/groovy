package com.thiagoaio.api.similarity.dto

import jakarta.validation.Valid
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size

class SimilarityDto {

    @NotNull(message = 'Textos são obrigatórios')
    @Size(min = 2, max = 10, message = 'Envie entre 2 e 10 textos')
    @Valid
    List<SimilarityTextDto> texts

    // tamanho mínimo (em palavras) para um trecho ser considerado "em comum"
    @Min(value = 2, message = 'minWords deve ser no mínimo 2')
    @Max(value = 50, message = 'minWords deve ser no máximo 50')
    Integer minWords = 4

    // quantas palavras diferentes são toleradas dentro de um trecho em comum (pequenas edições)
    @Min(value = 0, message = 'maxGap deve ser no mínimo 0')
    @Max(value = 5, message = 'maxGap deve ser no máximo 5')
    Integer maxGap = 2
}
