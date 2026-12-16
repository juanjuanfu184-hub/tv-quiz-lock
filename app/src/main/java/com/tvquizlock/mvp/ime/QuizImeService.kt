package com.tvquizlock.mvp.ime

import android.inputmethodservice.InputMethodService
import android.view.View
import android.widget.TextView

class QuizImeService : InputMethodService() {
    override fun onCreateInputView(): View {
        return TextView(this).apply {
            text = "电视答题锁输入法（答题弹出用，不用打字）"
            textSize = 20f
            setPadding(48, 48, 48, 48)
        }
    }
}
