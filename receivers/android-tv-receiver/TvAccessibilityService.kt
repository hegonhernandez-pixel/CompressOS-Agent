package com.compresso.tvreceiver

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.graphics.Path
import android.media.AudioManager
import android.os.Build
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import java.lang.ref.WeakReference

/**
 * Standalone AccessibilityService for Android TV / TV Box receivers.
 * Requires explicit user activation in Android TV Settings > Accessibility.
 */
class TvAccessibilityService : AccessibilityService() {

    companion object {
        private var instanceRef: WeakReference<TvAccessibilityService>? = null

        fun executeCommand(context: Context, command: String): Boolean {
            val service = instanceRef?.get()
            val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

            return when (command) {
                "volume_up" -> {
                    audio.adjustStreamVolume(
                        AudioManager.STREAM_MUSIC,
                        AudioManager.ADJUST_RAISE,
                        AudioManager.FLAG_SHOW_UI
                    )
                    true
                }
                "volume_down" -> {
                    audio.adjustStreamVolume(
                        AudioManager.STREAM_MUSIC,
                        AudioManager.ADJUST_LOWER,
                        AudioManager.FLAG_SHOW_UI
                    )
                    true
                }
                "mute" -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        audio.adjustStreamVolume(
                            AudioManager.STREAM_MUSIC,
                            AudioManager.ADJUST_TOGGLE_MUTE,
                            AudioManager.FLAG_SHOW_UI
                        )
                    }
                    true
                }
                "play" -> dispatchMediaKey(audio, KeyEvent.KEYCODE_MEDIA_PLAY)
                "pause" -> dispatchMediaKey(audio, KeyEvent.KEYCODE_MEDIA_PAUSE)
                "next", "next_playlist" -> {
                    dispatchMediaKey(audio, KeyEvent.KEYCODE_MEDIA_NEXT)
                    service?.performSwipe(up = true)
                    true
                }
                "previous" -> {
                    dispatchMediaKey(audio, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
                    service?.performSwipe(up = false)
                    true
                }
                "browser_back" -> service?.performGlobalAction(GLOBAL_ACTION_BACK) ?: false
                else -> false
            }
        }

        private fun dispatchMediaKey(audio: AudioManager, keyCode: Int): Boolean {
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
            return true
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instanceRef = WeakReference(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        instanceRef?.clear()
        instanceRef = null
        super.onDestroy()
    }

    fun performSwipe(up: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return
        val metrics = resources.displayMetrics
        val x = metrics.widthPixels / 2f
        val startY = if (up) metrics.heightPixels * 0.72f else metrics.heightPixels * 0.28f
        val endY = if (up) metrics.heightPixels * 0.28f else metrics.heightPixels * 0.72f

        val path = Path().apply {
            moveTo(x, startY)
            lineTo(x, endY)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 220L)
        dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }
}
