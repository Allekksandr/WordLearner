package com.example.wordlearner.utils

import android.content.Context
import com.example.wordlearner.database.*
import com.example.wordlearner.models.Word

class FileManager(context: Context) {
    private val app = context.applicationContext
    private val legacy = LegacyFileManager(app)
    private val db = WordDatabase.getInstance(app)
    private val dao = db.wordDao()
    private val marker = app.getSharedPreferences("room_migration", Context.MODE_PRIVATE)

    private fun <T> tx(block: () -> T): T =
        db.runInTransaction(java.util.concurrent.Callable { block() })

    init {
        synchronized(FileManager::class.java) {
            if (!marker.getBoolean("imported", false)) {
                tx {
                    if (dao.getFolders().isEmpty()) {
                        legacy.getFolders().forEachIndexed { i, name ->
                            val folder = dao.insertFolder(FolderEntity(name = name, position = i))
                            legacy.getFilesForFolder(i).forEachIndexed { j, list ->
                                val id = dao.insertList(WordListEntity(folderId = folder, name = list, position = j))
                                val words = legacy.loadWords(i, list)
                                dao.insertWords(words.mapIndexed { k, w ->
                                    WordEntity(listId = id, english = w.english, russian = w.russian,
                                        learning = w.learning, position = k)
                                })
                                check(dao.getWords(id).size == words.size)
                            }
                        }
                    }
                }
                check(marker.edit().putBoolean("imported", true).commit())
            }
        }
    }

    private fun folder(index: Int) = dao.getFolders().getOrNull(index)
    private fun list(index: Int, name: String) =
        folder(index)?.let { f -> dao.getLists(f.id).firstOrNull { it.name == name } }

    fun getWordFiles(): List<String> = legacy.getWordFiles()
    fun loadWords(fileName: String): List<Word> = legacy.loadWords(fileName)
    fun getFolders(): List<String> = dao.getFolders().map { it.name }
    fun getFilesForFolder(folderIndex: Int): List<String> =
        folder(folderIndex)?.let { dao.getLists(it.id).map { row -> row.name } } ?: emptyList()

    fun saveFolderName(name: String, index: Int? = null): Boolean = tx {
        val clean = name.trim()
        val folders = dao.getFolders()
        if (clean.isEmpty() || folders.withIndex().any {
                it.index != index && it.value.name.equals(clean, true)
            }) return@tx false
        if (index == null) {
            dao.insertFolder(FolderEntity(name = clean, position = folders.size))
        } else {
            val f = folders.getOrNull(index) ?: return@tx false
            dao.updateFolder(f.copy(name = clean))
        }
        true
    }

    fun deleteFolder(index: Int): Boolean = tx {
        val f = folder(index) ?: return@tx false
        dao.deleteFolder(f)
        dao.getFolders().forEachIndexed { i, row ->
            if (row.position != i) dao.updateFolder(row.copy(position = i))
        }
        true
    }

    fun createList(folderIndex: Int, name: String, contents: String): Boolean = tx {
        val f = folder(folderIndex) ?: return@tx false
        val clean = name.trim()
        val lists = dao.getLists(f.id)
        if (clean.isBlank() || lists.any { it.name.equals(clean, true) }) return@tx false
        val id = dao.insertList(WordListEntity(folderId = f.id, name = clean,
            position = (lists.maxOfOrNull { it.position } ?: -1) + 1))
        val words = contents.lineSequence().mapNotNull {
            val p = it.split(" - ", limit = 2)
            if (p.size == 2 && p.all { s -> s.isNotBlank() }) Word(p[0].trim(), p[1].trim()) else null
        }.toList()
        dao.insertWords(words.mapIndexed { i, w ->
            WordEntity(listId = id, english = w.english, russian = w.russian, learning = w.learning, position = i)
        })
        true
    }

