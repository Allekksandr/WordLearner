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

    private val preferences = context.getSharedPreferences("wordlearner_folders", Context.MODE_PRIVATE)

    fun getFolders(): List<String> {
        val saved = preferences.getString("names", null)
        if (saved == null) return listOf("Тема 1: Животные", "Тема 2: Еда", "Тема 3: Цвета", "Тема 4: Семья")
        val array = org.json.JSONArray(saved)
        return List(array.length()) { array.getString(it) }
    }

    private fun saveFolders(folders: List<String>) {
        preferences.edit().putString("names", org.json.JSONArray(folders).toString()).apply()
    }

    fun saveFolderName(name: String, index: Int? = null): Boolean {
        val clean = name.trim()
        val folders = getFolders().toMutableList()
        if (clean.isEmpty() || folders.withIndex().any { it.index != index && it.value.equals(clean, ignoreCase = true) }) return false
        if (index == null) folders.add(clean)
        else {
            if (index !in folders.indices) return false
            folders[index] = clean
        }
        saveFolders(folders)
        return true
    }

    fun getFilesForFolder(folderIndex: Int): List<String> {
        val saved = preferences.getString("lists_$folderIndex", null)
        if (saved != null) {
            val array = org.json.JSONArray(saved)
            return List(array.length()) { array.getString(it) }
        }
        return when (folderIndex) {
            0 -> listOf("animals")
            1 -> listOf("food")
            2 -> listOf("colors")
            3 -> listOf("family")
            else -> emptyList()
        }
    }

    fun createList(folderIndex: Int, name: String, contents: String): Boolean {
        val clean = name.trim()
        if (folderIndex !in getFolders().indices || clean.isEmpty()) return false
        val lists = getFilesForFolder(folderIndex)
        if (lists.any { it.equals(clean, ignoreCase = true) }) return false
        preferences.edit()
            .putString("lists_$folderIndex", org.json.JSONArray(lists + clean).toString())
            .putString("words_${folderIndex}_$clean", contents)
            .apply()
        return true
    }

    fun loadWords(folderIndex: Int, name: String): List<Word> {
        val table = preferences.getString("table_${folderIndex}_$name", null)
        if (table != null) {
            val rows = org.json.JSONArray(table)
            return List(rows.length()) { index ->
                val row = rows.getJSONArray(index)
                Word(row.getString(0), row.getString(1))
            }
        }
        val contents = preferences.getString("words_${folderIndex}_$name", null)
            ?: return loadWords(name)
        return contents.lineSequence().mapNotNull { line ->
            val parts = line.split(" - ", limit = 2)
            if (parts.size == 2 && parts.all { it.isNotBlank() }) Word(parts[0].trim(), parts[1].trim()) else null
        }.toList()
    }
    fun addWord(folderIndex: Int, name: String, english: String, russian: String): Boolean {
        if (name !in getFilesForFolder(folderIndex)) return false
        val en = english.trim()
        val ru = russian.trim()
        if (en.isEmpty() || ru.isEmpty() || en.contains("|") || ru.contains("|")) return false
        val rows = org.json.JSONArray()
        rows.put(org.json.JSONArray(listOf(en, ru)))
        loadWords(folderIndex, name).forEach {
            rows.put(org.json.JSONArray(listOf(it.english, it.russian)))
        }
        preferences.edit().putString("table_${folderIndex}_$name", rows.toString()).apply()
        return true
    }

    private fun encode(words: List<Word>): String {
        val rows = org.json.JSONArray()
        words.forEach { rows.put(org.json.JSONArray(listOf(it.english, it.russian))) }
        return rows.toString()
    }

    fun saveWords(folder: Int, name: String, words: List<Word>): Boolean {
        if (name !in getFilesForFolder(folder)) return false
        preferences.edit().putString("table_${folder}_$name", encode(words)).apply()
        return true
    }

    fun relocateList(from: Int, name: String, to: Int, newName: String): Boolean {
        val clean = newName.trim()
        val source = getFilesForFolder(from)
        val target = getFilesForFolder(to)
        if (name !in source || to !in getFolders().indices || clean.isBlank()) return false
        if (from == to && name == clean) return true
        if (target.any { it.equals(clean, true) && !(from == to && it == name) }) return false
        val data = encode(loadWords(from, name))
        val edit = preferences.edit()
            .remove("table_${from}_$name").remove("words_${from}_$name")
        if (from == to) {
            edit.putString("lists_$from", org.json.JSONArray(source.map { if (it == name) clean else it }).toString())
        } else {
            edit.putString("lists_$from", org.json.JSONArray(source - name).toString())
            edit.putString("lists_$to", org.json.JSONArray(target + clean).toString())
        }
        edit.putString("table_${to}_$clean", data).apply()
        return true
    }

    fun deleteList(folder: Int, name: String) {
        preferences.edit()
            .putString("lists_$folder", org.json.JSONArray(getFilesForFolder(folder) - name).toString())
            .remove("table_${folder}_$name").remove("words_${folder}_$name").apply()
    }
}
