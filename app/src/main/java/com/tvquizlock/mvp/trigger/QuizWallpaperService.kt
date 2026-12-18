package com.tvquizlock.mvp.trigger
import android.service.wallpaper.WallpaperService
class QuizWallpaperService : WallpaperService() {
    override fun onCreateEngine(): Engine = QuizEngine()
    inner class QuizEngine : Engine() {
        private val trigger = QuizTrigger(this@QuizWallpaperService, "wallpaper")
        override fun onCreate(surfaceHolder: android.view.SurfaceHolder) { super.onCreate(surfaceHolder); trigger.start() }
        override fun onDestroy() { trigger.stop(); super.onDestroy() }
    }
}
