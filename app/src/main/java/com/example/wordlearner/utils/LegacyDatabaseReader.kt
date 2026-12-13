package com.example.wordlearner.utils

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.example.wordlearner.models.Word
import java.io.File
import java.io.InputStream

internal object LegacyDatabaseReader {
    data class Folder(val name: String, val lists: List<WordList>)
    data class Backup(val folders: List<Folder>, val progress: String?)
    data class WordList(val name: String, val words: List<Word>)

    fun read(context: Context, input: InputStream): Backup {
        val dir = java.nio.file.Files.createTempDirectory(context.cacheDir.toPath(), "legacy-").toFile()
        try {
            val allowed = setOf("word_learner_database", "word_learner_database-wal", "word_learner_database-shm")
            val seen = mutableSetOf<String>()
            val header = ByteArray(512)
            val buffer = ByteArray(8192)
            val stream = java.io.DataInputStream(input)
            var total = 0L
            while (true) {
                stream.readFully(header)
                if (header.all { it == 0.toByte() }) break
                val name = String(header, 0, 100, Charsets.UTF_8).substringBefore('\u0000')
                val size = String(header, 124, 12, Charsets.US_ASCII).trim('\u0000', ' ').ifEmpty { "0" }.toLong(8)
                require(size >= 0 && size <= 128L * 1024 * 1024)
                total += size
                require(total <= 256L * 1024 * 1024)
                val normalized = name.removePrefix("./")
                val leaf = if (normalized == "shared_prefs/study_progress.xml") "study_progress.xml" else normalized.removePrefix("databases/")
                val output = if ((leaf in allowed || leaf == "study_progress.xml") && (header[156] == 0.toByte() || header[156] == 48.toByte())) {
                    require(seen.add(leaf))
                    File(dir, leaf).outputStream()
                } else null
                try {
                    var remaining = size
                    while (remaining > 0) {
                        val count = minOf(remaining, buffer.size.toLong()).toInt()
                        stream.readFully(buffer, 0, count)
                        output?.write(buffer, 0, count)
                        remaining -= count
                    }
                } finally { output?.close() }
                stream.readFully(ByteArray(((512 - size % 512) % 512).toInt()))
            }
            require("word_learner_database" in seen)
            File(dir, "word_learner_database-shm").delete()
            val folders = SQLiteDatabase.openDatabase(File(dir, "word_learner_database").path, null,
                SQLiteDatabase.OPEN_READWRITE).use { db ->
                db.rawQuery("PRAGMA integrity_check", null).use {
                    check(it.moveToFirst() && it.getString(0) == "ok")
                }
                val folders = mutableListOf<Folder>()
                db.rawQuery("SELECT id,name FROM word_sets ORDER BY createdAt,id", null).use { f ->
                    while (f.moveToNext()) {
                        val lists = mutableListOf<WordList>()
                        db.rawQuery("SELECT id,name FROM word_lists WHERE setId=? ORDER BY createdAt,id",
                            arrayOf(f.getLong(0).toString())).use { l ->
                            while (l.moveToNext()) {
                                val words = mutableListOf<Word>()
                                db.rawQuery("SELECT english,russian,isActive FROM word_items WHERE listId=? ORDER BY createdAt DESC,id DESC",
                                    arrayOf(l.getLong(0).toString())).use { w ->
                                    while (w.moveToNext()) words.add(Word(w.getString(0), w.getString(1), w.getInt(2) != 0))
                                }
                                lists.add(WordList(l.getString(1), words))
                            }
                        }
                        folders.add(Folder(f.getString(1), lists))
                    }
                }
                folders
            }
            return Backup(folders, File(dir, "study_progress.xml").takeIf { it.exists() }?.readText())
        } finally { dir.deleteRecursively() }
    }
}
