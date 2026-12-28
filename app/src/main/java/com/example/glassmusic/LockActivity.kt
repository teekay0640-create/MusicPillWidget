package com.example.glassmusic

import android.app.Activity
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.drawable.ColorDrawable
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.*
import android.view.*
import android.widget.*

class LockActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private var controller: MediaController? = null
    private var compact = false
    private var dragging = false
    private var downY = 0f
    private var shown = ""
    private var wasPlaying: Boolean? = null
    private var tint = Colors.DEFAULT

    private lateinit var bg: ImageView
    private lateinit var card: LinearLayout
    private lateinit var header: LinearLayout
    private lateinit var art: ImageView
    private lateinit var title: TextView
    private lateinit var artist: TextView
    private lateinit var seek: SeekBar
    private lateinit var elapsed: TextView
    private lateinit var remaining: TextView
    private lateinit var play: ImageButton

    private val tick = object : Runnable {
        override fun run() {
            update()
            handler.postDelayed(this, 500)
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) setShowWhenLocked(true)
        else window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)

        bg = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setColorFilter(0x88000000.toInt(), PorterDuff.Mode.SRC_ATOP)
        }
        art = ImageView(this).apply {
            setOnClickListener {
                compact = !compact
                applyMode()
            }
        }
        title = label(22f, Color.WHITE)
        artist = label(17f, 0xBBFFFFFF.toInt())
        val names = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(10), dp(14), 0)
            addView(title)
            addView(artist)
        }
        header = LinearLayout(this).apply {
            addView(art)
            addView(names)
        }
        seek = SeekBar(this).apply {
            max = 1000
            progressDrawable.setTint(Color.WHITE)
            thumb.setTint(Color.WHITE)
            setPadding(dp(12), dp(16), dp(12), dp(8))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, p: Int, fromUser: Boolean) {}
                override fun onStartTrackingTouch(s: SeekBar) { dragging = true }
                override fun onStopTrackingTouch(s: SeekBar) {
                    dragging = false
                    val d = controller?.metadata
                        ?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
                    if (d > 0) controller?.transportControls?.seekTo(d * s.progress / 1000)
                }
            })
        }
        elapsed = label(13f, 0x99FFFFFF.toInt())
        remaining = label(13f, 0x99FFFFFF.toInt()).apply { gravity = Gravity.END }
        val times = LinearLayout(this).apply {
            setPadding(dp(12), 0, dp(12), 0)
            addView(elapsed, LinearLayout.LayoutParams(0, -2, 1f))
            addView(remaining, LinearLayout.LayoutParams(0, -2, 1f))
        }
        play = button(R.drawable.ic_play) {
            val c = controller ?: return@button
            if (c.playbackState?.state == PlaybackState.STATE_PLAYING)
                c.transportControls.pause()
            else c.transportControls.play()
        }
        val buttons = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            val size = LinearLayout.LayoutParams(dp(72), dp(64))
            addView(button(R.drawable.ic_prev) {
                controller?.transportControls?.skipToPrevious()
            }, size)
            addView(play, size)
            addView(button(R.drawable.ic_next) {
                controller?.transportControls?.skipToNext()
            }, size)
        }
        card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(16), dp(12), dp(16))
            addView(header)
            addView(seek, LinearLayout.LayoutParams(-1, -2))
            addView(times)
            addView(buttons)
        }
        val root = FrameLayout(this).apply {
            addView(bg, FrameLayout.LayoutParams(-1, -1))
            addView(card)
        }
        setContentView(root)
        bg.scaleX = 1.6f
        bg.scaleY = 1.6f
        listOf("translationX" to 0.12f, "translationY" to 0.08f).forEachIndexed { i, (p, f) ->
            val d = resources.displayMetrics.widthPixels * f
            android.animation.ObjectAnimator.ofFloat(bg, p, -d, d).apply {
                duration = 9000L + i * 4000L
                repeatCount = -1
                repeatMode = android.animation.ValueAnimator.REVERSE
                start()
            }
        }
        applyMode()
    }

    private fun label(size: Float, color: Int) = TextView(this).apply {
        textSize = size
        setTextColor(color)
        maxLines = 1
        ellipsize = android.text.TextUtils.TruncateAt.END
    }

    private fun button(icon: Int, click: () -> Unit) = ImageButton(this).apply {
        setImageResource(icon)
        background = ColorDrawable(Color.TRANSPARENT)
        scaleType = ImageView.ScaleType.FIT_CENTER
        setPadding(dp(16), dp(16), dp(16), dp(16))
        setOnClickListener { click() }
    }

    private fun applyMode() {
        val m = resources.displayMetrics
        val width = minOf(m.widthPixels - dp(32), dp(520))
        val big = minOf(width - dp(24), m.heightPixels / 2)
        val size = if (compact) dp(72) else big

        header.orientation =
            if (compact) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        header.gravity =
            if (compact) Gravity.CENTER_VERTICAL else Gravity.CENTER_HORIZONTAL
        art.layoutParams = LinearLayout.LayoutParams(size, size)
        card.layoutParams = FrameLayout.LayoutParams(width, -2,
            if (compact) Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            else Gravity.CENTER).apply { bottomMargin = if (compact) dp(96) else 0 }
        if (compact) card.background = Colors.glass(tint, dp(32).toFloat())
        else card.background = null
        bg.visibility = if (compact) View.GONE else View.VISIBLE
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.action == MotionEvent.ACTION_DOWN) downY = ev.y
        if (ev.action == MotionEvent.ACTION_UP && downY - ev.y > dp(150)) {
            finish()
            return true
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun update() {
        try {
            val list = getSystemService(MediaSessionManager::class.java)
                .getActiveSessions(ComponentName(this, MusicListenerService::class.java))
            controller = list.firstOrNull {
                it.playbackState?.state == PlaybackState.STATE_PLAYING
            } ?: list.firstOrNull { it.packageName == controller?.packageName }
                ?: list.firstOrNull()
        } catch (_: SecurityException) { }

        val meta = controller?.metadata
        val state = controller?.playbackState
        val name = meta?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: "Nothing playing"
        val cover: Bitmap? = meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_ART)
        title.text = name
        artist.text = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: ""

        val key = name + (cover != null)
        if (key != shown) {
            tint = Colors.from(cover)
            bg.setColorFilter(Colors.alpha(tint, 150), PorterDuff.Mode.SRC_ATOP)
            if (compact) card.background = Colors.glass(tint, dp(32).toFloat())
        }
        if (key != shown) {
            shown = key
            if (cover != null) {
                art.setImageBitmap(cover)
                bg.setImageBitmap(Bitmap.createScaledBitmap(cover, 24, 24, true))
            } else {
                art.setImageResource(R.drawable.app_logo)
                bg.setImageDrawable(ColorDrawable(Color.BLACK))
            }
        }

        val playing = state?.state == PlaybackState.STATE_PLAYING
        if (playing != wasPlaying) {
            wasPlaying = playing
            val scale = if (playing) 1f else 0.85f
            art.animate().scaleX(scale).scaleY(scale).setDuration(350)
                .setInterpolator(android.view.animation.OvershootInterpolator()).start()
        }
        play.setImageResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play)

        val duration = meta?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        var pos = state?.position ?: 0L
        if (state != null && playing) {
            val passed = SystemClock.elapsedRealtime() - state.lastPositionUpdateTime
            pos += (passed * state.playbackSpeed).toLong()
        }
        pos = pos.coerceIn(0L, maxOf(duration, 0L))
        if (!dragging && duration > 0) seek.progress = (pos * 1000 / duration).toInt()
        elapsed.text = time(pos)
        remaining.text = "-" + time(maxOf(duration - pos, 0L))
    }

    private fun time(ms: Long) =
        "${ms / 60000}:${(ms / 1000 % 60).toString().padStart(2, '0')}"

    override fun onResume() {
        super.onResume()
        handler.post(tick)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(tick)
    }
}
