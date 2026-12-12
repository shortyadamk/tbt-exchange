package com.example.currency

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.ImageView

class SplashActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private val next = Runnable {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val pad = (40 * resources.displayMetrics.density).toInt()
        setContentView(ImageView(this).apply {
            setImageResource(R.drawable.logo)
            contentDescription = "Tourist by Trade"
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(pad, pad, pad, pad)
        })
    }

    override fun onStart() {
        super.onStart()
        handler.postDelayed(next, 1500)
    }

    override fun onStop() {
        handler.removeCallbacks(next)
        super.onStop()
    }
}
