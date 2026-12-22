package com.pocketssh.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Encrypted secret blob. ciphertext/iv are Base64. Never plaintext. */
@Entity(tableName = "secrets")
data class SecretEntity(
    @PrimaryKey val alias: String,
    val ciphertext: String,
    val iv: String,
    val version: Int = 1,
)
