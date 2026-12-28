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
    private var idleSince = 0L
    private val anims = mutableListOf<android.animation.ObjectAnimator>()
    private lateinit var shuffle: ImageButton
    private lateinit var repeat: ImageButton
    private lateinit var volume: SeekBar
    private var shown = ""
    private var wasPlaying: Boolean? = null
    private var tint = Colors.DEFAULT
    private lateinit var backdrop: FrameLayout
    private lateinit var clock: LinearLayout
    private lateinit var glows: List<View>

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
            scaleType = ImageView.ScaleType.CENTER_CROP
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(v: View, o: android.graphics.Outline) {
                    o.setRoundRect(0, 0, v.width, v.height, v.width * 0.08f)
                }
            }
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
        shuffle = button(R.drawable.ic_shuffle) {}
        repeat = button(R.drawable.ic_repeat) {}
        val buttons = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            val size = LinearLayout.LayoutParams(dp(64), dp(64))
            val side = LinearLayout.LayoutParams(dp(48), dp(56))
            addView(shuffle, side)
            addView(button(R.drawable.ic_prev) {
                controller?.transportControls?.skipToPrevious()
            }, size)
            addView(play, size)
            addView(button(R.drawable.ic_next) {
                controller?.transportControls?.skipToNext()
            }, size)
            addView(repeat, side)
        }
        names.setOnClickListener { openPlayer() }
        enableSwipe()
        volume = SeekBar(this).apply {
            progressDrawable.setTint(Color.WHITE)
            thumb.setTint(Color.WHITE)
            setPadding(dp(40), dp(10), dp(40), dp(10))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, p: Int, fromUser: Boolean) {
                    if (fromUser) controller?.setVolumeTo(p, 0)
                }
                override fun onStartTrackingTouch(s: SeekBar) {}
                override fun onStopTrackingTouch(s: SeekBar) {}
            })
        }
        card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(16), dp(12), dp(16))
            addView(header)
            addView(seek, LinearLayout.LayoutParams(-1, -2))
            addView(times)
            addView(buttons)
            addView(volume, LinearLayout.LayoutParams(-1, -2))
        }
        val root = FrameLayout(this).apply {
            addView(bg, FrameLayout.LayoutParams(-1, -1))
            addView(card)
        }
        setContentView(root)
        val m = resources.displayMetrics
        backdrop = FrameLayout(this)
        root.removeView(bg)
        root.addView(backdrop, 0, FrameLayout.LayoutParams(-1, -1))
        val d = (maxOf(m.widthPixels, m.heightPixels) * 0.9f).toInt()
        glows = listOf(Gravity.TOP or Gravity.START, Gravity.BOTTOM or Gravity.END).mapIndexed { i, g ->
            View(this).also { v ->
                v.setLayerType(View.LAYER_TYPE_HARDWARE, null)
                backdrop.addView(v, FrameLayout.LayoutParams(d, d, g))
                val move = if (i == 0) m.widthPixels * 0.35f else -m.widthPixels * 0.35f
                listOf("translationX" to move, "translationY" to move).forEachIndexed { j, (p, to) ->
                    android.animation.ObjectAnimator.ofFloat(v, p, 0f, to).apply {
                        duration = 7000L + j * 3000L + i * 1000L
                        repeatCount = -1
                        repeatMode = android.animation.ValueAnimator.REVERSE
                        start()
                        anims.add(this)
                    }
                }
            }
        }
        clock = makeClock()
        root.addView(clock, FrameLayout.LayoutParams(-2, -2,
            Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = dp(88) })
        applyMode()
    }

    private fun makeClock() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        listOf("EEEE, MMMM d", "h:mm").forEach { format ->
            addView(TextClock(context).apply {
                format12Hour = format
                format24Hour = format.replace("h:", "H:")
                gravity = Gravity.CENTER
            })
        }
    }

    // Plain and large on the full screen, tinted tile when shrunk
    private fun styleClock() {
        val wall = Colors.wallpaper(this)
        val date = clock.getChildAt(0) as TextClock
        val time = clock.getChildAt(1) as TextClock
        date.textSize = if (compact) 26f else 30f
        time.textSize = if (compact) 96f else 128f
        val ink = if (compact) Colors.ink(wall) else Color.WHITE
        date.setTextColor(ink)
        time.setTextColor(ink)
        clock.background = if (compact) Colors.tile(wall, dp(32).toFloat()) else null
        clock.setPadding(dp(36), dp(14), dp(36), dp(10))
        (clock.layoutParams as FrameLayout.LayoutParams).topMargin = dp(if (compact) 88 else 48)
        clock.requestLayout()
    }

    // Three colors from different parts of the cover
    private fun paint(cover: Bitmap?) {
        val colors = if (cover == null) IntArray(3) { Colors.DEFAULT } else {
            val w = cover.width
            val h = cover.height / 2
            intArrayOf(
                Colors.from(Bitmap.createBitmap(cover, 0, 0, w, h)),
                Colors.from(Bitmap.createBitmap(cover, 0, h, w / 2, h)),
                Colors.from(Bitmap.createBitmap(cover, w / 2, h, w / 2, h)))
        }
        tint = Colors.from(cover)
        val next = android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, colors)
        val old = backdrop.background
        backdrop.background = if (old == null) next else
            android.graphics.drawable.TransitionDrawable(arrayOf(
                (old as? android.graphics.drawable.TransitionDrawable)?.getDrawable(1) ?: old,
                next)).apply { startTransition(800) }
        glows.forEachIndexed { i, v ->
            v.background = android.graphics.drawable.GradientDrawable().apply {
                gradientType = android.graphics.drawable.GradientDrawable.RADIAL_GRADIENT
                gradientRadius = v.layoutParams.width / 2f
                colors.let { setColors(intArrayOf(it[2 - i * 2], Colors.alpha(it[2 - i * 2], 0))) }
            }
        }
        if (compact) card.background = Colors.glass(tint, dp(32).toFloat())
    }

    private fun label(size: Float, color: Int) = TextView(this).apply {
        textSize = size
        setTextColor(color)
        maxLines = 1
        isSingleLine = true
        ellipsize = android.text.TextUtils.TruncateAt.MARQUEE
        marqueeRepeatLimit = -1
        isHorizontalFadingEdgeEnabled = true
        isSelected = true
    }

    private fun button(icon: Int, click: () -> Unit) = ImageButton(this).apply {
        setImageResource(icon)
        background = ColorDrawable(Color.TRANSPARENT)
        scaleType = ImageView.ScaleType.FIT_CENTER
        setPadding(dp(16), dp(16), dp(16), dp(16))
        setOnClickListener { click() }
    }

    private fun applyMode() {
        styleClock()
        card.clipChildren = false
        header.clipChildren = false
        val m = resources.displayMetrics
        val width = minOf(m.widthPixels - dp(32), dp(520))
        val big = minOf(width - dp(24), (m.heightPixels * 0.35f).toInt())
        val size = if (compact) dp(72) else big

        header.orientation =
            if (compact) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        header.gravity =
            if (compact) Gravity.CENTER_VERTICAL else Gravity.CENTER_HORIZONTAL
        art.layoutParams = LinearLayout.LayoutParams(size, size)
        card.layoutParams = FrameLayout.LayoutParams(width, -2,
            if (compact) Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            else Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
            .apply { bottomMargin = dp(if (compact) 96 else 40) }
        if (compact) card.background = Colors.glass(tint, dp(32).toFloat())
        else card.background = null
        backdrop.visibility = if (compact) View.GONE else View.VISIBLE
        title.gravity = if (compact) Gravity.START else Gravity.CENTER
        artist.gravity = title.gravity
        (title.parent as View).layoutParams =
            LinearLayout.LayoutParams(if (compact) 0 else -1, -2, if (compact) 1f else 0f)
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
        if (title.text.toString() != name) title.text = name
        val by = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: ""
        if (artist.text.toString() != by) artist.text = by

        val key = name + (cover != null)
        if (key != shown) paint(cover)
        if (key != shown) {
            shown = key
            if (cover != null) {
                art.setImageBitmap(cover)
            } else {
                art.setImageResource(R.drawable.app_logo)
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
        anims.forEach { if (playing) it.resume() else it.pause() }
        custom(shuffle, "shuffle", state)
        custom(repeat, "repeat", state)
        controller?.playbackInfo?.let {
            volume.max = it.maxVolume
            volume.progress = it.currentVolume
        }
        val now = SystemClock.elapsedRealtime()
        if (playing) idleSince = 0L
        else if (idleSince == 0L) idleSince = now
        else if (now - idleSince > 180_000) finish()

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

    // Shown only when the music app offers the action
    private fun custom(view: View, word: String, state: PlaybackState?) {
        val a = state?.customActions?.firstOrNull {
            "${it.action} ${it.name}".contains(word, true)
        }
        view.visibility = if (a == null) View.INVISIBLE else View.VISIBLE
        if (a == null) return
        view.contentDescription = a.name
        view.setOnClickListener {
            controller?.transportControls?.sendCustomAction(a.action, a.extras)
        }
    }

    // Drag the cover left for next, right for previous; a clean tap still shrinks
    private fun enableSwipe() {
        val slop = android.view.ViewConfiguration.get(this).scaledTouchSlop
        var start = 0f
        var moved = false
        art.setOnTouchListener { v, e ->
            val dx = e.rawX - start
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { start = e.rawX; moved = false }
                MotionEvent.ACTION_MOVE -> {
                    if (kotlin.math.abs(dx) > slop) moved = true
                    if (moved) v.translationX = dx
                }
                MotionEvent.ACTION_UP -> when {
                    !moved -> v.performClick()
                    kotlin.math.abs(dx) > v.width * 0.25f -> slide(dx < 0)
                    else -> settle()
                }
                MotionEvent.ACTION_CANCEL -> settle()
            }
            true
        }
    }

    private fun settle() {
        art.animate().translationX(0f).alpha(1f).setDuration(260)
            .setInterpolator(android.view.animation.DecelerateInterpolator()).start()
    }

    private fun slide(next: Boolean) {
        val away = art.width * if (next) -1.2f else 1.2f
        art.animate().translationX(away).alpha(0f).setDuration(180)
            .setInterpolator(android.view.animation.AccelerateInterpolator())
            .withEndAction {
                if (next) controller?.transportControls?.skipToNext()
                else controller?.transportControls?.skipToPrevious()
                handler.postDelayed({
                    update()
                    art.translationX = -away
                    settle()
                }, 250)
            }.start()
    }

    private fun openPlayer() {
        val open = controller?.sessionActivity ?: return
        val go = {
            try { open.send() } catch (_: android.app.PendingIntent.CanceledException) { }
            finish()
        }
        val guard = getSystemService(android.app.KeyguardManager::class.java)
        if (!guard.isKeyguardLocked) go()
        else guard.requestDismissKeyguard(this,
            object : android.app.KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() { go() }
            })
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
