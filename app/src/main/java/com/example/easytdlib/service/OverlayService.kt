package com.example.easytdlib.service

import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.os.Build
import android.os.IBinder
import android.view.*
import android.widget.*
import com.example.easytdlib.R

/**
 * OverlayService — displays a floating card over the incoming call screen.
 * Shows Telegram info: name, @username, bio, phone number, profile photo.
 * Each field has a copy button.
 */
class OverlayService : Service() {

    companion object {
        const val ACTION_SHOW = "com.example.easytdlib.ACTION_SHOW"
        const val ACTION_HIDE = "com.example.easytdlib.ACTION_HIDE"
        const val EXTRA_RECORD_ID  = "extra_record_id"
        const val EXTRA_PHONE      = "extra_phone"
        const val EXTRA_FOUND      = "extra_found"
        const val EXTRA_FIRST_NAME = "extra_first_name"
        const val EXTRA_LAST_NAME  = "extra_last_name"
        const val EXTRA_USERNAME   = "extra_username"
        const val EXTRA_BIO        = "extra_bio"
        const val EXTRA_PHOTO_PATH = "extra_photo_path"
        const val EXTRA_USER_ID    = "extra_user_id"
    }

    private var overlayView: View? = null
    private lateinit var windowManager: WindowManager

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_SHOW -> {
                removeOverlay()
                val phone     = intent.getStringExtra(EXTRA_PHONE)      ?: ""
                val found     = intent.getBooleanExtra(EXTRA_FOUND,     false)
                val firstName = intent.getStringExtra(EXTRA_FIRST_NAME) ?: ""
                val lastName  = intent.getStringExtra(EXTRA_LAST_NAME)  ?: ""
                val username  = intent.getStringExtra(EXTRA_USERNAME)   ?: ""
                val bio       = intent.getStringExtra(EXTRA_BIO)        ?: ""
                val photoPath = intent.getStringExtra(EXTRA_PHOTO_PATH) ?: ""
                showOverlay(phone, found, firstName, lastName, username, bio, photoPath)
            }
            ACTION_HIDE -> removeOverlay()
        }
        return START_NOT_STICKY
    }

    private fun showOverlay(
        phone: String, found: Boolean,
        firstName: String, lastName: String,
        username: String, bio: String, photoPath: String
    ) {
        val ctx = this

        // Root card
        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 40, 48, 40)
            setBackgroundResource(R.drawable.bg_overlay_card)
        }

        // Drag handle
        val handle = View(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(80, 8).also {
                it.gravity = Gravity.CENTER_HORIZONTAL
                it.bottomMargin = 20
            }
            setBackgroundResource(R.drawable.bg_drag_handle)
        }
        card.addView(handle)

        // Header row: photo + name/username
        val header = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        // Profile photo
        val photoSize = 80
        val photoView = ImageView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(photoSize, photoSize).also {
                it.marginEnd = 24
            }
            scaleType = ImageView.ScaleType.CENTER_CROP
            setBackgroundResource(R.drawable.bg_circle_photo)
        }
        if (photoPath.isNotEmpty()) {
            try {
                val bmp = BitmapFactory.decodeFile(photoPath)
                if (bmp != null) photoView.setImageBitmap(bmp)
                else photoView.setImageResource(android.R.drawable.ic_menu_myplaces)
            } catch (_: Exception) {
                photoView.setImageResource(android.R.drawable.ic_menu_myplaces)
            }
        } else {
            photoView.setImageResource(android.R.drawable.ic_menu_myplaces)
        }
        header.addView(photoView)

        // Name + username column
        val nameCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val displayName = if (found) "$firstName $lastName".trim().ifEmpty { phone } else "Не найден"
        val nameText = TextView(ctx).apply {
            text = displayName
            textSize = 17f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.WHITE)
        }
        nameCol.addView(nameText)

        if (username.isNotEmpty()) {
            val usernameText = TextView(ctx).apply {
                text = "@$username"
                textSize = 13f
                setTextColor(Color.parseColor("#82B4E0"))
            }
            nameCol.addView(usernameText)
        }
        header.addView(nameCol)

        // Close button
        val closeBtn = TextView(ctx).apply {
            text = "✕"
            textSize = 18f
            setTextColor(Color.parseColor("#AAAAAA"))
            setPadding(16, 8, 8, 8)
            setOnClickListener { removeOverlay() }
        }
        header.addView(closeBtn)
        card.addView(header)

        // Divider
        card.addView(makeDivider(ctx))

        // Info rows
        card.addView(makeInfoRow(ctx, "📞 Телефон", phone))
        if (found) {
            if (username.isNotEmpty())
                card.addView(makeInfoRow(ctx, "💬 Username", "@$username"))
            if (bio.isNotEmpty())
                card.addView(makeInfoRow(ctx, "📝 Bio", bio))
        } else {
            val notFound = TextView(ctx).apply {
                text = "В Telegram не найден"
                textSize = 13f
                setTextColor(Color.parseColor("#FFAA55"))
                setPadding(0, 16, 0, 0)
            }
            card.addView(notFound)
        }

        // Source badge
        val badge = TextView(ctx).apply {
            text = if (found) "✅ Telegram" else "❌ Нет в Telegram"
            textSize = 11f
            setTextColor(if (found) Color.parseColor("#4CD964") else Color.parseColor("#FFAA55"))
            setPadding(0, 20, 0, 0)
        }
        card.addView(badge)

        // Window layout params
        val type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = 160
        }

        // Make card draggable
        var initialY = 0
        var initialTouchY = 0f
        card.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialY = params.y
                    initialTouchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.y = initialY + (event.rawY - initialTouchY).toInt()
                    windowManager.updateViewLayout(card, params)
                    true
                }
                else -> false
            }
        }

        overlayView = card
        try {
            windowManager.addView(card, params)
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(ctx, "Нет разрешения на наложение (Overlay)", Toast.LENGTH_LONG).show()
        }
    }

    private fun makeDivider(ctx: Context): View = View(ctx).apply {
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 1
        ).also { it.topMargin = 20; it.bottomMargin = 16 }
        setBackgroundColor(Color.parseColor("#334466"))
    }

    private fun makeInfoRow(ctx: Context, label: String, value: String): LinearLayout {
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 14 }
            layoutParams = lp

            // Label + value column
            val col = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val labelView = TextView(ctx).apply {
                text = label
                textSize = 11f
                setTextColor(Color.parseColor("#7799BB"))
            }
            val valueView = TextView(ctx).apply {
                text = value
                textSize = 14f
                setTextColor(Color.WHITE)
            }
            col.addView(labelView)
            col.addView(valueView)
            addView(col)

            // Copy button
            val copyBtn = TextView(ctx).apply {
                text = "⧉"
                textSize = 18f
                setTextColor(Color.parseColor("#5599DD"))
                setPadding(20, 8, 8, 8)
                setOnClickListener {
                    val clip = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
                    clip.setPrimaryClip(ClipData.newPlainText(label, value))
                    Toast.makeText(ctx, "Скопировано: $value", Toast.LENGTH_SHORT).show()
                }
            }
            addView(copyBtn)
        }
    }

    private fun removeOverlay() {
        overlayView?.let {
            try { windowManager.removeView(it) } catch (_: Exception) {}
        }
        overlayView = null
    }

    override fun onDestroy() {
        removeOverlay()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
