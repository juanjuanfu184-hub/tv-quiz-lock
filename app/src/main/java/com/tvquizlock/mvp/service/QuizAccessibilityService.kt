package com.tvquizlock.mvp.service

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.media.AudioManager
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent

/**
 * Accessibility service. Two jobs, both active ONLY while the lock is on
 * (flag set by QuizLockActivity / TimerService via SharedPreferences):
 *  1. Swallow BACK so the child cannot back out of the lock screen.
 *  2. Send KEYCODE_MEDIA_PAUSE so the video underneath actually pauses
 *     instead of playing muted behind the overlay.
 * Config: res/xml/accessibility_service_config.xml. The service does
 * nothing when the lock is off — it must not interfere with normal viewing.
 */
class QuizAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile var lockActive: Boolean = false
    }

    fun requestPause() {
        val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PAUSE))
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) { /* monitoring only */ }
    override fun onInterrupt() {}

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (!lockActive) return false
        if (event.keyCode == KeyEvent.KEYCODE_BACK) return true // swallow
        return super.onKeyEvent(event)
    }
}
