package com.thiagoaio.api.similarity.dto

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size

class SimilarityTextDto {

    @Size(max = 255, message = 'Label deve ter no máximo 255 caracteres')
    String label

    @NotBlank(message = 'Conteúdo do texto é obrigatório')
    @Size(max = 100000, message = 'Cada texto deve ter no máximo 100000 caracteres')
    String content
}
