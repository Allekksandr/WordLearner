package com.example.wordlearner

import android.os.Bundle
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

    private fun resetStreak() {
        if (stage == 2) streaks[rowIndices[currentIndex]] = 0
    }

    private fun nextRound(): Boolean {
        val all = manager.loadWords(folder, listName)
        rowIndices = all.indices.filter { all[it].learning }.shuffled()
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
                val typed = replacement ?: return
                replacement = null
                if (s != null && s.toString() != typed) {
                    internalEdit = true
                    s.replace(0, s.length, typed)
                    editAnswer.setSelection(s.length)
                    internalEdit = false
                }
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
            if (keyCode == android.view.KeyEvent.KEYCODE_F1 && btnHelp.isEnabled) {
                if (event.action == android.view.KeyEvent.ACTION_DOWN && event.repeatCount == 0) btnHelp.performClick()
                true
            } else false
        }
        editAnswer.setOnEditorActionListener { _, action, event ->
            if (event != null && (event.keyCode == android.view.KeyEvent.KEYCODE_ENTER || event.keyCode == android.view.KeyEvent.KEYCODE_NUMPAD_ENTER)) {
                if (event.action == android.view.KeyEvent.ACTION_DOWN && event.repeatCount == 0) checkAnswer()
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
        stage = savedInstanceState?.getInt("stage", 1) ?: 1
        val savedStreaks = savedInstanceState?.getBundle("streaks")
        savedStreaks?.keySet()?.forEach { key -> key.toIntOrNull()?.let { streaks[it] = savedStreaks.getInt(key) } }
        completed = savedInstanceState?.getBoolean("completed") ?: false
        if (completed) { finish(); return }
        rowIndices = savedInstanceState?.getIntegerArrayList("rows") ?: all.indices.filter { all[it].learning }.shuffled()
        rowIndices = rowIndices.filter { it in all.indices }
        words = rowIndices.map { all[it] }
        currentIndex = (savedInstanceState?.getInt("index") ?: 0).coerceIn(0, maxOf(0, words.lastIndex))
        // Получаем направление
        direction = intent.getStringExtra("direction") ?: "eng_to_rus"

        if (words.isEmpty()) {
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

        if (savedInstanceState != null) {
            mistakes = savedInstanceState.getInt("mistakes")
            revealed = savedInstanceState.getBoolean("revealed")
            retryPending = savedInstanceState.getBoolean("retryPending", revealed)
            replaceAnswer(savedInstanceState.getString("answer") ?: "")
            paint(if (revealed) "#E6C84F" else if (retryPending) "#872B2B" else "#424242")
            if (retryPending) editAnswer.selectAll()
            message(savedInstanceState.getString("notice") ?: "")
        }
        btnHelp.setOnClickListener {
            if (!completed && !finishAfterSpeech) {
                resetStreak()
                manager.recordAttempt(folder, listName, rowIndices[currentIndex], false)
                mistakes = maxOf(2, mistakes)
                message("Подсказка. Введите перевод самостоятельно")
                reveal()
            }
        }

        btnCheck.setOnClickListener {
            checkAnswer()
        }
        editAnswer.requestFocus()
        updateKeyboard()
    }

    private fun showWord() {
        // Показываем слово на исходном языке
        val displayWord = if (direction == "eng_to_rus") {
            words[currentIndex].english
        } else {
            words[currentIndex].russian
        }
        txtWord.text = displayWord
        supportActionBar?.subtitle = if (stage == 1) "Этап 1 · ${currentIndex + 1}/${words.size}" else "Этап 2 · ${streaks[rowIndices[currentIndex]] ?: 0}/3"
        replaceAnswer("")
        editAnswer.requestFocus()
        mistakes = 0
        retryPending = false
        revealed = false
        paint("#424242")
    }

    private fun checkAnswer() {
        if (completed || finishAfterSpeech || isFinishing || words.isEmpty()) return
        if (revealed) {
            message("Введите перевод самостоятельно")
            editAnswer.selectAll()
            return
        }
        val answer = editAnswer.text.toString().trim()
        if (answer.isEmpty()) { message("Введите перевод"); return }
        val correct = correctAnswer()
        if (answer.equals(correct, ignoreCase = true)) {
            val row = rowIndices[currentIndex]
            val clean = mistakes == 0
            val streak = if (stage == 2) {
                (if (clean) (streaks[row] ?: 0) + 1 else 0).also { streaks[row] = it }
            } else 0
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
                message("Обучение завершено")
                btnCheck.isEnabled = false
                btnHelp.isEnabled = false
                editAnswer.isEnabled = false
                if (finishAfterSpeech) editAnswer.postDelayed({ if (!isDestroyed && !isFinishing) finish() }, 10000)
                else editAnswer.postDelayed({ if (!isDestroyed && !isFinishing) finish() }, 1200)
            }
        } else {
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
    }

    override fun onSaveInstanceState(outState: Bundle) {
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
