package com.example.wordlearner

import android.os.Bundle
import com.example.wordlearner.utils.DiagnosticLog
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

    private val settings by lazy { getSharedPreferences("wordlearner_settings", MODE_PRIVATE) }

    private var currentFolderIndex = -1
        set(value) {
            field = value
            settings.edit().putInt("selected_folder", value).apply()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DiagnosticLog.install(this)
        supportActionBar?.hide()
        setContentView(R.layout.activity_main)
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        window.decorView.setBackgroundColor(android.graphics.Color.parseColor("#121212"))
        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        val mainRoot = findViewById<android.view.ViewGroup>(android.R.id.content).getChildAt(0)
        applySafeInsets(mainRoot)
        listOf(R.id.btnFolder, R.id.btnList, R.id.btnVoice).forEach { id ->
            roundButton(findViewById<android.widget.Button>(id))
        }

        fileManager = FileManager(this)
        importFolder = savedInstanceState?.getInt("importFolder", -1) ?: -1
        importName = savedInstanceState?.getString("importName")

        recyclerViewFolders = findViewById(R.id.recyclerViewFolders)
        recyclerViewFiles = findViewById(R.id.recyclerViewFiles)
        txtFolderTitle = findViewById(R.id.txtFolderTitle)
        radioDirection = findViewById(R.id.radioDirection)

        val speech = findViewById<android.widget.CheckBox>(R.id.checkSpeech)
        speech.isChecked = settings.getBoolean("speech", speech.isChecked)
        radioDirection.check(if (settings.getBoolean("eng_to_rus",
                radioDirection.checkedRadioButtonId == R.id.radioEngToRus))
            R.id.radioEngToRus else R.id.radioRusToEng)
        speech.setOnCheckedChangeListener { _, checked ->
            settings.edit().putBoolean("speech", checked).apply()
        }
        radioDirection.setOnCheckedChangeListener { _, checkedId ->
            if (checkedId == R.id.radioEngToRus || checkedId == R.id.radioRusToEng) {
                settings.edit().putBoolean("eng_to_rus", checkedId == R.id.radioEngToRus).apply()
            }
        }

        currentFolderIndex = settings.getInt("selected_folder", savedInstanceState?.getInt("folder", -1) ?: -1)
        if (currentFolderIndex !in fileManager.getFolders().indices) currentFolderIndex = -1
        findViewById<android.widget.Button>(R.id.btnVoice).setOnClickListener { showVoiceSettings() }
        val voiceButton = findViewById<android.widget.Button>(R.id.btnVoice)
        val parent = voiceButton.parent as android.widget.LinearLayout
        parent.addView(android.widget.Button(this).apply {
            text = "Резервные копии"
            layoutParams = android.widget.LinearLayout.LayoutParams(-1, (44 * resources.displayMetrics.density).toInt())
            roundButton(this)
            setTextColor(-1)
            setOnClickListener { showBackupMenu() }
        }, parent.indexOfChild(voiceButton) + 1)
        parent.addView(android.widget.Button(this).apply {
            text = "Диагностика"
            layoutParams = android.widget.LinearLayout.LayoutParams(-1, (44 * resources.displayMetrics.density).toInt())
            roundButton(this)
            setOnClickListener { showDiagnostics() }
        }, parent.indexOfChild(voiceButton) + 2)
        parent.addView(TextView(this).apply {
            val info = packageManager.getPackageInfo(packageName, 0)
            val code = if (android.os.Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
            text = "Версия ${info.versionName} (сборка $code)"
            textSize = 12f
            gravity = android.view.Gravity.CENTER
            setTextColor(android.graphics.Color.LTGRAY)
        }, parent.indexOfChild(voiceButton) + 3)
        setupFolderList()
        if (currentFolderIndex >= 0) setupFileList(currentFolderIndex)
        findViewById<android.widget.Button>(R.id.btnList).setOnClickListener { showListDialog() }
        findViewById<android.widget.Button>(R.id.btnFolder).setOnClickListener { showFolderDialog(null) }
        if (savedInstanceState == null) resumeStudySession()
    }

    private fun resumeStudySession() {
        val prefs = getSharedPreferences("wordlearner_session", MODE_PRIVATE)
        val raw = prefs.getString("active", null) ?: return
        val state = runCatching { org.json.JSONObject(raw) }.getOrNull()
        if (state == null) { prefs.edit().remove("active").commit(); return }
        val folder = state.optInt("folder", -1)
        val name = state.optString("listName")
        if (name !in fileManager.getFilesForFolder(folder)) {
            prefs.edit().remove("active").commit()
            return
        }
        currentFolderIndex = folder
        setupFolderList()
        setupFileList(folder)
        startActivity(android.content.Intent(this, StudyActivity::class.java).apply {
            putExtra("folder", folder)
            putExtra("listName", name)
            putExtra("direction", state.optString("direction", "eng_to_rus"))
            putExtra("speech", state.optBoolean("speech"))
            putExtra("resumeSession", true)
        })
    }


    private fun roundButton(button: android.widget.Button) {
        val density = resources.displayMetrics.density
        val shape = android.graphics.drawable.GradientDrawable().apply {
            setColor(android.graphics.Color.parseColor("#424242"))
            cornerRadius = 14 * density
        }
        val ripple = android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(0x33FFFFFF), shape, null)
        button.backgroundTintList = null
        button.background = android.graphics.drawable.InsetDrawable(
            ripple, (3 * density).toInt(), (4 * density).toInt(),
            (3 * density).toInt(), (4 * density).toInt())
        button.setTextColor(android.graphics.Color.WHITE)
    }

    private fun applySafeInsets(view: android.view.View) {
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(view) { v, insets ->
            val bars = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars() or androidx.core.view.WindowInsetsCompat.Type.displayCutout())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        androidx.core.view.ViewCompat.requestApplyInsets(view)
    }

    private fun menuBuilder() = androidx.appcompat.app.AlertDialog.Builder(this, R.style.WordLearnerDialog)

    private fun showDiagnostics() {
        val items = arrayOf("Логирование: " + if (DiagnosticLog.enabled(this)) "включено" else "выключено",
            "Уровень: " + DiagnosticLog.level(this), "Просмотреть последние записи",
            "Экспортировать ZIP", "Очистить журнал")
        menuBuilder().setTitle("Диагностика — " + String.format(java.util.Locale.US, "%.2f", DiagnosticLog.size(this) / 1000000.0) + " / 50 МБ")
            .setItems(items) { _, action ->
                when (action) {
                    0 -> { DiagnosticLog.setEnabled(this, !DiagnosticLog.enabled(this)); showDiagnostics() }
                    1 -> menuBuilder().setTitle("Уровень логирования")
                        .setSingleChoiceItems(DiagnosticLog.levels.toTypedArray(), DiagnosticLog.levels.indexOf(DiagnosticLog.level(this))) { d, i ->
                            DiagnosticLog.setLevel(this, DiagnosticLog.levels[i]); d.dismiss(); showDiagnostics()
                        }.show()
                    2 -> {
                        val view = TextView(this).apply {
                            text = runCatching { DiagnosticLog.preview(this@MainActivity) }.getOrElse { it.toString() }
                            setTextIsSelectable(true); textSize = 12f; setPadding(16,16,16,16)
                        }
                        menuBuilder().setTitle("Последние записи").setView(android.widget.ScrollView(this).apply { addView(view) })
                            .setPositiveButton("Закрыть", null).show()
                    }
                    3 -> try {
                        startActivityForResult(android.content.Intent(android.content.Intent.ACTION_CREATE_DOCUMENT).apply {
                            addCategory(android.content.Intent.CATEGORY_OPENABLE)
                            type = "application/zip"
                            putExtra(android.content.Intent.EXTRA_TITLE, "WordLearner-logs.zip")
                        }, 714)
                    } catch (e: Exception) { toast("Ошибка: " + e.message) }
                    4 -> menuBuilder().setTitle("Очистить журнал?")
                        .setNegativeButton("Отмена", null).setPositiveButton("Очистить") { _, _ ->
                            runCatching { DiagnosticLog.clear(this) }.onSuccess { toast("Журнал очищен") }.onFailure { toast("Ошибка: " + it.message) }
                        }.show()
                }
            }.show()
    }

    private fun showBackupMenu() {
        menuBuilder().setTitle("Резервные копии")
            .setItems(arrayOf("Создать резервную копию", "Восстановить резервную копию", "Импорт старой базы Samsung (data.tar)")) { _, action ->
                val intent = android.content.Intent(if (action == 0) android.content.Intent.ACTION_CREATE_DOCUMENT else android.content.Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(android.content.Intent.CATEGORY_OPENABLE)
                    type = if (action == 0) "application/json" else "*/*"
                    if (action == 0) putExtra(android.content.Intent.EXTRA_TITLE, "WordLearner-backup.json")
                }
                try { startActivityForResult(intent, 710 + action) }
                catch (e: Exception) { toast("Не удалось открыть выбор файла") }
            }.show()
    }

    private fun handleBackupResult(code: Int, uri: android.net.Uri) {
        fun execute() {
            try {
                when (code) {
                    710 -> {
                        contentResolver.openOutputStream(uri, "wt")?.use { fileManager.exportBackup(it) }
                            ?: error("Не удалось открыть файл")
                        toast("Резервная копия сохранена")
                    }
                    711 -> {
                        val count = contentResolver.openInputStream(uri)?.use { fileManager.restoreBackup(it) }
                            ?: error("Не удалось открыть файл")
                        getSharedPreferences("wordlearner_session", MODE_PRIVATE).edit().remove("active").commit()
                        toast("Восстановлено слов: " + count)
                        recreate()
                    }
                    712 -> {
                        val count = contentResolver.openInputStream(uri)?.use { fileManager.importLegacyBackup(it) }
                            ?: error("Не удалось открыть файл")
                        toast("Импортировано слов: " + count)
                        recreate()
                    }
                }
            } catch (e: Exception) { toast("Ошибка: " + (e.message ?: "неверный файл")) }
        }
        if (code == 711) {
            menuBuilder().setTitle("Восстановить данные?")
                .setMessage("Все текущие папки, списки, слова и настройки будут заменены. Сначала сохраните резервную копию.")
                .setNegativeButton("Отмена", null).setPositiveButton("Восстановить") { _, _ -> execute() }.show()
        } else execute()
    }

    private fun showVoiceSettings() {
        val prefs = settings
        val root = android.widget.LinearLayout(this).apply {
            orientation = 1
            setPadding(24, 12, 24, 12)
        }
        fun label(s: String) { root.addView(TextView(this).apply { text = s }) }
        fun spinner() = android.widget.Spinner(this).also { root.addView(it) }
        fun fill(s: android.widget.Spinner, items: List<String>) {
            s.adapter = android.widget.ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, items)
        }
        label("Синтезатор речи")
        val engines = spinner()
        label("Английский голос")
        val en = spinner()
        label("Русский голос")
        val ru = spinner()
        val speedLabel = TextView(this)
        root.addView(speedLabel)
        val speed = android.widget.SeekBar(this).apply {
            max = 10
            progress = ((prefs.getFloat("speech_rate", 1f) - 0.5f) * 10).toInt().coerceIn(0, 10)
        }
        root.addView(speed)
        fun rate() = 0.5f + speed.progress / 10f
        fun updateRate() { speedLabel.text = "Скорость: " + String.format(java.util.Locale.US, "%.1fx", rate()) }
        updateRate()
        speed.setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: android.widget.SeekBar?, p: Int, user: Boolean) { updateRate() }
            override fun onStartTrackingTouch(s: android.widget.SeekBar?) {}
            override fun onStopTrackingTouch(s: android.widget.SeekBar?) {}
        })
        var tts: android.speech.tts.TextToSpeech? = null
        var ready = false
        var closed = false
        var generation = 0
        var engineNames = listOf("")
        var enVoices = emptyList<android.speech.tts.Voice>()
        var ruVoices = emptyList<android.speech.tts.Voice>()
        var loadedEngine: String? = null
        fun chosen(s: android.widget.Spinner, voices: List<android.speech.tts.Voice>) =
            voices.getOrNull(s.selectedItemPosition - 1)
        fun preview(s: android.widget.Spinner, voices: List<android.speech.tts.Voice>, locale: java.util.Locale, sample: String) {
            val t = tts
            if (!ready || t == null) { toast("Синтезатор ещё не готов"); return }
            val voice = chosen(s, voices)
            val result = if (voice != null) t.setVoice(voice) else t.setLanguage(locale)
            if (result < 0) { toast("Голос недоступен"); return }
            t.setSpeechRate(rate())
            if (t.speak(sample, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "preview") < 0) toast("Ошибка озвучивания")
        }
        root.addView(android.widget.Button(this).apply {
            roundButton(this)
            text = "Прослушать английский"
            setOnClickListener { preview(en, enVoices, java.util.Locale.US, "Hello! This is an example of English pronunciation.") }
        })
        root.addView(android.widget.Button(this).apply {
            roundButton(this)
            text = "Прослушать русский"
            setOnClickListener { preview(ru, ruVoices, java.util.Locale("ru", "RU"), "Здравствуйте! Это пример произношения.") }
        })
        val scroll = android.widget.ScrollView(this).apply { addView(root) }
        val dialog = menuBuilder().setTitle("Настройки озвучивания")
            .setView(scroll).setNegativeButton("Отмена", null).setPositiveButton("Сохранить", null).create()
        fun load(engine: String) {
            if (closed || loadedEngine == engine) return
            loadedEngine = engine
            val token = ++generation
            ready = false
            dialog.getButton(-1)?.isEnabled = false
            tts?.stop(); tts?.shutdown()
            enVoices = emptyList(); ruVoices = emptyList()
            fill(en, listOf("Загрузка...")); fill(ru, listOf("Загрузка..."))
            tts = android.speech.tts.TextToSpeech(this, { status ->
                root.post {
                    if (!closed && token == generation) {
                        ready = status == android.speech.tts.TextToSpeech.SUCCESS
                        if (ready) {
                            val voices = tts?.voices.orEmpty().sortedBy { it.name }
                            enVoices = voices.filter { it.locale.language == "en" }
                            ruVoices = voices.filter { it.locale.language == "ru" }
                            fun populate(s: android.widget.Spinner, list: List<android.speech.tts.Voice>, key: String) {
                                fill(s, listOf("По умолчанию") + list.map {
                                    it.locale.getDisplayName(java.util.Locale("ru")) + " — " + it.name +
                                        if (it.isNetworkConnectionRequired) " (интернет)" else ""
                                })
                                val saved = prefs.getString(key + engine, "")
                                s.setSelection(list.indexOfFirst { it.name == saved } + 1)
                            }
                            populate(en, enVoices, "voice_en_")
                            populate(ru, ruVoices, "voice_ru_")
                            dialog.getButton(-1)?.isEnabled = true
                        } else {
                            fill(en, listOf("Недоступно")); fill(ru, listOf("Недоступно"))
                            toast("Не удалось запустить синтезатор")
                        }
                    }
                }
            }, engine.ifEmpty { null })
        }
        dialog.setOnDismissListener { closed = true; generation++; tts?.stop(); tts?.shutdown(); tts = null }
        dialog.show()
        dialog.getButton(-1).isEnabled = false
        dialog.getButton(-1).setOnClickListener {
            if (ready) {
                val engine = loadedEngine ?: ""
                prefs.edit().putString("tts_engine", engine)
                    .putString("voice_en_" + engine, chosen(en, enVoices)?.name ?: "")
                    .putString("voice_ru_" + engine, chosen(ru, ruVoices)?.name ?: "")
                    .putFloat("speech_rate", rate()).apply()
                dialog.dismiss()
            }
        }
        val probe = android.speech.tts.TextToSpeech(this) { _ -> }
        val available = probe.engines.orEmpty()
        probe.shutdown()
        engineNames = listOf("") + available.map { it.name }
        fill(engines, listOf("Системный по умолчанию") + available.map { it.label ?: it.name })
        engines.setSelection(engineNames.indexOf(prefs.getString("tts_engine", "")).coerceAtLeast(0))
        engines.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
                load(engineNames[position])
            }
        }
        load(engineNames[engines.selectedItemPosition.coerceAtLeast(0)])
    }

    private fun setupFolderList() {
        val folders = fileManager.getFolders()
        val adapter = WordAdapter(folders, selectedItem = folders.getOrNull(currentFolderIndex), onItemLongClick = { name -> showFolderMenu(folders.indexOf(name)) }) { folderName ->
            val index = folders.indexOf(folderName)
            currentFolderIndex = index
            (recyclerViewFolders.adapter as? WordAdapter)?.selectItem(folderName)
            setupFileList(index)
        }

        recyclerViewFolders.itemAnimator = null
        recyclerViewFolders.layoutManager = LinearLayoutManager(this)
        recyclerViewFolders.adapter = adapter
        if (currentFolderIndex in folders.indices) recyclerViewFolders.scrollToPosition(currentFolderIndex)
    }

    private fun showFolderMenu(index: Int) {
        val name = fileManager.getFolders().getOrNull(index) ?: return
        menuBuilder().setTitle(name)
            .setItems(arrayOf("Переименовать папку", "Удалить папку")) { _, action ->
                if (action == 0) showFolderDialog(index)
                else menuBuilder()
                    .setTitle("Удалить папку?")
                    .setMessage("Папка «$name», все её списки и слова будут удалены. Отменить удаление нельзя.")
                    .setNegativeButton("Отмена", null)
                    .setPositiveButton("Удалить") { _, _ ->
                        val previous = currentFolderIndex
                        if (fileManager.deleteFolder(index)) {
                            val last = fileManager.getFolders().lastIndex
                            currentFolderIndex = when {
                                last < 0 -> -1
                                previous > index -> previous - 1
                                previous == index -> index.coerceAtMost(last)
                                else -> previous
                            }
                            setupFolderList()
                            if (currentFolderIndex >= 0) setupFileList(currentFolderIndex)
                            else {
                                recyclerViewFiles.adapter = null
                                txtFolderTitle.text = "📄 Списки:"
                            }
                        }
                    }.show()
            }.show()
    }

    private fun showFolderDialog(index: Int?) {
        val input = android.widget.EditText(this)
        input.setSingleLine(true)
        input.hint = "Название папки"
        if (index != null) {
            input.setText(fileManager.getFolders()[index])
            input.selectAll()
        }
        val dialog = menuBuilder()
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
        val dialog = menuBuilder()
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
                    offerEmptyListImport(folderIndex, name.text.toString().trim())
                }
            }
        }
        dialog.show()
    }

    private fun offerEmptyListImport(folder: Int, name: String) {
        menuBuilder().setTitle("Список «$name» пуст")
            .setMessage("Импортировать слова из Excel или добавить их вручную?")
            .setPositiveButton("Импорт Excel") { _, _ -> openExcelImport(folder, name) }
            .setNeutralButton("Вручную") { _, _ -> showWordEditor(folder, name) }
            .setNegativeButton("Позже", null).show()
    }

    private fun openExcelImport(folder: Int, name: String) {
        importFolder = folder
        importName = name
        val intent = android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(android.content.Intent.CATEGORY_OPENABLE)
            type = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        }
        try { startActivityForResult(intent, 701) }
        catch (e: android.content.ActivityNotFoundException) { toast("Нет приложения для выбора файла") }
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

    private fun resetListProgress(folder: Int, name: String, after: () -> Unit) {
        menuBuilder().setTitle("Сбросить прогресс?")
            .setMessage("Все слова списка «$name» будут отмечены для изучения. Обучение начнётся с первого этапа.")
            .setNegativeButton("Отмена", null).setPositiveButton("Сбросить") { _, _ ->
                if (fileManager.resetProgress(folder, name)) {
                    val prefs = getSharedPreferences("wordlearner_session", MODE_PRIVATE)
                    val state = runCatching { org.json.JSONObject(prefs.getString("active", null) ?: "") }.getOrNull()
                    if (state != null && state.optInt("folder", -1) == folder && state.optString("listName") == name)
                        prefs.edit().remove("active").commit()
                    after()
                    toast("Прогресс сброшен")
                }
            }.show()
    }

    private fun updateSessionSelection(folder: Int, name: String, index: Int, checked: Boolean) {
        val prefs = getSharedPreferences("wordlearner_session", MODE_PRIVATE)
        val state = runCatching { org.json.JSONObject(prefs.getString("active", null) ?: "") }.getOrNull() ?: return
        if (state.optInt("folder", -1) != folder || state.optString("listName") != name) return
        val counts = state.optJSONObject("streaks") ?: org.json.JSONObject()
        counts.remove(index.toString())
        state.put("streaks", counts)
        val old = state.getJSONArray("rows")
        val rows = MutableList(old.length()) { old.getInt(it) }
        val cursor = state.optInt("index")
        val current = rows.getOrNull(cursor)
        if (checked) {
            if (index !in rows.drop(cursor)) rows.add(index)
        } else {
            val before = rows.take(cursor).count { it == index }
            rows.removeAll { it == index }
            state.put("index", (cursor - before).coerceAtLeast(0))
            if (current == index) {
                state.put("answer", "").put("mistakes", 0).put("revealed", false)
                    .put("retryPending", false).put("notice", "").put("selectionStart", 0).put("selectionEnd", 0)
            }
        }
        if (state.optInt("index") >= rows.size) {
            val allWords = fileManager.loadWords(folder, name)
            val remaining = allWords.indices.filter { allWords[it].learning }.shuffled()
            if (remaining.isEmpty()) { prefs.edit().remove("active").commit(); return }
            rows.clear(); rows.addAll(remaining)
            state.put("stage", 2).put("index", 0).put("answer", "").put("mistakes", 0)
                .put("revealed", false).put("retryPending", false).put("notice", "")
                .put("selectionStart", 0).put("selectionEnd", 0)
        }
        state.put("rows", org.json.JSONArray(rows))
        prefs.edit().putString("active", state.toString()).commit()
    }

    private fun showWordEditor(folderIndex: Int, fileName: String) {
        val dialog = android.app.Dialog(this, android.R.style.Theme_Material_NoActionBar)
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        val root = android.widget.LinearLayout(this).apply {
            orientation = 1
            setBackgroundColor(android.graphics.Color.parseColor("#121212"))
        }
        fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()
        fun label(value: String, size: Float = 14f) = TextView(this).apply {
            text = value; textSize = size; setTextColor(-1)
            setPadding(dp(6), dp(5), dp(6), dp(5))
        }
        fun button(value: String, action: () -> Unit) = android.widget.Button(this).apply {
            text = value; textSize = 12f; minWidth = 0; minimumWidth = 0
            setPadding(0, 0, 0, 0)
            roundButton(this)
            setTextColor(-1); setOnClickListener { action() }
        }
        fun check() = android.widget.CheckBox(this).apply {
            buttonTintList = android.content.res.ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                intArrayOf(android.graphics.Color.parseColor("#03DAC6"), android.graphics.Color.GRAY))
        }
        val titleBar = android.widget.LinearLayout(this).apply { gravity = android.view.Gravity.CENTER_VERTICAL }
        titleBar.addView(button("‹") { dialog.dismiss() }, android.widget.LinearLayout.LayoutParams(dp(48), dp(48)))
        val editorTitle = label("Управление: $fileName", 18f)
        titleBar.addView(editorTitle, android.widget.LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(titleBar)
        val toolbar = android.widget.LinearLayout(this)
        root.addView(toolbar)
        val header = android.widget.LinearLayout(this).apply { gravity = android.view.Gravity.CENTER_VERTICAL }
        root.addView(header)
        header.addView(label("🇬🇧 Английский"), android.widget.LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(label("🇷🇺 Русский"), android.widget.LinearLayout.LayoutParams(0, -2, 1f))
        val all = check()
        header.addView(all, android.widget.LinearLayout.LayoutParams(dp(40), -2))
        header.addView(android.view.View(this), android.widget.LinearLayout.LayoutParams(dp(72), 1))
        val table = android.widget.LinearLayout(this).apply { orientation = 1 }
        val scroll = android.widget.ScrollView(this).apply { addView(table) }
        root.addView(scroll, android.widget.LinearLayout.LayoutParams(-1, 0, 1f))
        var updating = false
        lateinit var refresh: () -> Unit
        fun editWord(index: Int?) {
            val old = index?.let { fileManager.loadWords(folderIndex, fileName).getOrNull(it) }
            val en = android.widget.EditText(this).apply { hint = "Английское слово"; setTextColor(android.graphics.Color.WHITE); setHintTextColor(android.graphics.Color.LTGRAY); setSingleLine(true); setText(old?.english ?: "") }
            val ru = android.widget.EditText(this).apply { hint = "Русский перевод"; setTextColor(android.graphics.Color.WHITE); setHintTextColor(android.graphics.Color.LTGRAY); setSingleLine(true); setText(old?.russian ?: "") }
            val fields = android.widget.LinearLayout(this).apply {
                orientation = 1; setPadding(dp(16), 0, dp(16), 0); addView(en); addView(ru)
            }
            val d = menuBuilder()
                .setTitle(if (index == null) "Добавить слово" else "Редактировать слово")
                .setView(fields).setNegativeButton("Отмена", null)
                .setPositiveButton(if (index == null) "Добавить" else "Сохранить", null).create()
            d.setOnShowListener { d.getButton(-1).setOnClickListener {
                val a = en.text.toString().trim(); val b = ru.text.toString().trim()
                if (a.isBlank() || b.isBlank() || a.contains("|") || b.contains("|")) ru.error = "Проверьте оба поля"
                else {
                    val words = fileManager.loadWords(folderIndex, fileName).toMutableList()
                    if (index == null) words.add(0, com.example.wordlearner.models.Word(a, b))
                    else if (index in words.indices) words[index] = words[index].copy(english = a, russian = b)
                    fileManager.saveWords(folderIndex, fileName, words)
                    d.dismiss(); refresh()
                    if (index == null) scroll.scrollTo(0, 0)
                }
            } }
            d.show()
        }
        fun updateTitle(words: List<com.example.wordlearner.models.Word>) {
            editorTitle.text = "Управление: $fileName (${words.count { it.learning }} из ${words.size})"
        }
        refresh = {
            val words = fileManager.loadWords(folderIndex, fileName)
            updateTitle(words)
            updating = true
            all.isChecked = words.isNotEmpty() && words.all { it.learning }
            updating = false
            table.removeAllViews()
            words.forEachIndexed { index, word ->
                val row = android.widget.LinearLayout(this).apply {
                    gravity = android.view.Gravity.CENTER_VERTICAL
                    minimumHeight = dp(48)
                    setBackgroundColor(android.graphics.Color.parseColor("#202020"))
                }
                row.addView(label(word.english), android.widget.LinearLayout.LayoutParams(0, -2, 1f))
                row.addView(label(word.russian), android.widget.LinearLayout.LayoutParams(0, -2, 1f))
                val selected = check().apply { isChecked = word.learning }
                row.addView(selected, android.widget.LinearLayout.LayoutParams(dp(40), -2))
                selected.setOnCheckedChangeListener { _, checked ->
                    val updated = fileManager.loadWords(folderIndex, fileName).toMutableList()
                    if (index in updated.indices) {
                        updated[index] = updated[index].copy(learning = checked)
                        fileManager.saveWords(folderIndex, fileName, updated)
                        updateSessionSelection(folderIndex, fileName, index, checked)
                        updateTitle(updated)
                        updating = true; all.isChecked = updated.all { it.learning }; updating = false
                    }
                }
                row.addView(button("✏") { editWord(index) }, android.widget.LinearLayout.LayoutParams(dp(36), dp(48)))
                row.addView(button("✕") {
                    menuBuilder().setMessage("Удалить «${word.english}»?")
                        .setNegativeButton("Отмена", null).setPositiveButton("Удалить") { _, _ ->
                            val updated = fileManager.loadWords(folderIndex, fileName).toMutableList()
                            if (index in updated.indices) updated.removeAt(index)
                            fileManager.saveWords(folderIndex, fileName, updated); refresh()
                        }.show()
                }, android.widget.LinearLayout.LayoutParams(dp(36), dp(48)))
                table.addView(row)
                table.addView(android.view.View(this), android.widget.LinearLayout.LayoutParams(-1, dp(2)))
            }
        }
        all.setOnCheckedChangeListener { _, checked ->
            if (!updating) {
                val previous = fileManager.loadWords(folderIndex, fileName)
                fileManager.saveWords(folderIndex, fileName, previous.map { it.copy(learning = checked) })
                previous.forEachIndexed { i, word -> if (word.learning != checked) updateSessionSelection(folderIndex, fileName, i, checked) }
                refresh()
            }
        }
        toolbar.addView(button("＋ Добавить") { editWord(null) }, android.widget.LinearLayout.LayoutParams(0, -2, 1f))
        toolbar.addView(button("↺ Сброс") { resetListProgress(folderIndex, fileName) { refresh() } }, android.widget.LinearLayout.LayoutParams(0, -2, 1f))
        toolbar.addView(button("📚 Учить") { dialog.dismiss(); startStudy(folderIndex, fileName) }, android.widget.LinearLayout.LayoutParams(0, -2, 1f))
        dialog.setContentView(root)
        dialog.show()
        dialog.window?.let { w ->
            w.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.parseColor("#121212")))
            w.setLayout(-1, -1)
            androidx.core.view.WindowCompat.setDecorFitsSystemWindows(w, false)
            androidx.core.view.WindowCompat.getInsetsController(w, w.decorView).apply {
                isAppearanceLightStatusBars = false
                isAppearanceLightNavigationBars = false
            }
        }
        applySafeInsets(root)
        refresh()
    }

    private fun startStudy(folderIndex: Int, fileName: String) {
        val allWords = fileManager.loadWords(folderIndex, fileName)
        if (allWords.isEmpty()) { offerEmptyListImport(folderIndex, fileName); return }
        val words = allWords.filter { it.learning }
        if (words.isEmpty()) {
            toast("Нет отмеченных слов для изучения")
            return
        }
        val direction = if (radioDirection.checkedRadioButtonId == R.id.radioEngToRus) "eng_to_rus" else "rus_to_eng"
        val session = runCatching {
            org.json.JSONObject(getSharedPreferences("wordlearner_session", MODE_PRIVATE).getString("active", null) ?: "")
        }.getOrNull()
        if (session != null && session.optInt("folder", -1) == folderIndex && session.optString("listName") == fileName) {
            resumeStudySession()
            return
        }
        val intent = android.content.Intent(this, StudyActivity::class.java)
        intent.putExtra("folder", folderIndex)
        intent.putExtra("listName", fileName)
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
        menuBuilder().setTitle(name)
            .setItems(arrayOf("✏️ Переименовать список", "📄 Управление словами", "📂 Переместить в другую папку", "📥 Импортировать слова из Excel", "🗑️ Удалить список", "📤 Экспортировать слова в Excel", "↺ Сбросить прогресс")) { _, action ->
                when (action) {
                    0 -> {
                        val input = android.widget.EditText(this).apply { setSingleLine(true); setText(name); selectAll() }
                        val d = menuBuilder().setTitle("Переименовать список").setView(input).setNegativeButton("Отмена", null).setPositiveButton("Сохранить", null).create()
                        d.setOnShowListener { d.getButton(-1).setOnClickListener {
                            if (fileManager.relocateList(folder, name, folder, input.text.toString())) { d.dismiss(); setupFileList(folder) }
                            else input.error = "Введите уникальное непустое название"
                        } }
                        d.show()
                    }
                    1 -> showWordEditor(folder, name)
                    6 -> resetListProgress(folder, name) { setupFileList(folder) }
                    2 -> {
                        val folders = fileManager.getFolders()
                        val targets = folders.indices.filter { it != folder }
                        if (targets.isEmpty()) toast("Нет других папок")
                        else menuBuilder().setTitle("Выберите папку")
                            .setItems(targets.map { folders[it] }.toTypedArray()) { _, i ->
                                if (fileManager.relocateList(folder, name, targets[i], name)) setupFileList(folder)
                                else toast("В папке уже есть список с таким названием")
                            }.show()
                    }
                    3 -> openExcelImport(folder, name)
                    5 -> {
                        importFolder = folder
                        importName = name
                        val intent = android.content.Intent(android.content.Intent.ACTION_CREATE_DOCUMENT).apply {
                            addCategory(android.content.Intent.CATEGORY_OPENABLE)
                            type = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                            putExtra(android.content.Intent.EXTRA_TITLE, name + ".xlsx")
                        }
                        try { startActivityForResult(intent, 713) }
                        catch (e: Exception) { toast("Не удалось открыть выбор файла") }
                    }
                    4 -> menuBuilder().setTitle("Удалить список?")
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
        if (requestCode == 714) {
            val uri = data?.data
            if (resultCode == RESULT_OK && uri != null) {
                Thread {
                    val result = runCatching {
                        contentResolver.openOutputStream(uri, "wt")?.use { DiagnosticLog.export(this, it) }
                            ?: error("Не удалось открыть файл")
                    }
                    runOnUiThread { toast(if (result.isSuccess) "Журнал сохранён" else "Ошибка: " + result.exceptionOrNull()?.message) }
                }.start()
            }
            return
        }
        if (requestCode in 710..712) {
            if (resultCode == RESULT_OK) data?.data?.let { handleBackupResult(requestCode, it) }
            return
        }
        if (requestCode == 713) {
            val name = importName
            importName = null
            val uri = data?.data
            if (resultCode == RESULT_OK && name != null && uri != null) {
                try {
                    check(name in fileManager.getFilesForFolder(importFolder)) { "Список недоступен" }
                    val words = fileManager.loadWords(importFolder, name)
                    contentResolver.openOutputStream(uri, "wt")?.use {
                        com.example.wordlearner.utils.ExcelWriter.write(it, words)
                    } ?: error("Не удалось открыть файл")
                    toast("Экспортировано слов: " + words.size)
                } catch (e: Exception) { toast("Ошибка экспорта: " + e.message) }
            }
            return
        }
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
            menuBuilder().setTitle("Внимание!")
                .setMessage("В этом списке уже есть слова. Вы действительно хотите добавить слова из Excel в этот список? Существующие слова не будут удалены.")
                .setNegativeButton("Отмена", null).setPositiveButton("Добавить") { _, _ -> performImport() }.show()
        } else performImport()
    }
}
