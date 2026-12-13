package com.tvquizlock.mvp.ui

import android.os.Bundle
import android.view.KeyEvent
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.tvquizlock.mvp.R
import com.tvquizlock.mvp.data.Question
import com.tvquizlock.mvp.data.QuizRepository
import com.tvquizlock.mvp.monitor.ForegroundAppMonitor
import com.tvquizlock.mvp.service.QuizAccessibilityService
import com.tvquizlock.mvp.service.TimerService

/**
 * Full-screen lock / quiz screen (singleTask, noHistory).
 * Flow: timer hits 0 -> TimerService/Overlay shows this -> video underneath
 * is muted + paused via QuizAccessibilityService -> child answers with
 * D-pad + OK -> correct: unlock, timer restarts -> wrong: show explanation,
 * then a *different* question on the same knowledge point; 2 wrong in a
 * row -> drop one difficulty level. There is no skip and no exit button.
 *
 * Week 1 — TODO 已补齐：题干/4 个选项绑定到 2x2 网格；D-pad 按网格
 * 坐标移动焦点（上/下换行、左/右换列，边缘停住不环绕）；OK 提交判题。
 */
class QuizLockActivity : AppCompatActivity() {

    private lateinit var repo: QuizRepository
    private var currentQuestion: Question? = null
    private var currentDifficulty = 2
    private var consecutiveWrong = 0
    private var focusIndex = 0
    private lateinit var optionButtons: List<Button>
    private lateinit var stemView: TextView
    private lateinit var explanationView: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_quiz_lock)
        QuizAccessibilityService.lockActive = true
        repo = QuizRepository(this)
        stemView = findViewById(R.id.tv_stem)
        explanationView = findViewById(R.id.tv_explanation)
        optionButtons = listOf(
            findViewById(R.id.opt_0),
            findViewById(R.id.opt_1),
            findViewById(R.id.opt_2),
            findViewById(R.id.opt_3)
        )
        optionButtons.forEachIndexed { index, btn ->
            btn.setOnClickListener { focusIndex = index; submitAnswer(index) }
        }
        showNextQuestion()
    }

    override fun onDestroy() {
        QuizAccessibilityService.lockActive = false
        super.onDestroy()
    }

    private fun prefs() = getSharedPreferences("quiz", MODE_PRIVATE)

    /** Subjects the parent selected (set), falling back to the legacy single-subject pref. */
    private fun selectedSubjects(): List<String> {
        val set = prefs().getStringSet("subjects", null)
        if (!set.isNullOrEmpty()) return set.sorted()
        val single = prefs().getString("subject", "math") ?: "math"
        return listOf(single)
    }

    private fun loadPool(): List<Question> {
        val city = prefs().getString("city", "beijing") ?: "beijing"
        val grade = prefs().getInt("grade", 3)
        val out = mutableListOf<Question>()
        for (subject in selectedSubjects()) out += repo.load(city, grade, subject)
        return out
    }

    private fun showNextQuestion(preserveExplanation: Boolean = false) {
        val pool = loadPool()
        if (pool.isEmpty()) {
            // No question bank installed: say so instead of crashing or
            // silently letting the child through. Parent must fix install.
            currentQuestion = null
            stemView.text = "题库未找到，请让家长检查安装（城市/年级/科目是否已选）"
            optionButtons.forEach { it.text = "—"; it.isEnabled = false }
            if (!preserveExplanation) explanationView.text = ""
            return
        }
        val candidates = pool
            .filter { it.difficulty <= currentDifficulty }
            .ifEmpty { pool }
            .filter { it.id != currentQuestion?.id }
            .ifEmpty { pool }
        val q = candidates.random()
        currentQuestion = q
        stemView.text = q.stem
        val labels = listOf("A", "B", "C", "D")
        q.options.forEachIndexed { i, text ->
            optionButtons[i].text = "${labels[i]}. $text"
            optionButtons[i].isEnabled = true
        }
        if (!preserveExplanation) explanationView.text = ""
        focusIndex = 0
        optionButtons[0].requestFocus()
    }

    /**
     * 2x2 grid layout:  0 1
     *                   2 3
     * UP/DOWN move a row (index ∓/± 2), LEFT/RIGHT move a column (∓/± 1).
     * At an edge the focus stays put — it does NOT wrap around, so a child
     * can predict where the focus is by feel. (The old code did
     * (focus+1)%4 on every direction key, which is wrong on a grid.)
     */
    private fun moveFocus(keyCode: Int) {
        focusIndex = when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> if (focusIndex >= 2) focusIndex - 2 else focusIndex
            KeyEvent.KEYCODE_DPAD_DOWN -> if (focusIndex < 2) focusIndex + 2 else focusIndex
            KeyEvent.KEYCODE_DPAD_LEFT -> if (focusIndex % 2 == 1) focusIndex - 1 else focusIndex
            KeyEvent.KEYCODE_DPAD_RIGHT -> if (focusIndex % 2 == 0) focusIndex + 1 else focusIndex
            else -> focusIndex
        }
        optionButtons[focusIndex].requestFocus()
    }

    /** D-pad navigation; OK submits the focused option. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        return when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                moveFocus(keyCode); true
            }
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_DPAD_CENTER -> { submitAnswer(focusIndex); true }
            KeyEvent.KEYCODE_BACK -> true // swallow BACK: no escape from the lock
            else -> super.onKeyDown(keyCode, event)
        }
    }

    private fun submitAnswer(index: Int) {
        val q = currentQuestion ?: return
        recordAnswered(index == q.answerIndex)
        if (index == q.answerIndex) {
            consecutiveWrong = 0
            prefs().edit().putBoolean("locked", false).apply()
            ForegroundAppMonitor.stopLoop()
            TimerService.restartInterval(this)
            finish()
        } else {
            consecutiveWrong++
            explanationView.text = "答错了：${q.explanation}"
            if (consecutiveWrong >= 2) {
                currentDifficulty = maxOf(1, currentDifficulty - 1)
                consecutiveWrong = 0
                explanationView.append("\n（已降低一档难度）")
            }
            // Next question: same knowledge point, different question.
            val similar = repo.loadSimilar(q)
                .filter { it.difficulty <= currentDifficulty }
                .ifEmpty { repo.loadSimilar(q) }
            val next = similar.randomOrNull()
            if (next != null) {
                currentQuestion = next
                stemView.text = next.stem
                val labels = listOf("A", "B", "C", "D")
                next.options.forEachIndexed { i, text ->
                    optionButtons[i].text = "${labels[i]}. $text"
                }
                focusIndex = 0
                optionButtons[0].requestFocus()
            } else {
                showNextQuestion(preserveExplanation = true)
            }
        }
    }

    private fun recordAnswered(correct: Boolean) {
        val today = todayKey()
        val p = prefs()
        val answeredKey = "answered_$today"
        val correctKey = "correct_$today"
        p.edit()
            .putInt(answeredKey, p.getInt(answeredKey, 0) + 1)
            .putInt(correctKey, p.getInt(correctKey, 0) + if (correct) 1 else 0)
            .apply()
    }

    private fun todayKey(): String {
        val cal = java.util.Calendar.getInstance()
        return "%04d-%02d-%02d".format(
            cal.get(java.util.Calendar.YEAR),
            cal.get(java.util.Calendar.MONTH) + 1,
            cal.get(java.util.Calendar.DAY_OF_MONTH)
        )
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() { /* intentionally empty: BACK cannot exit the lock */ }
}
