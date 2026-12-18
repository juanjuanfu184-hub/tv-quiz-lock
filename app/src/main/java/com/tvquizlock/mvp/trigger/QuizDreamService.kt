package com.tvquizlock.mvp.trigger
import android.service.dreams.DreamService
class QuizDreamService : DreamService() {
    private lateinit var trigger: QuizTrigger
    override fun onAttachedToWindow() { super.onAttachedToWindow(); trigger = QuizTrigger(this, "dream").also { it.start() } }
    override fun onDetachedFromWindow() { if (::trigger.isInitialized) trigger.stop(); super.onDetachedFromWindow() }
}
