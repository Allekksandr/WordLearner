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
        val folders = LegacyDatabaseReader.read(app, input)
        return tx {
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
    }
}
