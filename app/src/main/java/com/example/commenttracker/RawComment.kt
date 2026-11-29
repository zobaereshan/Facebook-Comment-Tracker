package com.example.commenttracker

data class RawComment(
    val name: String,
    val time: String = "",
    val body: String = ""
)
