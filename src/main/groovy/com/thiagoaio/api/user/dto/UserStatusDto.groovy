package com.thiagoaio.api.user.dto

import jakarta.validation.constraints.NotNull

class UserStatusDto {

    @NotNull(message = 'Id é obrigatório')
    UUID id

    @NotNull(message = 'Status é obrigatório')
    Boolean active
}
