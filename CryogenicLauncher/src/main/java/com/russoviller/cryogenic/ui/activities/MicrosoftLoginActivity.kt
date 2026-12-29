/*
 * Cryogenic Launcher
 * Copyright (C) 2026 RussoViller
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, version 3 of the License.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 *
 * Additional terms under Section 7 of the License: see RVCLapk1.2.md, Section 3.
 */

package com.russoviller.cryogenic.ui.activities

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ProgressBar
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import com.russoviller.cryogenic.game.account.microsoft.MicrosoftWebLogin

open class MicrosoftLoginActivity : ComponentActivity() {
    private var done = false

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = FrameLayout(this).apply { setBackgroundColor(Color.rgb(6, 16, 31)) }
        val progress = ProgressBar(this).apply { isIndeterminate = true }
        val web = WebView(this)
        CookieManager.getInstance().removeAllCookies(null)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.webViewClient = object : WebViewClient() {
            //O processo da página morreu (falta de memória): sem retornar true o Android fecha o Launcher inteiro
            override fun onRenderProcessGone(view: android.webkit.WebView, detail: android.webkit.RenderProcessGoneDetail?): Boolean {
                runCatching { (view.parent as? android.view.ViewGroup)?.removeView(view); view.destroy() }
                return true
            }

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = handle(request.url)

            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                if (handle(Uri.parse(url))) view.stopLoading()
                progress.visibility = ProgressBar.VISIBLE
            }

            override fun onPageFinished(view: WebView, url: String) {
                progress.visibility = ProgressBar.GONE
            }
        }
        root.addView(web, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        root.addView(
            progress,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER)
        )
        setContentView(root)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (web.canGoBack()) {
                    web.goBack()
                } else {
                    finishWith(null, null)
                }
            }
        })
        web.loadUrl(MicrosoftWebLogin.authorizeUrl)
    }

    private fun handle(uri: Uri): Boolean {
        if (done || !uri.toString().startsWith(MicrosoftWebLogin.REDIRECT)) return false
        finishWith(
            uri.getQueryParameter("code"),
            uri.getQueryParameter("error_description") ?: uri.getQueryParameter("error")
        )
        return true
    }

    private fun finishWith(code: String?, error: String?) {
        if (done) return
        done = true
        if (code != null) MicrosoftWebLogin.deliverCode(code) else MicrosoftWebLogin.deliverError(error)
        finish()
    }

    override fun onDestroy() {
        if (!done) {
            done = true
            MicrosoftWebLogin.deliverError(null)
        }
        super.onDestroy()
    }
}

/**
 * Mesmo login da Microsoft, no processo do jogo (:game): usado pela tela secundária para entrar com
 * outra conta sem sair do jogo. O código volta para o MicrosoftWebLogin deste processo.
 */
class MicrosoftLoginGameActivity : MicrosoftLoginActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        //o WebView do processo do jogo usa uma pasta própria (dois processos não dividem a mesma)
        com.russoviller.cryogenic.streamer.prepareWebViewProcess()
        super.onCreate(savedInstanceState)
    }
}
