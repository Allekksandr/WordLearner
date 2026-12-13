package com.example.wordlearner.database

import android.content.Context
import androidx.room.*

@Entity(tableName = "folders")
data class FolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val position: Int = 0
)

@Entity(tableName = "word_lists", foreignKeys = [
    ForeignKey(entity = FolderEntity::class, parentColumns = ["id"],
        childColumns = ["folderId"], onDelete = ForeignKey.CASCADE)
], indices = [Index("folderId")])
data class WordListEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val folderId: Long,
    val name: String,
    val position: Int = 0
)

@Entity(tableName = "words", foreignKeys = [
    ForeignKey(entity = WordListEntity::class, parentColumns = ["id"],
        childColumns = ["listId"], onDelete = ForeignKey.CASCADE)
], indices = [Index("listId")])
data class WordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val listId: Long,
    val english: String,
    val russian: String,
    val learning: Boolean = true,
    val position: Int = 0,
    val correctCount: Int = 0,
    val errorCount: Int = 0
)

@Dao
interface WordDao {
    @Query("SELECT * FROM folders ORDER BY position, id")
    fun getFolders(): List<FolderEntity>
    @Insert fun insertFolder(folder: FolderEntity): Long
    @Update fun updateFolder(folder: FolderEntity)
    @Delete fun deleteFolder(folder: FolderEntity)

    @Query("SELECT * FROM word_lists WHERE folderId = :folderId ORDER BY position, id")
    fun getLists(folderId: Long): List<WordListEntity>
    @Insert fun insertList(list: WordListEntity): Long
    @Update fun updateList(list: WordListEntity)
    @Delete fun deleteList(list: WordListEntity)

    @Query("SELECT * FROM words WHERE listId = :listId ORDER BY position, id")
    fun getWords(listId: Long): List<WordEntity>
    @Insert fun insertWords(words: List<WordEntity>)
    @Update fun updateWord(word: WordEntity)
    @Delete fun deleteWord(word: WordEntity)
    @Query("UPDATE words SET learning = :learning WHERE id = :wordId")
    fun setLearning(wordId: Long, learning: Boolean)
    @Query("DELETE FROM words WHERE listId = :listId")
    fun deleteWords(listId: Long)
}

@Database(entities = [FolderEntity::class, WordListEntity::class, WordEntity::class],
    version = 1, exportSchema = true)
abstract class WordDatabase : RoomDatabase() {
    abstract fun wordDao(): WordDao

    companion object {
        @Volatile private var INSTANCE: WordDatabase? = null
        fun getInstance(context: Context): WordDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(context.applicationContext,
                    WordDatabase::class.java, "wordlearner_room.db")
                    .allowMainThreadQueries()
                    .build().also { INSTANCE = it }
            }
    }
}
