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
    private var isHelpUsed = false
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
        if (engine.setLanguage(locale) < 0) return false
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

        txtWord = findViewById(R.id.txtWord)
        editAnswer = findViewById(R.id.editAnswer)
        btnHelp = findViewById(R.id.btnHelp)
        btnCheck = findViewById(R.id.btnCheck)
        val scroll = findViewById<android.widget.ScrollView>(R.id.studyScroll)
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(scroll) { view, insets ->
            val bars = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars() or androidx.core.view.WindowInsetsCompat.Type.displayCutout())
            val ime = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.ime())
            view.setPadding(bars.left, bars.top, bars.right, maxOf(bars.bottom, ime.bottom))
            insets
        }
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        androidx.core.view.ViewCompat.requestApplyInsets(scroll)
        editAnswer.setOnEditorActionListener { _, action, event ->
            if (event != null && (event.keyCode == android.view.KeyEvent.KEYCODE_ENTER || event.keyCode == android.view.KeyEvent.KEYCODE_NUMPAD_ENTER)) {
                if (event.action == android.view.KeyEvent.ACTION_DOWN && event.repeatCount == 0) checkAnswer()
                true
            } else if (action == android.view.inputmethod.EditorInfo.IME_ACTION_DONE) {
                checkAnswer()
                true
            } else false
        }

        // Загружаем слова
        val wordStrings = intent.getStringArrayListExtra("words") ?: arrayListOf()
        words = wordStrings.map {
            val parts = it.split("|")
            Word(parts[0], parts[1])
        }

        // Получаем направление
        direction = intent.getStringExtra("direction") ?: "eng_to_rus"

        if (words.isEmpty()) {
            Toast.makeText(this, "Нет слов для изучения", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        if (intent.getBooleanExtra("speech", false)) {
            speech = android.speech.tts.TextToSpeech(this) { status ->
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
            }
        }
        showWord()

        btnHelp.setOnClickListener {
            if (!isHelpUsed) {
                // Вставляем правильный перевод в зависимости от направления
                val correctAnswer = if (direction == "eng_to_rus") {
                    words[currentIndex].russian
                } else {
                    words[currentIndex].english
                }
                editAnswer.setText(correctAnswer)
                speakAnswer(correctAnswer)
                isHelpUsed = true
            } else {
                Toast.makeText(this, "Подсказка уже использована", Toast.LENGTH_SHORT).show()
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
        editAnswer.text.clear()
        editAnswer.requestFocus()
        isHelpUsed = false
        editAnswer.setBackgroundColor(resources.getColor(android.R.color.white, null))
    }

    private fun checkAnswer() {
        if (finishAfterSpeech || isFinishing) return
        val userAnswer = editAnswer.text.toString().trim()
        val correctAnswer = if (direction == "eng_to_rus") {
            words[currentIndex].russian
        } else {
            words[currentIndex].english
        }

        val correct = userAnswer.equals(correctAnswer, ignoreCase = true)
        finishAfterSpeech = correct && currentIndex == words.lastIndex && speech != null
        val speaking = speakAnswer(userAnswer)
        if (!speaking) finishAfterSpeech = false
        if (correct) {
            Toast.makeText(this, "✅ Правильно!", Toast.LENGTH_SHORT).show()
            nextWord()
        } else {
            Toast.makeText(this, "❌ Неправильно. Попробуй еще раз", Toast.LENGTH_SHORT).show()
            editAnswer.setBackgroundColor(resources.getColor(android.R.color.holo_red_light, null))
        }
    }

    private fun nextWord() {
        if (currentIndex < words.size - 1) {
            currentIndex++
            showWord()
        } else {
            Toast.makeText(this, "🎉 Поздравляю! Все слова изучены!", Toast.LENGTH_LONG).show()
            if (finishAfterSpeech) {
                btnCheck.isEnabled = false
                btnHelp.isEnabled = false
                editAnswer.isEnabled = false
                editAnswer.postDelayed({ if (!isDestroyed && !isFinishing) finish() }, 10000)
            } else finish()
        }
    }

    private fun updateKeyboard() {
        val config = resources.configuration
        val physical = config.keyboard == android.content.res.Configuration.KEYBOARD_QWERTY &&
            config.hardKeyboardHidden != android.content.res.Configuration.HARDKEYBOARDHIDDEN_YES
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
