package com.tvquizlock.mvp.trigger
import android.service.notification.NotificationListenerService
class QuizNotificationListener : NotificationListenerService() {
    private lateinit var trigger: QuizTrigger
    override fun onListenerConnected() { super.onListenerConnected(); trigger = QuizTrigger(this, "notification").also { it.start() } }
    override fun onListenerDisconnected() { if (::trigger.isInitialized) trigger.stop(); super.onListenerDisconnected() }
}
