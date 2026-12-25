/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.peek

import android.content.Context
import android.content.Intent
import android.view.ViewGroup
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.children
import app.hinagi.shell.coverPage
import app.hinagi.sidebar.siteOf
import java.security.cert.X509Certificate
import mozilla.components.concept.engine.Engine
import mozilla.components.concept.engine.EngineSession
import mozilla.components.concept.engine.EngineSession.LoadUrlFlags
import mozilla.components.concept.engine.EngineSessionState
import mozilla.components.concept.engine.EngineView
import mozilla.components.concept.engine.history.HistoryItem
import mozilla.components.concept.engine.manifest.WebAppManifest
import mozilla.components.concept.engine.prompt.PromptRequest
import mozilla.components.concept.engine.window.WindowRequest
import mozilla.components.concept.fetch.Response
import org.mozilla.geckoview.GeckoView

/** Something that happened to a page, to be told to whoever looks after it. */
typealias PageEvent = EngineSession.Observer.() -> Unit

/** What a [Peek] cannot do by itself. */
interface PeekHost {
    /** The page needs more than a peek has to offer, [event] for a start. Make it a tab and pass that on. */
    fun outgrow(event: PageEvent)

    /** The link led to a file. That is for the page the link is on, as if it had been tapped there. */
    fun handBack(event: PageEvent)

    /** The page cannot be shown any longer. */
    fun end()
}

/**
 * A link looked at in passing.
 *
 * The page has a session of its own but no tab. It is gone when the peek is, unless it turns out to be worth keeping.
 *
 * @param parentId The tab with the link.
 */
