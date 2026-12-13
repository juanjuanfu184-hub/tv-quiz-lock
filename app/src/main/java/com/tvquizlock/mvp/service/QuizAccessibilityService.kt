package com.tvquizlock.mvp.service

import android.accessibilityservice.AccessibilityService
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent

/**
 * Accessibility service. Two jobs, both active ONLY while the lock is on
 * (flag set by QuizLockActivity / TimerService via SharedPreferences):
 *  1. Swallow BACK so the child cannot back out of the lock screen.
 *  2. Inject KEYCODE_MEDIA_PAUSE into the video app underneath, so the
 *     video actually pauses instead of playing muted behind the overlay.
 * Config: res/xml/accessibility_service_config.xml. The service does
 * nothing when the lock is off — it must not interfere with normal viewing.
 */
class QuizAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile var lockActive: Boolean = false
        fun requestPause(service: QuizAccessibilityService) {
            // dispatchKeyEvent is the supported injection path; some vendor
            // players ignore it — overlay + mute is the fallback, see
            // OverlayLockService. Do not use shell/input commands here.
            service.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE))
            service.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PAUSE))
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) { /* monitoring only */ }
    override fun onInterrupt() {}

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (!lockActive) return false
        if (event.keyCode == KeyEvent.KEYCODE_BACK) return true // swallow
        return super.onKeyEvent(event)
    }
}
