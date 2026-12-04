package com.insightaautility.app

import android.animation.ValueAnimator
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import androidx.appcompat.app.AppCompatActivity

/** Animated startup splash: wordmark reveal + pulsing halo, then hands off to MainActivity. */
class SplashActivity : AppCompatActivity() {

    private var finished = false
    private var handoffScheduled = false
    private var breathing: ValueAnimator? = null
    private lateinit var glow: View
    private lateinit var logo: View
    private lateinit var progress: View

    private val handoff = Runnable { openMain() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)

        glow = findViewById(R.id.splash_glow)
        logo = findViewById(R.id.splash_wordmark)
        progress = findViewById(R.id.splash_progress)

        // Respect "remove animations" accessibility setting; skip a full replay on recreation.
        if (!ValueAnimator.areAnimatorsEnabled() || savedInstanceState != null) {
            openMain(); return
        }

        logo.scaleX = 0.82f; logo.scaleY = 0.82f; logo.translationY = 24f
        logo.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f)
            .setStartDelay(120).setDuration(650).setInterpolator(OvershootInterpolator(1.4f)).start()

        glow.scaleX = 0.4f; glow.scaleY = 0.4f
        glow.animate().alpha(1f).scaleX(1f).scaleY(1f)
            .setDuration(900).setInterpolator(DecelerateInterpolator()).withEndAction {
                // Gentle breathing pulse while we wait.
                breathing = ValueAnimator.ofFloat(1f, 1.12f).apply {
                    duration = 900
                    repeatMode = ValueAnimator.REVERSE
                    repeatCount = ValueAnimator.INFINITE
                    addUpdateListener {
                        val s = it.animatedValue as Float
                        glow.scaleX = s; glow.scaleY = s
                        glow.alpha = 1.6f - s * 0.6f
                    }
                    start()
                }
            }.start()

        progress.animate().alpha(1f).setStartDelay(550).setDuration(400).start()

        handoffScheduled = true
        logo.postDelayed(handoff, SPLASH_MS)
    }

    override fun onResume() {
        super.onResume()
        // The hand-off is cancelled while the user is away; resume it shortly after returning.
        if (!finished && !handoffScheduled && !isFinishing) {
            handoffScheduled = true
            logo.postDelayed(handoff, RESUME_HANDOFF_MS)
        }
    }

    override fun onStop() {
        if (!finished) {
            logo.removeCallbacks(handoff)
            handoffScheduled = false
            breathing?.cancel()
            breathing = null
        }
        super.onStop()
    }

    override fun onDestroy() {
        breathing?.cancel()
        breathing = null
        logo.removeCallbacks(handoff)
        super.onDestroy()
    }

    private fun openMain() {
        if (finished) return
        finished = true
        startActivity(Intent(this, MainActivity::class.java))
        if (Build.VERSION.SDK_INT >= 34) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, android.R.anim.fade_in, android.R.anim.fade_out)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
        }
        finish()
    }

    private companion object {
        const val SPLASH_MS = 1700L
        const val RESUME_HANDOFF_MS = 600L
    }
}