@Stable
class Peek(
    private val engine: Engine,
    url: String,
    val parentId: String,
    val isPrivate: Boolean,
    val contextId: String?,
    private val host: PeekHost,
) {
    private val session = engine.createSession(isPrivate, contextId)

    var url by mutableStateOf(url)
        private set

    var title by mutableStateOf("")
        private set

    /** Null until the connection stands. */
    var isSecure by mutableStateOf<Boolean?>(null)
        private set

    /** 0 to 1 while the page loads, null once it is there. */
    var progress by mutableStateOf<Float?>(0f)
        private set

    var canGoBack by mutableStateOf(false)
        private set

    private var view: EngineView? = null

    /** The latest of each kind of event. A tab that takes over was not there to hear them. */
    private val news = LinkedHashMap<String, PageEvent>()

    private val observer = Observer()

    init {
        session.register(observer)
        session.loadUrl(url)
    }

    private fun loadFallback(url: String) =
        session.loadUrl(url, flags = LoadUrlFlags.select(LoadUrlFlags.LOAD_FLAGS_BYPASS_LOAD_URI_DELEGATE))

    fun goBack() = session.goBack()

    fun createView(context: Context): EngineView {
        val view = engine.createView(context)
        // The usual surface can neither be clipped to a card nor be put in front of the one of the page below.
        (view.asView() as? ViewGroup)
            ?.children
            ?.filterIsInstance<GeckoView>()
            ?.forEach { it.setViewBackend(GeckoView.BACKEND_TEXTURE_VIEW) }
        view.coverPage(isPrivate)
        view.render(session)
        this.view = view
        return view
    }

    /**
     * Gives the session away without ending it.
     *
     * @param adopt Called with the session. Whoever registers with it in there is told what happened so far.
     */
    fun release(adopt: (EngineSession) -> Unit) {
        session.unregister(observer)
        // A session cannot be shown in two places at once.
        view?.release()
        view = null
        adopt(session)
        news.values.forEach { session.notifyObservers(it) }
    }

    fun close() {
        session.unregister(observer)
        view?.release()
        view = null
        session.close()
    }

    private inner class Observer : EngineSession.Observer {
        private fun note(kind: String, event: PageEvent) {
            // Taken out first to move it to the end, so that events are retold in order.
            news.remove(kind)
            news[kind] = event
        }

        override fun onLocationChange(url: String, hasUserGesture: Boolean) {
            // Another site means another connection. News of that one follows.
            if (siteOf(url) != siteOf(this@Peek.url)) isSecure = null
            this@Peek.url = url
            note("location") { onLocationChange(url, hasUserGesture) }
        }

        override fun onTitleChange(title: String) {
            this@Peek.title = title
            note("title") { onTitleChange(title) }
        }

        override fun onProgress(progress: Int) {
            this@Peek.progress = (progress / 100f).takeIf { it < 1f }
            note("progress") { onProgress(progress) }
        }

        override fun onLoadingStateChange(loading: Boolean) {
            if (!loading) progress = null
            note("loading") { onLoadingStateChange(loading) }
        }

        override fun onNavigationStateChange(canGoBack: Boolean?, canGoForward: Boolean?) {
            if (canGoBack != null) {
                this@Peek.canGoBack = canGoBack
                note("back") { onNavigationStateChange(canGoBack = canGoBack) }
            }
            if (canGoForward != null) note("forward") { onNavigationStateChange(canGoForward = canGoForward) }
        }

        override fun onSecurityChange(secure: Boolean, host: String?, issuer: String?, certificate: X509Certificate?) {
            isSecure = secure
            note("security") { onSecurityChange(secure, host, issuer, certificate) }
        }

        override fun onHistoryStateChanged(historyList: List<HistoryItem>, currentIndex: Int) =
            note("history") { onHistoryStateChanged(historyList, currentIndex) }

        override fun onStateUpdated(state: EngineSessionState) = note("state") { onStateUpdated(state) }

        override fun onFirstContentfulPaint() = note("paint") { onFirstContentfulPaint() }

        override fun onPaintStatusReset() = note("paint") { onPaintStatusReset() }

        override fun onPreviewImageChange(previewImageUrl: String) =
            note("image") { onPreviewImageChange(previewImageUrl) }

        override fun onWebAppManifestLoaded(manifest: WebAppManifest) =
            note("manifest") { onWebAppManifestLoaded(manifest) }

        override fun onTrackerBlockingEnabledChange(enabled: Boolean) =
            note("blocking") { onTrackerBlockingEnabledChange(enabled) }

        override fun onExcludedOnTrackingProtectionChange(excluded: Boolean) =
            note("excluded") { onExcludedOnTrackingProtectionChange(excluded) }

        override fun onPromptRequest(promptRequest: PromptRequest) {
            when {
                // Someone is filling in a form. That is more than a look.
                promptRequest.isFormControl -> host.outgrow { onPromptRequest(promptRequest) }
                // There is nothing to answer other questions with, and a page waits until it gets an answer.
                promptRequest is PromptRequest.Dismissible -> promptRequest.onDismiss()
            }
        }

        override fun onWindowRequest(windowRequest: WindowRequest) =
            when (windowRequest.type) {
                WindowRequest.Type.OPEN -> host.outgrow { onWindowRequest(windowRequest) }
                WindowRequest.Type.CLOSE -> host.end()
            }

        override fun onFullScreenChange(enabled: Boolean) {
            if (enabled) host.outgrow { onFullScreenChange(true) }
        }

        override fun onLaunchIntentRequest(
            url: String,
            appIntent: Intent?,
            fallbackUrl: String?,
            appName: String?,
            sourceUrl: String?,
        ) {
            // Whoever takes a look wants to stay here, so no other app takes over.
            listOfNotNull(url, fallbackUrl).firstOrNull { it.isWebAddress() }?.let(::loadFallback)
        }

        override fun onExternalResource(
            url: String,
            fileName: String?,
            contentLength: Long?,
            contentType: String?,
            cookie: String?,
            userAgent: String?,
            isPrivate: Boolean,
            skipConfirmation: Boolean,
            openInApp: Boolean,
            response: Response?,
        ) {
            val event: PageEvent = {
                onExternalResource(
                    url,
                    fileName,
                    contentLength,
                    contentType,
                    cookie,
                    userAgent,
                    isPrivate,
                    skipConfirmation,
                    openInApp,
                    response,
                )
            }
            // Whether to save a file is asked over the page that offers it. Without a page here it is the one below.
            if ("location" in news) host.outgrow(event) else host.handBack(event)
        }

        override fun onCrash() = host.end()

        override fun onProcessKilled() = host.end()
    }
}

private val PromptRequest.isFormControl: Boolean
    get() =
        when (this) {
            is PromptRequest.SingleChoice,
            is PromptRequest.MultipleChoice,
            is PromptRequest.MenuChoice,
            is PromptRequest.TimeSelection,
            is PromptRequest.Color,
            is PromptRequest.File -> true
            else -> false
        }

private fun String.isWebAddress() = startsWith("https://", ignoreCase = true) || startsWith("http://", ignoreCase = true)
