package com.pureplay.player

import android.content.Context
import android.view.GestureDetector
import android.view.MotionEvent
import androidx.media3.ui.PlayerView
import kotlin.math.abs

/** Observe even touches consumed by the transport controls. Retain their accessibility actions. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class GesturePlayerView(context: Context, private val swipe: (Boolean) -> Unit) : PlayerView(context) {
    private val gesture = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent) = true

        override fun onDoubleTap(e: MotionEvent): Boolean {
            val p = player ?: return false
            if (!p.isCurrentMediaItemSeekable) return false
            val diff = if (e.x < width / 2) -10_000 else 10_000
            p.seekTo((p.currentPosition + diff).coerceAtLeast(0))
            return true
        }

        override fun onFling(e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
            if (e1 == null || abs(velocityY) <= abs(velocityX) || abs(e2.y - e1.y) < 48 * resources.displayMetrics.density)
                return false
            swipe(velocityY < 0)
            return true
        }
    })
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        gesture.onTouchEvent(event)
        return super.dispatchTouchEvent(event)
    }
}
