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
        findViewById<android.widget.Button>(R.id.btnFolder).setOnClickListener { showFolderDialog(null) }
    }

    private fun setupFolderList() {
        val folders = fileManager.getFolders()
        val adapter = WordAdapter(folders, onItemLongClick = { name -> showFolderDialog(folders.indexOf(name)) }) { folderName ->
            val index = folders.indexOf(folderName)
            currentFolderIndex = index
            setupFileList(index)
        }

        recyclerViewFolders.layoutManager = LinearLayoutManager(this)
        recyclerViewFolders.adapter = adapter
    }

    private fun showFolderDialog(index: Int?) {
        val input = android.widget.EditText(this)
        input.setSingleLine(true)
        input.hint = "Название папки"
        if (index != null) {
            input.setText(fileManager.getFolders()[index])
            input.selectAll()
        }
        val dialog = androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle(if (index == null) "Новая папка" else "Переименовать папку")
            .setView(input)
            .setNegativeButton("Отмена", null)
            .setPositiveButton(if (index == null) "Создать" else "Сохранить", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                if (!fileManager.saveFolderName(input.text.toString(), index)) {
                    input.error = "Введите уникальное непустое название"
                } else {
                    currentFolderIndex = index ?: fileManager.getFolders().lastIndex
                    setupFolderList()
                    setupFileList(currentFolderIndex)
                    dialog.dismiss()
                }
            }
        }
        input.requestFocus()
        dialog.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
        dialog.show()
    }

    private fun setupFileList(folderIndex: Int) {
        val files = fileManager.getFilesForFolder(folderIndex)
        val folderName = fileManager.getFolders()[folderIndex]
        txtFolderTitle.text = "📄 Списки в: $folderName"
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