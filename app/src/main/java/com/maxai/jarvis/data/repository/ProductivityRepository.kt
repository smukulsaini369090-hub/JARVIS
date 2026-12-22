package com.maxai.jarvis.data.repository

import android.content.Context
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import com.maxai.jarvis.data.db.NoteDao
import com.maxai.jarvis.data.model.Note
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ProductivityRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val noteDao: NoteDao
) {

    // --- 1. Math Solver (Institutional Grade Recursive Descent) ---
    fun solveMath(expression: String): String {
        return try {
            val clean = expression.lowercase()
                .replace("plus", "+")
                .replace("minus", "-")
                .replace("times", "*")
                .replace("multiplied by", "*")
                .replace("divided by", "/")
                .replace("percent of", "* 0.01 *")
                .replace("%", "* 0.01")
                .replace(" ", "")

            val result = MathEvaluator(clean).parse()
            val formatted = if (result % 1.0 == 0.0) result.toInt().toString() else "%.2f".format(result)
            "Sir, the result is $formatted"
        } catch (e: Exception) {
            Timber.e(e, "Math Eval Error: $expression")
            "Sir, I couldn't calculate that. Please try a simpler expression."
        }
    }

    private class MathEvaluator(val str: String) {
        var pos = -1
        var ch = 0

        fun nextChar() {
            ch = if (++pos < str.length) str[pos].code else -1
        }

        fun eat(charToEat: Int): Boolean {
            while (ch == ' '.code) nextChar()
            if (ch == charToEat) {
                nextChar()
                return true
            }
            return false
        }

        fun parse(): Double {
            nextChar()
            val x = parseExpression()
            require(pos >= str.length) { "Unexpected character: '${ch.toChar()}'" }
            return x
        }

        fun parseExpression(): Double {
            var x = parseTerm()
            while (true) {
                if (eat('+'.code)) x += parseTerm()
                else if (eat('-'.code)) x -= parseTerm()
                else return x
            }
        }

        fun parseTerm(): Double {
            var x = parseFactor()
            while (true) {
                if (eat('*'.code)) x *= parseFactor()
                else if (eat('/'.code)) x /= parseFactor()
                else return x
            }
        }

        fun parseFactor(): Double {
            if (eat('+'.code)) return parseFactor()
            if (eat('-'.code)) return -parseFactor()

            var x: Double
            val startPos = pos
            if (eat('('.code)) {
                x = parseExpression()
                eat(')'.code)
            } else if (ch >= '0'.code && ch <= '9'.code || ch == '.'.code) {
                while (ch >= '0'.code && ch <= '9'.code || ch == '.'.code) nextChar()
                x = str.substring(startPos, pos).toDouble()
            } else {
                require(false) { "Unexpected character: '${ch.toChar()}'" }
                x = 0.0
            }
            return x
        }
    }

    // --- 2. ML Kit Translator (with Auto Language ID) ---
    suspend fun translate(text: String, targetLangCode: String): String {
        return withContext(Dispatchers.IO) {
            try {
                // 1. Identify Language
                val languageIdentifier = LanguageIdentification.getClient()
                val sourceLang = languageIdentifier.identifyLanguage(text).await()
                
                if (sourceLang == "und") {
                    return@withContext "Sir, I couldn't identify the language to translate."
                }

                Timber.d("Detected source language: $sourceLang")

                // 2. Perform Translation
                val options = TranslatorOptions.Builder()
                    .setSourceLanguage(TranslateLanguage.fromLanguageTag(sourceLang) ?: TranslateLanguage.ENGLISH)
                    .setTargetLanguage(targetLangCode)
                    .build()
                val translator = Translation.getClient(options)
                
                val conditions = DownloadConditions.Builder()
                    .requireWifi()
                    .build()
                
                translator.downloadModelIfNeeded(conditions).await()
                val result = translator.translate(text).await()
                translator.close()
                result
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                Timber.e(e, "Translation Error")
                "Translation failed. Please check your internet for the first-time model download."
            }
        }
    }

    // --- 3. Notes Manager ---
    suspend fun saveNote(content: String) {
        noteDao.insertNote(Note(content = content))
    }

    suspend fun getRecentNotesSummary(): String {
        val notes = noteDao.getAllNotes().first()
        return if (notes.isEmpty()) {
            "Sir, you have no saved notes."
        } else {
            val summary = notes.take(5).joinToString(". ") { it.content }
            "Sir, here are your recent notes: $summary"
        }
    }
}