    fun loadWords(folderIndex: Int, name: String): List<Word> =
        list(folderIndex, name)?.let { dao.getWords(it.id).map { w ->
            Word(w.english, w.russian, w.learning)
        } } ?: emptyList()

    fun addWord(folderIndex: Int, name: String, english: String, russian: String): Boolean {
        val en = english.trim()
        val ru = russian.trim()
        if (en.isBlank() || ru.isBlank() || en.contains("|") || ru.contains("|")) return false
        return saveWords(folderIndex, name, listOf(Word(en, ru)) + loadWords(folderIndex, name))
    }

    fun saveWords(folder: Int, name: String, words: List<Word>): Boolean = tx {
        val id = list(folder, name)?.id ?: return@tx false
        val old = dao.getWords(id).toMutableList()
        val matched = words.mapIndexed { i, w ->
            val j = old.indexOfFirst { it.english == w.english && it.russian == w.russian }
            if (j >= 0) old.removeAt(j).copy(learning = w.learning, position = i)
            else WordEntity(listId = id, english = w.english, russian = w.russian,
                learning = w.learning, position = i)
        }
        old.forEach { dao.deleteWord(it) }
        matched.forEach { if (it.id != 0L) dao.updateWord(it) else dao.insertWords(listOf(it)) }
        true
    }

    fun relocateList(from: Int, name: String, to: Int, newName: String): Boolean = tx {
        val source = list(from, name) ?: return@tx false
        val target = folder(to) ?: return@tx false
        val clean = newName.trim()
        val lists = dao.getLists(target.id)
        if (clean.isBlank() || lists.any { it.id != source.id && it.name.equals(clean, true) }) return@tx false
        dao.updateList(source.copy(folderId = target.id, name = clean,
            position = if (from == to) source.position else (lists.maxOfOrNull { it.position } ?: -1) + 1))
        true
    }

    fun deleteList(folder: Int, name: String) {
        tx { list(folder, name)?.let { dao.deleteList(it) } }
    }

    fun importLegacyBackup(input: java.io.InputStream): Int {
        val backup = LegacyDatabaseReader.read(app, input)
        val folders = backup.folders
        val imported = tx {
            var count = 0
            folders.forEach { f ->
                val existing = dao.getFolders()
                var name = f.name
                var suffix = 2
                while (existing.any { it.name.equals(name, true) }) name = "${f.name} (${suffix++})"
                val id = dao.insertFolder(FolderEntity(name = name,
                    position = (existing.maxOfOrNull { it.position } ?: -1) + 1))
                f.lists.forEachIndexed { i, l ->
                    val listId = dao.insertList(WordListEntity(folderId = id, name = l.name, position = i))
                    dao.insertWords(l.words.mapIndexed { j, w ->
                        WordEntity(listId = listId, english = w.english, russian = w.russian,
                            learning = w.learning, position = j)
                    })
                    check(dao.getWords(listId).size == l.words.size)
                    count += l.words.size
                }
            }
            count
        }
        backup.progress?.let { check(app.getSharedPreferences("wordlearner_settings", Context.MODE_PRIVATE).edit().putString("legacy_study_progress_xml", it).commit()) }
        return imported
    }

    fun exportBackup(output: java.io.OutputStream) {
        val root = tx {
            val folders = org.json.JSONArray()
            dao.getFolders().forEach { f ->
                val lists = org.json.JSONArray()
                dao.getLists(f.id).forEach { l ->
                    val words = org.json.JSONArray()
                    dao.getWords(l.id).forEach { w ->
                        words.put(org.json.JSONObject().put("english", w.english)
                            .put("russian", w.russian).put("learning", w.learning)
                            .put("correctCount", w.correctCount).put("errorCount", w.errorCount))
                    }
                    lists.put(org.json.JSONObject().put("name", l.name).put("words", words))
                }
                folders.put(org.json.JSONObject().put("name", f.name).put("lists", lists))
            }
            val settings = org.json.JSONObject()
            app.getSharedPreferences("wordlearner_settings", Context.MODE_PRIVATE).all.forEach { (k,v) ->
                if (v is String || v is Boolean || v is Number) settings.put(k, v)
            }
            org.json.JSONObject().put("format", "WordLearner").put("version", 1)
                .put("folders", folders).put("settings", settings)
        }
        output.write(root.toString().toByteArray(Charsets.UTF_8))
        output.flush()
    }

