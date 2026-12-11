package com.example.wordlearner.utils

import android.content.Context
import com.example.wordlearner.models.Word
import java.io.BufferedReader
import java.io.InputStreamReader

class FileManager(private val context: Context) {

    // Получить список всех файлов в папке raw
    fun getWordFiles(): List<String> {
        val resources = context.resources
        val files = mutableListOf<String>()

        // Получаем все ID ресурсов в raw
        val rawResources = resources.getIdentifier("raw", "raw", context.packageName)
        // Это упрощенный вариант - мы будем использовать заранее известные файлы

        // Для простоты вернем список названий файлов (без расширения)
        return listOf("animals", "food", "colors", "family")
    }

    // Загрузить слова из файла
    fun loadWords(fileName: String): List<Word> {
        val words = mutableListOf<Word>()

        try {
            val inputStream = context.resources.openRawResource(
                context.resources.getIdentifier(fileName, "raw", context.packageName)
            )
            val reader = BufferedReader(InputStreamReader(inputStream))

            reader.useLines { lines ->
                lines.forEach { line ->
                    val parts = line.split(" - ")
                    if (parts.size == 2) {
                        words.add(Word(parts[0].trim(), parts[1].trim()))
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        return words
    }

    // Получить список папок (тем) - для демонстрации
    fun getFolders(): List<String> {
        return listOf("Тема 1: Животные", "Тема 2: Еда", "Тема 3: Цвета", "Тема 4: Семья")
    }

    // Получить файлы в папке (по индексу)
    fun getFilesForFolder(folderIndex: Int): List<String> {
        return when (folderIndex) {
            0 -> listOf("animals")
            1 -> listOf("food")
            2 -> listOf("colors")
            3 -> listOf("family")
            else -> emptyList()
        }
    }
}