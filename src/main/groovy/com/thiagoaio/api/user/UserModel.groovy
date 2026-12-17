package com.thiagoaio.api.user

import com.fasterxml.jackson.annotation.JsonIgnore
import jakarta.persistence.*
import org.hibernate.annotations.CreationTimestamp

import java.time.LocalDateTime

@Entity(name = 'users')
class UserModel {

    @Id
    @GeneratedValue
    UUID id

    @Column(nullable = false)
    String name

    @Column(nullable = false, unique = true)
    String email

    @Column(nullable = false)
    @JsonIgnore
    String password

    @Column(nullable = false)
    Boolean active = false

    @Column(nullable = false)
    Boolean admin = false

    @CreationTimestamp
    @JsonIgnore
    LocalDateTime createdAt
}
