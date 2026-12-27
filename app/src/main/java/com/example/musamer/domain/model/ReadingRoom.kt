package com.example.musamer.domain.model

data class ReadingRoom(
    val id: String,
    val code: String,
    val name: String,
    val createdAt: Long,
    val isShared: Boolean = false,
    /** Room settings: rename, delete, invite, and member permissions. The creator only. */
    val canManage: Boolean = true,
    val isCreator: Boolean = false,
    val canAddBooks: Boolean = true
)
