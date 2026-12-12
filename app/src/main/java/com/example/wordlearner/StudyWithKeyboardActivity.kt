package com.example.wordlearner

import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.wordlearner.models.Word

class StudyWithKeyboardActivity : AppCompatActivity() {

    private lateinit var txtWord: TextView
    private lateinit var editAnswer: EditText
    private lateinit var txtHint: TextView

    private var words = listOf<Word>()
    private var currentIndex = 0
    private var attemptCount = 0
    private var isCorrect = false
    private var isShowingAnswer = false
    private var direction = "eng_to_rus"

    private var speech: android.speech.tts.TextToSpeech? = null
    private var speechReady = false

    private fun speakCurrent() {
        if (!speechReady || currentIndex !in words.indices) return
        val english = direction == "eng_to_rus"
        val engine = speech ?: return
        val locale = if (english) java.util.Locale.US else java.util.Locale("ru", "RU")
        if (engine.setLanguage(locale) >= 0) engine.speak(
            if (english) words[currentIndex].english else words[currentIndex].russian,
            android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "word_$currentIndex")
    }

    override fun onDestroy() {
        speech?.stop()
        speech?.shutdown()
        speech = null
        super.onDestroy()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_study_keyboard)

        txtWord = findViewById(R.id.txtWord)
        editAnswer = findViewById(R.id.editAnswer)
        txtHint = findViewById(R.id.txtHint)

        // Загружаем слова
        val wordStrings = intent.getStringArrayListExtra("words") ?: arrayListOf()
        words = wordStrings.map {
            val parts = it.split("|")
            Word(parts[0], parts[1])
        }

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
                        speakCurrent()
                    }
                }
            }
        }
        showWord()

        // Обработка нажатия Enter
        editAnswer.setOnKeyListener { _, keyCode, event ->
            if (event.action == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_ENTER) {
                handleEnterPress()
                true
            } else {
                false
            }
        }
    }

    private fun showWord() {
        val displayWord = if (direction == "eng_to_rus") {
            words[currentIndex].english
        } else {
            words[currentIndex].russian
        }
        txtWord.text = displayWord
        speakCurrent()
        editAnswer.text.clear()
        txtHint.text = ""
        txtHint.visibility = View.GONE
        attemptCount = 0
        isCorrect = false
        isShowingAnswer = false
        editAnswer.isEnabled = true
        editAnswer.setBackgroundColor(resources.getColor(android.R.color.white, null))
    }

    private fun getCorrectAnswer(): String {
        return if (direction == "eng_to_rus") {
            words[currentIndex].russian
        } else {
            words[currentIndex].english
        }
    }

    private fun handleEnterPress() {
        if (isShowingAnswer) {
            // После показа правильного ответа, переходим к следующему слову
            if (currentIndex < words.size - 1) {
                currentIndex++
                showWord()
            } else {
                Toast.makeText(this, "🎉 Все слова изучены!", Toast.LENGTH_LONG).show()
                finish()
            }
            return
        }

        val userAnswer = editAnswer.text.toString().trim()
        val correctAnswer = getCorrectAnswer()

        if (userAnswer.equals(correctAnswer, ignoreCase = true)) {
            // Правильно с первого раза
            Toast.makeText(this, "✅ Отлично!", Toast.LENGTH_SHORT).show()
            if (currentIndex < words.size - 1) {
                currentIndex++
                showWord()
            } else {
                Toast.makeText(this, "🎉 Все слова изучены!", Toast.LENGTH_LONG).show()
                finish()
            }
        } else {
            attemptCount++
            if (attemptCount == 1) {
                // Первая ошибка - даем шанс
                Toast.makeText(this, "❌ Попробуй еще раз", Toast.LENGTH_SHORT).show()
                editAnswer.text.clear()
                editAnswer.setBackgroundColor(resources.getColor(android.R.color.holo_red_light, null))
            } else if (attemptCount == 2) {
                // Вторая ошибка - показываем правильный ответ
                txtHint.text = "Правильный ответ: $correctAnswer"
                txtHint.visibility = View.VISIBLE
                isShowingAnswer = true
                editAnswer.isEnabled = false
                Toast.makeText(this, "📖 Запомни правильный ответ", Toast.LENGTH_SHORT).show()
            }
        }
    }
}