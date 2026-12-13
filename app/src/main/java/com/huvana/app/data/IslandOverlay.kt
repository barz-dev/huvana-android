package com.huvana.app.data

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.huvana.app.R

/**
 * Floating "Island Huvana": a compact pill pinned at the top of the screen
 * while murottal plays and the app is in the background. Tap to expand and
 * show the current ayah, like a mini dynamic island.
 */
object IslandOverlay {

    private var rootView: LinearLayout? = null
    private var titleView: TextView? = null
    private var verseView: TextView? = null
    private var playButton: ImageView? = null
    private var windowParams: WindowManager.LayoutParams? = null

    var onTogglePlay: (() -> Unit)? = null
    var onExpandChanged: ((Boolean) -> Unit)? = null

    fun canDraw(context: Context): Boolean =
        Settings.canDrawOverlays(context)

    fun isAttached(): Boolean = rootView != null

    @SuppressLint("ClickableViewAccessibility")
    fun show(context: Context, title: String, isPlaying: Boolean) {
        val appContext = context.applicationContext
        val wm = appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager

        if (rootView == null) {
            val pill = buildPill(appContext)
            rootView = pill
            windowParams = buildParams(appContext).also { params ->
                attachDragHandler(pill, params, wm)
                wm.addView(pill, params)
            }
        }
        titleView?.text = title
        setPlayingInternal(isPlaying)
    }

    fun setPlaying(isPlaying: Boolean) {
        setPlayingInternal(isPlaying)
    }

    fun setVerse(text: String?) {
        verseView?.let { view ->
            view.text = text.orEmpty()
            view.visibility = if (text.isNullOrBlank() || view.tag != "expanded") View.GONE else View.VISIBLE
        }
    }

    fun setExpanded(expanded: Boolean) {
        val view = verseView ?: return
        view.tag = if (expanded) "expanded" else "collapsed"
        view.visibility = if (expanded && view.text.isNotBlank()) View.VISIBLE else View.GONE
        onExpandChanged?.invoke(expanded)
    }

    fun isExpanded(): Boolean = verseView?.tag == "expanded"

    fun hide(context: Context) {
        val view = rootView ?: return
        val wm = context.applicationContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        runCatching { wm.removeView(view) }
        rootView = null
        windowParams = null
        titleView = null
        verseView = null
        playButton = null
    }

    private fun setPlayingInternal(isPlaying: Boolean) {
        playButton?.setImageResource(if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play)
    }

    private fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()

    private fun buildParams(context: Context): WindowManager.LayoutParams {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(context, 38)
        }
    }

    private fun buildPill(context: Context): LinearLayout {
        val accent = 0xFFE3A455.toInt()
        val ink = 0xFF1F150A.toInt()

        val pillBg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(context, 30).toFloat()
            setColor(accent)
            setStroke(dp(context, 2), 0xFF1F150A.toInt())
        }

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = pillBg
            setPadding(dp(context, 14), dp(context, 8), dp(context, 10), dp(context, 8))
        }

        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val dot = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(context, 8), dp(context, 8)).apply {
                marginEnd = dp(context, 8)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(ink)
            }
        }
        row.addView(dot)

        val title = TextView(context).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setTextColor(ink)
            textSize = 13f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.MARQUEE
            isSelected = true
        }
        titleView = title
        row.addView(title)

        val play = ImageView(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(context, 26), dp(context, 26)).apply {
                marginStart = dp(context, 6)
                marginEnd = dp(context, 4)
            }
            setColorFilter(ink)
            setImageResource(R.drawable.ic_pause)
            contentDescription = "Putar atau jeda"
            setOnClickListener { onTogglePlay?.invoke() }
        }
        playButton = play
        row.addView(play)

        val close = ImageView(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(context, 26), dp(context, 26)).apply {
                marginStart = dp(context, 4)
            }
            setColorFilter(ink)
            setImageResource(R.drawable.ic_close)
            contentDescription = "Tutup island"
            setOnClickListener { view ->
                val anchor = view.context.applicationContext
                hide(anchor)
            }
        }
        row.addView(close)

        root.addView(row)

        val verse = TextView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                dp(context, 280),
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(context, 8)
            }
            gravity = Gravity.CENTER
            setTextColor(ink)
            textSize = 18f
            typeface = ResourcesCompat.getFont(context, R.font.amiri)
            maxLines = 6
            visibility = View.GONE
            tag = "collapsed"
        }
        verseView = verse
        root.addView(verse)

        return root
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachDragHandler(
        pill: LinearLayout,
        params: WindowManager.LayoutParams,
        wm: WindowManager
    ) {
        var downY = 0f
        var startY = 0
        var moved = false
        pill.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downY = event.rawY
                    startY = params.y
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dy = (event.rawY - downY).toInt()
                    if (Math.abs(dy) > dp(view.context, 6)) moved = true
                    if (moved) {
                        params.y = (startY + dy).coerceAtLeast(dp(view.context, 8))
                        runCatching { wm.updateViewLayout(view, params) }
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    // Baru dianggap ketukan kalau tidak sempat menyeret pill.
                    if (!moved) {
                        view.performClick()
                    }
                    true
                }
                else -> false
            }
        }
        pill.setOnClickListener {
            setExpanded(!isExpanded())
        }
    }
}
