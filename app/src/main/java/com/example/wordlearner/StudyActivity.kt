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
        setContentView(R.layout.activity_study)

        txtWord = findViewById(R.id.txtWord)
        editAnswer = findViewById(R.id.editAnswer)
        btnHelp = findViewById(R.id.btnHelp)
        btnCheck = findViewById(R.id.btnCheck)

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
                        speakCurrent()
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
                isHelpUsed = true
            } else {
                Toast.makeText(this, "Подсказка уже использована", Toast.LENGTH_SHORT).show()
            }
        }

        btnCheck.setOnClickListener {
            checkAnswer()
        }
    }

    private fun showWord() {
        // Показываем слово на исходном языке
        val displayWord = if (direction == "eng_to_rus") {
            words[currentIndex].english
        } else {
            words[currentIndex].russian
        }
        txtWord.text = displayWord
        speakCurrent()
        editAnswer.text.clear()
        isHelpUsed = false
        editAnswer.setBackgroundColor(resources.getColor(android.R.color.white, null))
    }

    private fun checkAnswer() {
        val userAnswer = editAnswer.text.toString().trim()
        val correctAnswer = if (direction == "eng_to_rus") {
            words[currentIndex].russian
        } else {
            words[currentIndex].english
        }

        if (userAnswer.equals(correctAnswer, ignoreCase = true)) {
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
            finish()
        }
    }
}