package com.example.wordlearner

import android.os.Bundle
import android.widget.RadioGroup
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.wordlearner.adapters.WordAdapter
import com.example.wordlearner.utils.FileManager

class MainActivity : AppCompatActivity() {

    private lateinit var fileManager: FileManager
    private lateinit var recyclerViewFolders: RecyclerView
    private lateinit var recyclerViewFiles: RecyclerView
    private lateinit var txtFolderTitle: TextView
    private lateinit var radioDirection: RadioGroup

    private var currentFolderIndex = -1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        fileManager = FileManager(this)

        recyclerViewFolders = findViewById(R.id.recyclerViewFolders)
        recyclerViewFiles = findViewById(R.id.recyclerViewFiles)
        txtFolderTitle = findViewById(R.id.txtFolderTitle)
        radioDirection = findViewById(R.id.radioDirection)

        setupFolderList()
    }

    private fun setupFolderList() {
        val folders = fileManager.getFolders()
        val adapter = WordAdapter(folders) { folderName ->
            val index = folders.indexOf(folderName)
            currentFolderIndex = index
            setupFileList(index)
        }

        recyclerViewFolders.layoutManager = LinearLayoutManager(this)
        recyclerViewFolders.adapter = adapter
    }

    private fun setupFileList(folderIndex: Int) {
        val files = fileManager.getFilesForFolder(folderIndex)
        val folderName = fileManager.getFolders()[folderIndex]
        txtFolderTitle.text = "Файлы в: $folderName"
        txtFolderTitle.visibility = android.view.View.VISIBLE

        val adapter = WordAdapter(files) { fileName ->
            // Загружаем слова
            val words = fileManager.loadWords(fileName)
            if (words.isNotEmpty()) {
                // Получаем выбранное направление
                val direction = if (radioDirection.checkedRadioButtonId == R.id.radioEngToRus) {
                    "eng_to_rus"
                } else {
                    "rus_to_eng"
                }

                // Проверяем наличие физической клавиатуры
                val hasKeyboard = resources.configuration.keyboard != android.content.res.Configuration.KEYBOARD_NOKEYS

                val intent = if (hasKeyboard) {
                    android.content.Intent(this, StudyWithKeyboardActivity::class.java)
                } else {
                    android.content.Intent(this, StudyActivity::class.java)
                }

                // Передаём слова и направление
                intent.putExtra("words", ArrayList(words.map { "${it.english}|${it.russian}" }))
                intent.putExtra("direction", direction)
                startActivity(intent)
            }
        }

        recyclerViewFiles.layoutManager = LinearLayoutManager(this)
        recyclerViewFiles.adapter = adapter
    }
}