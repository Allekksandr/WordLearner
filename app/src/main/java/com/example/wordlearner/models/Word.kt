package com.example.wordlearner.models

data class Word(
    val english: String,
    val russian: String,
    val learning: Boolean = true
)