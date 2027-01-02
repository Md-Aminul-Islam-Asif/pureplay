package com.pureplay.player

import android.content.Context
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.graphics.Color
import android.text.TextUtils
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlin.math.abs

/** Observe even touches consumed by the transport controls. Retain their accessibility actions. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class GesturePlayerView(context: Context, private val swipe: (Boolean) -> Unit) : PlayerView(context) {
    private val density = resources.displayMetrics.density
    private val bar = LinearLayout(context)
    private val title = TextView(context)
    private val zoom = TextView(context)
    private var full = false
    private var multiplePointers = false
    private var scale = 1f

    init {
        controllerShowTimeoutMs = 3500
        setShowBuffering(SHOW_BUFFERING_WHEN_PLAYING)
        val target = (48 * density).toInt()
        val exit = TextView(context).apply {
            text = "⌄"
            textSize = 28f
            gravity = Gravity.CENTER
            contentDescription = "Exit fullscreen"
            setOnClickListener { swipe(false) }
        }
        title.apply {
            textSize = 16f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER_VERTICAL
        }
        zoom.apply {
            textSize = 14f
            gravity = Gravity.CENTER
            setOnClickListener { fill(resizeMode != AspectRatioFrameLayout.RESIZE_MODE_ZOOM) }
        }
        bar.apply {
            visibility = View.GONE
            setPadding((22*density).toInt(),0,(16*density).toInt(),0)
            setBackgroundColor(0x66000000)
            addView(exit,target,target)
            addView(title,LinearLayout.LayoutParams(0,target,1f))
            addView(zoom,(80*density).toInt(),target)
        }
        listOf(exit,title,zoom).forEach { it.setTextColor(Color.WHITE) }
        addView(bar,FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT,target,Gravity.TOP))
        setControllerVisibilityListener(ControllerVisibilityListener { visibility ->
            bar.visibility = if (full) visibility else View.GONE
        })
        fill(false)
    }

    fun display(expanded: Boolean, fullscreen: Boolean, pip: Boolean, name: String) {
        useController = !pip
        title.text = name
        setFullscreenButtonClickListener(if (expanded && !pip) FullscreenButtonClickListener { swipe(it) } else null)
        setFullscreenButtonState(fullscreen)
        val active = fullscreen && !pip
        if (active != full) {
            full = active
            if (!full) fill(false)
            if (!pip) showController()
            bar.visibility = if (full && isControllerFullyVisible) View.VISIBLE else View.GONE
        }
    }

    private fun fill(enabled: Boolean) {
        resizeMode = if (enabled) AspectRatioFrameLayout.RESIZE_MODE_ZOOM else AspectRatioFrameLayout.RESIZE_MODE_FIT
        zoom.text = if (enabled) "Fit" else "Fill"
        zoom.contentDescription = if (enabled) "Fit video" else "Fill screen"
    }

    private val pinch = ScaleGestureDetector(context,object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
            scale = 1f
            return full
        }
        override fun onScale(detector: ScaleGestureDetector): Boolean {
            scale *= detector.scaleFactor
            if (scale > 1.1f) fill(true)
            if (scale < .9f) fill(false)
            return true
        }
    }).apply { isQuickScaleEnabled = false }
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
        if (event.actionMasked == MotionEvent.ACTION_DOWN) multiplePointers = false
        if (event.pointerCount > 1) multiplePointers = true
        if (full) pinch.onTouchEvent(event)
        if (!multiplePointers) gesture.onTouchEvent(event)
        return super.dispatchTouchEvent(event)
    }
}