    fun restoreBackup(input: java.io.InputStream): Int {
        val root = org.json.JSONObject(input.bufferedReader(Charsets.UTF_8).readText())
        require(root.getString("format") == "WordLearner" && root.getInt("version") == 1)
        val folders = root.getJSONArray("folders")
        val settings = root.getJSONObject("settings")
        val editor = app.getSharedPreferences("wordlearner_settings", Context.MODE_PRIVATE).edit().clear()
        settings.keys().forEach { key ->
            when (val value = settings.get(key)) {
                is Boolean -> editor.putBoolean(key, value)
                is Int -> if (key == "speech_rate") editor.putFloat(key, value.toFloat()) else editor.putInt(key, value)
                is Long -> if (key == "speech_rate") editor.putFloat(key, value.toFloat()) else editor.putLong(key, value)
                is Number -> editor.putFloat(key, value.toFloat())
                is String -> editor.putString(key, value)
                else -> error("Unsupported setting: " + key)
            }
        }
        val count = tx {
            dao.getFolders().forEach { dao.deleteFolder(it) }
            var count = 0
            for (i in 0 until folders.length()) {
                val f = folders.getJSONObject(i)
                val fid = dao.insertFolder(FolderEntity(name = f.getString("name"), position = i))
                val lists = f.getJSONArray("lists")
                for (j in 0 until lists.length()) {
                    val l = lists.getJSONObject(j)
                    val lid = dao.insertList(WordListEntity(folderId = fid, name = l.getString("name"), position = j))
                    val words = l.getJSONArray("words")
                    dao.insertWords(List(words.length()) { k ->
                        val w = words.getJSONObject(k)
                        WordEntity(listId = lid, english = w.getString("english"),
                            russian = w.getString("russian"), learning = w.getBoolean("learning"),
                            position = k, correctCount = w.optInt("correctCount"), errorCount = w.optInt("errorCount"))
                    })
                    check(dao.getWords(lid).size == words.length())
                    count += words.length()
                }
            }
            count
        }
        check(editor.commit())
        return count
    }

    fun resetProgress(folder: Int, name: String): Boolean = tx {
        val id = list(folder, name)?.id ?: return@tx false
        dao.getWords(id).forEach { dao.updateWord(it.copy(learning = true, correctCount = 0, errorCount = 0)) }
        true
    }

    fun recordAttempt(folder: Int, name: String, index: Int, correct: Boolean, firstTry: Boolean = false) {
        tx {
            val id = list(folder, name)?.id ?: run { DiagnosticLog.write(app, "WARNING", "Attempt: list missing folder=$folder list=$name"); return@tx }
            val word = dao.getWords(id).getOrNull(index) ?: run { DiagnosticLog.write(app, "WARNING", "Attempt: row missing index=$index list=$name"); return@tx }
            dao.updateWord(word.copy(
                learning = if (correct && firstTry) false else word.learning,
                correctCount = word.correctCount + if (correct) 1 else 0,
                errorCount = word.errorCount + if (correct) 0 else 1
            ))
            val saved = dao.getWords(id).firstOrNull { it.id == word.id }
            val expected = if (correct && firstTry) false else word.learning
            DiagnosticLog.write(app, if (saved?.learning == expected) "INFO" else "ERROR", "DB attempt list=$name row=$index id=${word.id} correct=$correct eligible=$firstTry checkbox=${word.learning}->${saved?.learning} expected=$expected")
        }
    }
}
