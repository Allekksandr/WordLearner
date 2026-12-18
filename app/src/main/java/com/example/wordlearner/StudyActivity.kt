package com.example.wordlearner

import android.os.Bundle
import com.example.wordlearner.utils.DiagnosticLog
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.wordlearner.models.Word

class StudyActivity : AppCompatActivity() {

    private lateinit var txtWord: TextView
    private lateinit var editAnswer: EditText
    private lateinit var btnHelp: Button
    private lateinit var btnCheck: Button

    private var words = listOf<Word>()
    private var currentIndex = 0
    private var mistakes = 0
    private var revealed = false
    private var retryPending = false
    private var replacement: String? = null
    private var internalEdit = false
    private lateinit var notice: TextView
    private lateinit var manager: com.example.wordlearner.utils.FileManager
    private var folder = -1
    private var listName = ""
    private var rowIndices = listOf<Int>()
    private var stage = 1
    private val streaks = mutableMapOf<Int, Int>()
    private var completed = false
    private lateinit var stageLabel: TextView
    private lateinit var segments: List<View>

    private fun updateProgress() {
        if (currentIndex !in rowIndices.indices) return
        stageLabel.text = (if (stage == 1) "Этап 1 — изучение" else "Этап 2 — закрепление") +
            "   ${currentIndex + 1} из ${words.size}"
        val count = if (stage == 2) streaks[rowIndices[currentIndex]] ?: 0 else 0
        segments.forEachIndexed { i, view ->
            view.background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 4 * resources.displayMetrics.density
                setColor(android.graphics.Color.parseColor(if (i < count) "#29966B" else "#424242"))
            }
            view.visibility = if (stage == 2) View.VISIBLE else View.GONE
        }
    }
    private var readyToSave = false
    private val sessionPrefs by lazy { getSharedPreferences("wordlearner_session", MODE_PRIVATE) }

    private fun persistSession() {
        if (!readyToSave) return
        if (completed) {
            sessionPrefs.edit().remove("active").commit()
            return
        }
        val counts = org.json.JSONObject()
        streaks.forEach { (row, count) -> counts.put(row.toString(), count) }
        val state = org.json.JSONObject()
            .put("folder", folder).put("listName", listName)
            .put("direction", direction).put("speech", intent.getBooleanExtra("speech", false))
            .put("stage", stage).put("rows", org.json.JSONArray(rowIndices))
            .put("index", currentIndex).put("streaks", counts)
            .put("mistakes", mistakes).put("revealed", revealed)
            .put("retryPending", retryPending).put("answer", editAnswer.text.toString())
            .put("notice", notice.text.toString())
            .put("selectionStart", editAnswer.selectionStart).put("selectionEnd", editAnswer.selectionEnd)
        val saved = sessionPrefs.edit().putString("active", state.toString()).commit()
        DiagnosticLog.write(this, if (saved) "DEBUG" else "ERROR", "Session save=$saved stage=$stage index=$currentIndex rows=${rowIndices.size} mistakes=$mistakes streaks=$streaks")
    }

    private fun restoreSession(): Bundle? {
        if (!intent.getBooleanExtra("resumeSession", false)) return null
        return runCatching {
            val state = org.json.JSONObject(sessionPrefs.getString("active", null) ?: return null)
            if (state.getInt("folder") != folder || state.getString("listName") != listName) return null
            val rows = state.getJSONArray("rows")
            val counts = state.getJSONObject("streaks")
            Bundle().apply {
                putIntegerArrayList("rows", ArrayList(List(rows.length()) { rows.getInt(it) }))
                putBundle("streaks", Bundle().apply { counts.keys().forEach { putInt(it, counts.getInt(it)) } })
                for (key in listOf("stage", "index", "mistakes", "selectionStart", "selectionEnd")) putInt(key, state.optInt(key))
                for (key in listOf("revealed", "retryPending")) putBoolean(key, state.optBoolean(key))
                for (key in listOf("answer", "notice")) putString(key, state.optString(key))
            }
        }.getOrNull()
    }

    override fun onPause() {
        persistSession()
        super.onPause()
    }

    override fun onStop() {
        persistSession()
        super.onStop()
    }

    private fun resetStreak() {
        if (stage == 2) streaks[rowIndices[currentIndex]] = 0
        updateProgress()
    }

    private fun nextRound(): Boolean {
        val all = manager.loadWords(folder, listName)
        rowIndices = all.indices.filter { all[it].learning }.shuffled()
        DiagnosticLog.write(this, "INFO", "Round ended stage=$stage remaining=${rowIndices.size}")
        if (rowIndices.isEmpty()) return false
        stage = 2
        words = rowIndices.map { all[it] }
        currentIndex = 0
        return true
    }
    private fun message(text: String) { notice.text = text }
    private fun paint(color: String) {
        val density = resources.displayMetrics.density
        editAnswer.background = android.graphics.drawable.GradientDrawable().apply {
            setColor(android.graphics.Color.parseColor("#2C2C2C"))
            cornerRadius = 9 * density
            setStroke(maxOf(1, ((if (color == "#424242") 1 else 2) * density).toInt()), android.graphics.Color.parseColor(when (color) { "#872B2B" -> "#F44336"; "#E6C84F" -> "#E6C84F"; else -> "#606060" }))
        }
        editAnswer.backgroundTintList = null
        editAnswer.setPadding((16 * density).toInt(), (16 * density).toInt(), (16 * density).toInt(), (16 * density).toInt())
        editAnswer.setTextColor(android.graphics.Color.WHITE)
    }
    private fun replaceAnswer(text: String) {
        internalEdit = true
        editAnswer.setText(text)
        internalEdit = false
    }
    private fun reveal() {
        revealed = true
        retryPending = true
        replaceAnswer(correctAnswer())
        editAnswer.selectAll()
        paint("#E6C84F")
        speakAnswer(correctAnswer())
    }
    private fun correctAnswer() = if (direction == "eng_to_rus") words[currentIndex].russian else words[currentIndex].english
    private var direction = "eng_to_rus" // по умолчанию

    private var speech: android.speech.tts.TextToSpeech? = null
    private var speechReady = false

    private var pendingSpeech: String? = null
    private var finishAfterSpeech = false

    private fun speakAnswer(text: String): Boolean {
        if (text.isBlank() || speech == null) return false
        if (!speechReady) {
            pendingSpeech = text
            return true
        }
        val engine = speech ?: return false
        val locale = if (direction == "eng_to_rus") java.util.Locale("ru", "RU") else java.util.Locale.US
        val prefs = getSharedPreferences("wordlearner_settings", MODE_PRIVATE)
        val selectedEngine = prefs.getString("tts_engine", "") ?: ""
        val key = if (direction == "eng_to_rus") "voice_ru_" else "voice_en_"
        val name = prefs.getString(key + selectedEngine, "")
        val voice = engine.voices.orEmpty().firstOrNull { it.name == name && it.locale.language == locale.language }
        if (voice == null || engine.setVoice(voice) < 0) {
            if (engine.setLanguage(locale) < 0) return false
        }
        engine.setSpeechRate(prefs.getFloat("speech_rate", 1f))
        return engine.speak(text, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "answer") ==
            android.speech.tts.TextToSpeech.SUCCESS
    }

    override fun onDestroy() {
        speech?.stop()
        speech?.shutdown()
        speech = null
        super.onDestroy()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DiagnosticLog.install(this)
        setContentView(R.layout.activity_study)
        supportActionBar?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.BLACK))
        supportActionBar?.title = android.text.SpannableString("WordLearner").apply {
            setSpan(android.text.style.ForegroundColorSpan(android.graphics.Color.parseColor("#888888")), 0, length, 0)
        }
        window.statusBarColor = android.graphics.Color.BLACK
        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = false

        txtWord = findViewById(R.id.txtWord)
        editAnswer = findViewById(R.id.editAnswer)
        // Retry text is selected for replacement, but must not have a colored highlight.
        editAnswer.highlightColor = android.graphics.Color.TRANSPARENT
        btnHelp = findViewById(R.id.btnHelp)
        btnCheck = findViewById(R.id.btnCheck)
        notice = findViewById(R.id.studyNotice)
        val parent = txtWord.parent as android.widget.LinearLayout
        fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()
        fun progressText() = TextView(this).apply {
            setTextColor(android.graphics.Color.LTGRAY)
            textSize = 16f
            gravity = android.view.Gravity.CENTER
            setPadding(0, dp(4), 0, dp(4))
        }
        stageLabel = progressText()
        stageLabel.gravity = android.view.Gravity.CENTER
        stageLabel.textSize = 14f
        parent.addView(stageLabel, parent.indexOfChild(editAnswer), android.widget.LinearLayout.LayoutParams(-1, -2))
        val bar = android.widget.LinearLayout(this)
        segments = List(3) {
            View(this).also { v ->
                bar.addView(v, android.widget.LinearLayout.LayoutParams(0, dp(6), 1f).apply {
                    setMargins(dp(2), dp(4), dp(2), dp(8))
                })
            }
        }
        parent.addView(bar, parent.indexOfChild(editAnswer), android.widget.LinearLayout.LayoutParams(-1, -2))
        editAnswer.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                if (!internalEdit) {
                    if (retryPending) {
                        replacement = s?.subSequence(start, start + count)?.toString() ?: ""
                        retryPending = false
                    }
                    revealed = false
                    paint("#424242")
                }
            }
            override fun afterTextChanged(s: android.text.Editable?) {
                val typed = replacement
                if (typed == null) { if (!internalEdit) persistSession(); return }
                replacement = null
                if (s != null && s.toString() != typed) {
                    internalEdit = true
                    s.replace(0, s.length, typed)
                    editAnswer.setSelection(s.length)
                    internalEdit = false
                }
                if (!internalEdit) persistSession()
            }
        })
        editAnswer.setOnFocusChangeListener { _, focused -> if (focused && retryPending) editAnswer.selectAll() }
        editAnswer.setOnClickListener { if (retryPending) editAnswer.selectAll() }
        val scroll = findViewById<android.widget.ScrollView>(R.id.studyScroll)
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(scroll) { view, insets ->
            val bars = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars() or androidx.core.view.WindowInsetsCompat.Type.displayCutout())
            val ime = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.ime())
            view.setPadding(bars.left, bars.top, bars.right, maxOf(bars.bottom, ime.bottom))
            insets
        }
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        androidx.core.view.ViewCompat.requestApplyInsets(scroll)
        editAnswer.setOnKeyListener { _, keyCode, event ->
            if (keyCode == android.view.KeyEvent.KEYCODE_ENTER || keyCode == android.view.KeyEvent.KEYCODE_NUMPAD_ENTER) {
                if (event.action == android.view.KeyEvent.ACTION_DOWN && event.repeatCount == 0) checkAnswer(allowEmptyHint = true)
                true
            } else if (keyCode == android.view.KeyEvent.KEYCODE_F1 && btnHelp.isEnabled) {
                if (event.action == android.view.KeyEvent.ACTION_DOWN && event.repeatCount == 0) btnHelp.performClick()
                true
            } else false
        }
        editAnswer.setOnEditorActionListener { _, action, event ->
            if (event != null && (event.keyCode == android.view.KeyEvent.KEYCODE_ENTER || event.keyCode == android.view.KeyEvent.KEYCODE_NUMPAD_ENTER)) {
                if (event.action == android.view.KeyEvent.ACTION_DOWN && event.repeatCount == 0) checkAnswer(allowEmptyHint = true)
                true
            } else if (action == android.view.inputmethod.EditorInfo.IME_ACTION_DONE) {
                checkAnswer()
                true
            } else false
        }

        manager = com.example.wordlearner.utils.FileManager(this)
        folder = intent.getIntExtra("folder", -1)
        listName = intent.getStringExtra("listName") ?: ""
        val all = manager.loadWords(folder, listName)
        val restored = savedInstanceState ?: restoreSession()
        stage = restored?.getInt("stage", 1) ?: 1
        val savedStreaks = restored?.getBundle("streaks")
        savedStreaks?.keySet()?.forEach { key -> key.toIntOrNull()?.let { streaks[it] = savedStreaks.getInt(key) } }
        completed = restored?.getBoolean("completed") ?: false
        if (completed) { sessionPrefs.edit().remove("active").commit(); finish(); return }
        rowIndices = restored?.getIntegerArrayList("rows") ?: all.indices.filter { all[it].learning }.shuffled()
        rowIndices = rowIndices.filter { it in all.indices }
        words = rowIndices.map { all[it] }
        currentIndex = (restored?.getInt("index") ?: 0).coerceIn(0, maxOf(0, words.lastIndex))
        // Получаем направление
        direction = intent.getStringExtra("direction") ?: "eng_to_rus"

        DiagnosticLog.write(this, "INFO", "Study list=$listName folder=$folder restored=${restored != null} stage=$stage index=$currentIndex words=${words.size} direction=$direction")
        if (words.isEmpty()) {
            sessionPrefs.edit().remove("active").commit()
            message("Нет слов для изучения")
            btnCheck.isEnabled = false
            btnHelp.isEnabled = false
            return
        }

        if (intent.getBooleanExtra("speech", false)) {
            val selectedEngine = getSharedPreferences("wordlearner_settings", MODE_PRIVATE).getString("tts_engine", "")
            speech = android.speech.tts.TextToSpeech(this, { status ->
                runOnUiThread {
                    if (!isDestroyed && status == android.speech.tts.TextToSpeech.SUCCESS) {
                        speechReady = true
                        speech?.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) {}
                            override fun onDone(utteranceId: String?) { runOnUiThread { if (finishAfterSpeech && !isDestroyed) finish() } }
                            override fun onError(utteranceId: String?) { runOnUiThread { if (finishAfterSpeech && !isDestroyed) finish() } }
                        })
                        val pending = pendingSpeech
                        pendingSpeech = null
                        if (pending != null && !speakAnswer(pending) && finishAfterSpeech) finish()
                    } else if (finishAfterSpeech && !isDestroyed) finish()
                    if (status != android.speech.tts.TextToSpeech.SUCCESS) {
                        speech?.shutdown()
                        speech = null
                    }
                }
            }, selectedEngine?.takeIf { it.isNotEmpty() })
        }
        showWord()

        if (restored != null) {
            mistakes = restored.getInt("mistakes")
            revealed = restored.getBoolean("revealed")
            retryPending = restored.getBoolean("retryPending", revealed)
            replaceAnswer(restored.getString("answer") ?: "")
            paint(if (revealed) "#E6C84F" else if (retryPending) "#872B2B" else "#424242")
            if (retryPending) editAnswer.selectAll()
            else if (restored.containsKey("selectionStart")) {
                val length = editAnswer.length()
                editAnswer.setSelection(restored.getInt("selectionStart").coerceIn(0, length), restored.getInt("selectionEnd").coerceIn(0, length))
            }
            message(restored.getString("notice") ?: "")
        }
        btnHelp.setOnClickListener {
            if (!completed && !finishAfterSpeech) {
                DiagnosticLog.write(this, "INFO", "Hint stage=$stage row=${rowIndices[currentIndex]}")
                resetStreak()
                manager.recordAttempt(folder, listName, rowIndices[currentIndex], false)
                mistakes = maxOf(2, mistakes)
                message("Подсказка. Введите перевод самостоятельно")
                reveal()
                persistSession()
            }
        }

        btnCheck.setOnClickListener {
            checkAnswer()
        }
        editAnswer.requestFocus()
        updateKeyboard()
        readyToSave = true
        persistSession()
    }

    private fun showWord() {
        // Показываем слово на исходном языке
        val displayWord = if (direction == "eng_to_rus") {
            words[currentIndex].english
        } else {
            words[currentIndex].russian
        }
        txtWord.text = displayWord
        updateProgress()
        supportActionBar?.subtitle = null
        replaceAnswer("")
        editAnswer.requestFocus()
        mistakes = 0
        retryPending = false
        revealed = false
        paint("#424242")
    }

    private fun checkAnswer(allowEmptyHint: Boolean = false) {
        if (completed || finishAfterSpeech || isFinishing || words.isEmpty()) return
        if (revealed) {
            message("Введите перевод самостоятельно")
            editAnswer.selectAll()
            return
        }
        val answer = editAnswer.text.toString().trim()
        if (answer.isEmpty()) {
            if (allowEmptyHint) btnHelp.performClick()
            else message("Введите перевод")
            return
        }
        val correct = correctAnswer()
        if (answer.equals(correct, ignoreCase = true)) {
            val row = rowIndices[currentIndex]
            val clean = mistakes == 0
            val streak = if (stage == 2) {
                (if (clean) (streaks[row] ?: 0) + 1 else 0).also { streaks[row] = it }
            } else 0
            DiagnosticLog.write(this, "INFO", "Correct stage=$stage row=$row word=${words[currentIndex].english} mistakes=$mistakes streak=$streak")
            manager.recordAttempt(folder, listName, row, true, clean && (stage == 1 || streak >= 3))
            message(if (stage == 2) "✓ Верно! $streak/3" else "✓ Верно!")
            val hasNext = if (currentIndex < words.lastIndex) {
                currentIndex++
                true
            } else nextRound()
            finishAfterSpeech = !hasNext && speech != null
            if (!speakAnswer(correct)) finishAfterSpeech = false
            if (hasNext) {
                showWord()
            } else {
                completed = true
                DiagnosticLog.write(this, "INFO", "Study completed list=$listName")
                message("Обучение завершено")
                btnCheck.isEnabled = false
                btnHelp.isEnabled = false
                editAnswer.isEnabled = false
                if (finishAfterSpeech) editAnswer.postDelayed({ if (!isDestroyed && !isFinishing) finish() }, 10000)
                else editAnswer.postDelayed({ if (!isDestroyed && !isFinishing) finish() }, 1200)
            }
        } else {
            DiagnosticLog.write(this, "INFO", "Incorrect stage=$stage row=${rowIndices[currentIndex]} word=${words[currentIndex].english} mistakes=${mistakes + 1}")
            resetStreak()
            manager.recordAttempt(folder, listName, rowIndices[currentIndex], false)
            mistakes++
            if (mistakes == 1) {
                retryPending = true
                editAnswer.selectAll()
                paint("#872B2B")
                message("✗ Неверно. Попробуйте ещё раз")
            } else {
                message("✗ Неверно. Запомните правильный перевод")
                reveal()
            }
            editAnswer.requestFocus()
        }
        persistSession()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        persistSession()
        outState.putInt("selectionStart", editAnswer.selectionStart)
        outState.putInt("selectionEnd", editAnswer.selectionEnd)
        outState.putInt("stage", stage)
        outState.putBoolean("completed", completed)
        outState.putBundle("streaks", Bundle().apply {
            streaks.forEach { (row, count) -> putInt(row.toString(), count) }
        })
        outState.putIntegerArrayList("rows", ArrayList(rowIndices))
        outState.putInt("index", currentIndex)
        outState.putInt("mistakes", mistakes)
        outState.putBoolean("revealed", revealed)
        outState.putBoolean("retryPending", retryPending)
        outState.putString("answer", editAnswer.text.toString())
        outState.putString("notice", notice.text.toString())
        super.onSaveInstanceState(outState)
    }

    private fun updateKeyboard() {
        val config = resources.configuration
        val physical = config.keyboard == android.content.res.Configuration.KEYBOARD_QWERTY &&
            config.hardKeyboardHidden != android.content.res.Configuration.HARDKEYBOARDHIDDEN_YES
        findViewById<View>(R.id.studyButtons).visibility = if (physical) View.GONE else View.VISIBLE
        editAnswer.showSoftInputOnFocus = !physical
        editAnswer.requestFocus()
        editAnswer.post {
            val controller = androidx.core.view.WindowCompat.getInsetsController(window, editAnswer)
            if (physical) controller.hide(androidx.core.view.WindowInsetsCompat.Type.ime())
            else controller.show(androidx.core.view.WindowInsetsCompat.Type.ime())
        }
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        updateKeyboard()
    }
}
