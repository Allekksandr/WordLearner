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
        importFolder = savedInstanceState?.getInt("importFolder", -1) ?: -1
        importName = savedInstanceState?.getString("importName")

        recyclerViewFolders = findViewById(R.id.recyclerViewFolders)
        recyclerViewFiles = findViewById(R.id.recyclerViewFiles)
        txtFolderTitle = findViewById(R.id.txtFolderTitle)
        radioDirection = findViewById(R.id.radioDirection)

        currentFolderIndex = savedInstanceState?.getInt("folder", -1) ?: -1
        if (currentFolderIndex !in fileManager.getFolders().indices) currentFolderIndex = -1
        setupFolderList()
        if (currentFolderIndex >= 0) setupFileList(currentFolderIndex)
        findViewById<android.widget.Button>(R.id.btnList).setOnClickListener { showListDialog() }
        findViewById<android.widget.Button>(R.id.btnFolder).setOnClickListener { showFolderDialog(null) }
    }

    private fun setupFolderList() {
        val folders = fileManager.getFolders()
        val adapter = WordAdapter(folders, selectedItem = folders.getOrNull(currentFolderIndex), onItemLongClick = { name -> showFolderDialog(folders.indexOf(name)) }) { folderName ->
            val index = folders.indexOf(folderName)
            currentFolderIndex = index
            setupFolderList()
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

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt("folder", currentFolderIndex)
        outState.putInt("importFolder", importFolder)
        outState.putString("importName", importName)
        super.onSaveInstanceState(outState)
    }

    private fun showListDialog() {
        val folderIndex = currentFolderIndex
        if (folderIndex !in fileManager.getFolders().indices) {
            android.widget.Toast.makeText(this, "Сначала выберите папку", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        val name = android.widget.EditText(this).apply {
            hint = "Название списка"
            setSingleLine(true)
        }
        val dialog = androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("Новый список")
            .setView(name)
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Создать", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                if (!fileManager.createList(folderIndex, name.text.toString(), "")) {
                    name.error = "Введите уникальное непустое название"
                } else {
                    setupFileList(folderIndex)
                    dialog.dismiss()
                    showWordEditor(folderIndex, name.text.toString().trim())
                }
            }
        }
        dialog.show()
    }

    private fun setupFileList(folderIndex: Int) {
        val files = fileManager.getFilesForFolder(folderIndex)
        val folderName = fileManager.getFolders()[folderIndex]
        txtFolderTitle.text = "📄 Списки в: $folderName"
        txtFolderTitle.visibility = android.view.View.VISIBLE

        val adapter = WordAdapter(files, onItemLongClick = { showListMenu(folderIndex, it) }) { fileName -> startStudy(folderIndex, fileName) }

        recyclerViewFiles.layoutManager = LinearLayoutManager(this)
        recyclerViewFiles.adapter = adapter
    }

    private fun showWordEditor(folderIndex: Int, fileName: String) {
        val dialog = android.app.Dialog(this)
        val root = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setBackgroundColor(android.graphics.Color.parseColor("#121212"))
            val p = (12 * resources.displayMetrics.density).toInt()
            setPadding(p, p, p, p)
        }
        fun label(value: String) = TextView(this).apply {
            text = value
            setTextColor(android.graphics.Color.WHITE)
            textSize = 16f
            val p = (8 * resources.displayMetrics.density).toInt()
            setPadding(p, p, p, p)
        }
        fun field(value: String) = android.widget.EditText(this).apply {
            hint = value
            setSingleLine(true)
            setTextColor(android.graphics.Color.WHITE)
            setHintTextColor(android.graphics.Color.LTGRAY)
        }
        val top = android.widget.LinearLayout(this)
        val back = android.widget.Button(this).apply {
            text = "‹ Назад"
            setOnClickListener { dialog.dismiss() }
        }
        top.addView(back)
        top.addView(label(fileName), android.widget.LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(top)
        val english = field("Английское слово")
        val russian = field("Русское слово")
        english.imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_NEXT
        russian.imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_DONE
        root.addView(english)
        root.addView(russian)
        val add = android.widget.Button(this).apply { text = "＋ Добавить" }
        root.addView(add)
        val count = label("")
        root.addView(count)
        fun row(en: String, ru: String, header: Boolean = false): android.widget.LinearLayout {
            return android.widget.LinearLayout(this).apply {
                orientation = android.widget.LinearLayout.HORIZONTAL
                setBackgroundColor(android.graphics.Color.parseColor(if (header) "#20504D" else "#202020"))
                addView(label(en), android.widget.LinearLayout.LayoutParams(0, -2, 1f))
                addView(android.view.View(this@MainActivity).apply {
                    setBackgroundColor(android.graphics.Color.DKGRAY)
                }, android.widget.LinearLayout.LayoutParams(1, -1))
                addView(label(ru), android.widget.LinearLayout.LayoutParams(0, -2, 1f))
            }
        }
        root.addView(row("English", "Русский", true))
        val table = android.widget.LinearLayout(this).apply { orientation = android.widget.LinearLayout.VERTICAL }
        val scroll = android.widget.ScrollView(this).apply { addView(table) }
        root.addView(scroll, android.widget.LinearLayout.LayoutParams(-1, 0, 1f))
        fun refresh() {
            val words = fileManager.loadWords(folderIndex, fileName)
            count.text = "Слов в списке: ${words.size}"
            table.removeAllViews()
            words.forEachIndexed { index, word ->
                table.addView(row(word.english, word.russian).apply {
                    setOnClickListener {
                        androidx.appcompat.app.AlertDialog.Builder(this@MainActivity)
                            .setTitle(word.english)
                            .setItems(arrayOf("Редактировать", "Удалить")) { _, action ->
                                if (action == 0) {
                                    val en = android.widget.EditText(this@MainActivity).apply { setSingleLine(true); setText(word.english) }
                                    val ru = android.widget.EditText(this@MainActivity).apply { setSingleLine(true); setText(word.russian) }
                                    val fields = android.widget.LinearLayout(this@MainActivity).apply { orientation = 1; addView(en); addView(ru) }
                                    val edit = androidx.appcompat.app.AlertDialog.Builder(this@MainActivity).setTitle("Редактировать слово").setView(fields).setNegativeButton("Отмена", null).setPositiveButton("Сохранить", null).create()
                                    edit.setOnShowListener {
                                        edit.getButton(-1).setOnClickListener {
                                            val a = en.text.toString().trim()
                                            val b = ru.text.toString().trim()
                                            if (a.isBlank() || b.isBlank() || a.contains("|") || b.contains("|")) { ru.error = "Проверьте оба поля" }
                                            else {
                                                val updated = fileManager.loadWords(folderIndex, fileName).toMutableList()
                                                updated[index] = com.example.wordlearner.models.Word(a, b)
                                                fileManager.saveWords(folderIndex, fileName, updated)
                                                edit.dismiss()
                                                refresh()
                                            }
                                        }
                                    }
                                    edit.show()
                                } else {
                                    androidx.appcompat.app.AlertDialog.Builder(this@MainActivity).setMessage("Удалить слово?").setNegativeButton("Отмена", null).setPositiveButton("Удалить") { _, _ ->
                                        val updated = fileManager.loadWords(folderIndex, fileName).toMutableList()
                                        updated.removeAt(index)
                                        fileManager.saveWords(folderIndex, fileName, updated)
                                        refresh()
                                    }.show()
                                }
                            }.show()
                    }
                })
                table.addView(android.view.View(this).apply {
                    setBackgroundColor(android.graphics.Color.DKGRAY)
                }, android.widget.LinearLayout.LayoutParams(-1, 1))
            }
            scroll.post { scroll.scrollTo(0, 0) }
        }
        fun addWord() {
            if (english.text.isBlank()) { english.error = "Введите слово"; return }
            if (russian.text.isBlank()) { russian.error = "Введите перевод"; return }
            if (!fileManager.addWord(folderIndex, fileName, english.text.toString(), russian.text.toString())) {
                russian.error = "Недопустимый символ или список недоступен"
                return
            }
            english.text.clear()
            russian.text.clear()
            english.requestFocus()
            refresh()
        }
        add.setOnClickListener { addWord() }
        english.setOnEditorActionListener { _, action, _ ->
            if (action == android.view.inputmethod.EditorInfo.IME_ACTION_NEXT) { russian.requestFocus(); true } else false
        }
        russian.setOnEditorActionListener { _, action, _ ->
            if (action == android.view.inputmethod.EditorInfo.IME_ACTION_DONE) { addWord(); true } else false
        }
        root.addView(android.widget.Button(this).apply {
            text = "▶ Начать изучение"
            setOnClickListener { startStudy(folderIndex, fileName) }
        })
        dialog.setContentView(root)
        dialog.show()
        dialog.window?.setLayout(-1, -1)
        dialog.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        refresh()
    }

    private fun startStudy(folderIndex: Int, fileName: String) {
        val words = fileManager.loadWords(folderIndex, fileName)
        if (words.isEmpty()) {
            android.widget.Toast.makeText(this, "В списке нет слов", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        val direction = if (radioDirection.checkedRadioButtonId == R.id.radioEngToRus) "eng_to_rus" else "rus_to_eng"
        val hasKeyboard = resources.configuration.keyboard != android.content.res.Configuration.KEYBOARD_NOKEYS
        val intent = android.content.Intent(this, if (hasKeyboard) StudyWithKeyboardActivity::class.java else StudyActivity::class.java)
        intent.putExtra("words", ArrayList(words.map { "${it.english}|${it.russian}" }))
        intent.putExtra("direction", direction)
        intent.putExtra("speech", findViewById<android.widget.CheckBox>(R.id.checkSpeech).isChecked)
        startActivity(intent)
    }

    private var importFolder = -1
    private var importName: String? = null

    private fun toast(message: String) {
        android.widget.Toast.makeText(this, message, android.widget.Toast.LENGTH_SHORT).show()
    }

    private fun showListMenu(folder: Int, name: String) {
        androidx.appcompat.app.AlertDialog.Builder(this).setTitle(name)
            .setItems(arrayOf("✏️ Переименовать список", "📄 Управление словами", "📂 Переместить в другую папку", "📥 Импортировать слова из Excel", "🗑️ Удалить список")) { _, action ->
                when (action) {
                    0 -> {
                        val input = android.widget.EditText(this).apply { setSingleLine(true); setText(name); selectAll() }
                        val d = androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Переименовать список").setView(input).setNegativeButton("Отмена", null).setPositiveButton("Сохранить", null).create()
                        d.setOnShowListener { d.getButton(-1).setOnClickListener {
                            if (fileManager.relocateList(folder, name, folder, input.text.toString())) { d.dismiss(); setupFileList(folder) }
                            else input.error = "Введите уникальное непустое название"
                        } }
                        d.show()
                    }
                    1 -> showWordEditor(folder, name)
                    2 -> {
                        val folders = fileManager.getFolders()
                        val targets = folders.indices.filter { it != folder }
                        if (targets.isEmpty()) toast("Нет других папок")
                        else androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Выберите папку")
                            .setItems(targets.map { folders[it] }.toTypedArray()) { _, i ->
                                if (fileManager.relocateList(folder, name, targets[i], name)) setupFileList(folder)
                                else toast("В папке уже есть список с таким названием")
                            }.show()
                    }
                    3 -> {
                        importFolder = folder
                        importName = name
                        val intent = android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT).apply {
                            addCategory(android.content.Intent.CATEGORY_OPENABLE)
                            type = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                        }
                        try { startActivityForResult(intent, 701) } catch (e: android.content.ActivityNotFoundException) { toast("Нет приложения для выбора файла") }
                    }
                    4 -> androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Удалить список?")
                        .setMessage("Список «$name» и все его слова будут удалены.")
                        .setNegativeButton("Отмена", null).setPositiveButton("Удалить") { _, _ ->
                            fileManager.deleteList(folder, name)
                            setupFileList(folder)
                        }.show()
                }
            }.show()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: android.content.Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != 701) return
        val folder = importFolder
        val name = importName ?: return
        importName = null
        if (resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        fun performImport() {
            try {
                val imported = contentResolver.openInputStream(uri)?.use {
                    com.example.wordlearner.utils.ExcelReader.read(it)
                } ?: error("Не удалось открыть файл")
                if (imported.isEmpty()) { toast("В Excel нет подходящих слов"); return }
                if (fileManager.saveWords(folder, name, imported + fileManager.loadWords(folder, name))) toast("Добавлено слов: ${imported.size}")
                else toast("Список недоступен")
            } catch (e: Exception) { toast("Ошибка импорта: ${e.message ?: "неверный файл"}") }
        }
        if (fileManager.loadWords(folder, name).isNotEmpty()) {
            androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Внимание!")
                .setMessage("В этом списке уже есть слова. Вы действительно хотите добавить слова из Excel в этот список? Существующие слова не будут удалены.")
                .setNegativeButton("Отмена", null).setPositiveButton("Добавить") { _, _ -> performImport() }.show()
        } else performImport()
    }
}
