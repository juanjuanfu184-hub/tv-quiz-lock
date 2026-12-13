package com.tvquizlock.mvp.data

import android.content.Context
import org.json.JSONArray
import java.io.IOException

/**
 * Loads the bundled question bank from assets/question-bank/<city>/grade<grade>/<subject>.json
 * (copied at build time from question-bank/ in this repo).
 * Missing file -> empty list, never a crash. MVP v0.1 has no server; the
 * parent phone only selects city/grade/subject, the TV reads local JSON.
 */
class QuizRepository(private val context: Context) {

    fun load(city: String, grade: Int, subject: String): List<Question> {
        val path = "question-bank/$city/grade$grade/$subject.json"
        val text = try {
            context.assets.open(path).bufferedReader().use { it.readText() }
        } catch (e: IOException) {
            return emptyList()
        }
        return parse(text, city, grade, subject)
    }

    fun loadRandom(city: String, grade: Int, subject: String, count: Int): List<Question> =
        load(city, grade, subject).shuffled().take(count)

    /** Same knowledge point, different question — used after a wrong answer. */
    fun loadSimilar(q: Question): List<Question> =
        load(q.city, q.grade, q.subject).filter { it.knowledgePoint == q.knowledgePoint && it.id != q.id }

    private fun parse(text: String, city: String, grade: Int, subject: String): List<Question> {
        val out = mutableListOf<Question>()
        val arr = JSONArray(text)
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val options = mutableListOf<String>()
            val opts = o.getJSONArray("options")
            for (j in 0 until opts.length()) options += opts.getString(j)
            if (options.size != 4) continue // malformed entry: skip, don't crash the lock screen
            out += Question(
                id = o.optString("id"),
                city = o.optString("city", city),
                grade = o.optInt("grade", grade),
                subject = o.optString("subject", subject),
                knowledgePoint = o.optString("knowledgePoint"),
                stem = o.optString("stem"),
                options = options,
                answerIndex = o.optInt("answerIndex", 0).coerceIn(0, 3),
                explanation = o.optString("explanation"),
                difficulty = o.optInt("difficulty", 1).coerceIn(1, 3)
            )
        }
        return out
    }
}
