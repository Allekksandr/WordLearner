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

        val adapter = WordAdapter(files) { fileName -> showWordEditor(folderIndex, fileName) }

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
            words.forEach {
                table.addView(row(it.english, it.russian))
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
        startActivity(intent)
    }
}
