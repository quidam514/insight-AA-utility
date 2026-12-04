package com.insightaautility.app

import android.annotation.SuppressLint
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.snackbar.Snackbar
import com.insightaautility.app.databinding.ActivityDonationBinding

class DonationActivity : AppCompatActivity() {
    private lateinit var binding: ActivityDonationBinding

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityDonationBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.toolbar.setNavigationOnClickListener {
            setResult(RESULT_CANCELED)
            finish()
        }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val webView = binding.checkout
                if (webView.canGoBack()) {
                    webView.goBack()
                } else {
                    setResult(RESULT_CANCELED)
                    finish()
                }
            }
        })
        val webView = binding.checkout
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)
        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                return completeIfPaid(request.url.toString())
            }

            override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                binding.progress.visibility = android.view.View.VISIBLE
                completeIfPaid(url)
            }

            override fun onPageFinished(view: WebView, url: String) {
                binding.progress.visibility = android.view.View.GONE
                completeIfPaid(url)
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (!request.isForMainFrame) return
                if (completeIfPaid(request.url.toString())) return
                binding.progress.visibility = android.view.View.GONE
                Snackbar.make(
                    binding.root,
                    getString(R.string.donation_error),
                    Snackbar.LENGTH_LONG,
                ).show()
            }
        }
        if (savedInstanceState == null) webView.loadUrl(CHECKOUT_URL)
        else webView.restoreState(savedInstanceState)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        binding.checkout.saveState(outState)
    }

    override fun onDestroy() {
        binding.checkout.destroy()
        super.onDestroy()
    }

    private fun completeIfPaid(url: String): Boolean {
        if (!url.startsWith(SUCCESS_URL)) return false
        setResult(RESULT_OK)
        finish()
        return true
    }

    companion object {
        const val CHECKOUT_URL = "https://buy.stripe.com/4gM14n7WA3dDaVq0yi8AE01"
        private const val SUCCESS_URL = "https://insight-aa-utility.invalid/donation/success"
    }
}
