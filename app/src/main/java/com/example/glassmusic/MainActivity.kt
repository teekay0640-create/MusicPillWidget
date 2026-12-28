package com.example.glassmusic

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(60, 60, 60, 60)
        }
        fun add(label: String, open: () -> Intent) {
            layout.addView(Button(this).apply {
                text = label
                setOnClickListener { startActivity(open()) }
            })
        }
        add("1. Allow notification access") {
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        }
        add("2. Allow display over other apps") {
            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName"))
        }
        add("Preview lock screen player") {
            Intent(this, LockActivity::class.java)
        }
        setContentView(layout)
    }
}
