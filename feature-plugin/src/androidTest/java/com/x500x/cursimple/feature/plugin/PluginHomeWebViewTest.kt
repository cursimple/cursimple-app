package com.x500x.cursimple.feature.plugin

import android.annotation.SuppressLint
import android.view.View
import android.view.ViewGroup
import android.view.inspector.WindowInspector
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.x500x.cursimple.core.data.AppLanguage
import com.x500x.cursimple.core.data.AppLocale
import com.x500x.cursimple.core.plugin.install.InstalledPluginRecord
import com.x500x.cursimple.core.plugin.install.PluginInstallSource
import com.x500x.cursimple.core.plugin.packageformat.PluginPackageReader
import com.x500x.cursimple.core.plugin.storage.PluginFileStore
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

class PluginHomeWebViewTest {
    @get:Rule val compose = createComposeRule()

    @Test fun bundledReleaseImagesLoadInSimplifiedChinese() =
        verifyBundledReleaseImages(AppLanguage.Chinese, "成绩查询")

    @Test fun bundledReleaseImagesLoadInTraditionalChinese() =
        verifyBundledReleaseImages(AppLanguage.TraditionalChinese, "成績查詢")

    @Test fun bundledReleaseImagesLoadInEnglish() =
        verifyBundledReleaseImages(AppLanguage.English, "Grades")

    private fun verifyBundledReleaseImages(language: AppLanguage, imageLabel: String) {
        assumeTrue(InstrumentationRegistry.getArguments().getString("schoolReleaseImagesQa") == "true")
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val layout = PluginPackageReader().read(File(context.filesDir, "qa-school-release.zip").readBytes())
        val manifest = layout.decodeValidatedManifest(Json { ignoreUnknownKeys = true })
        val directory = PluginFileStore(context).writeLayout(manifest, layout, PluginInstallSource.Local)
        val record = InstalledPluginRecord(
            pluginId = manifest.id, name = manifest.name, version = manifest.version,
            versionCode = manifest.versionCode, storagePath = directory.path,
            installedAt = "qa", source = PluginInstallSource.Local,
        )
        val previous = AppLocale.current(context)
        val showing = mutableStateOf(true)
        val browser = AtomicReference<WebView?>()
        fun find(view: View): WebView? = when (view) {
            is WebView -> view
            is ViewGroup -> (0 until view.childCount).firstNotNullOfOrNull { find(view.getChildAt(it)) }
            else -> null
        }
        fun script(value: String): Boolean {
            val finished = CountDownLatch(1)
            val result = AtomicReference<String?>()
            instrumentation.runOnMainSync {
                browser.get()!!.evaluateJavascript(value) { result.set(it); finished.countDown() }
            }
            return finished.await(5, TimeUnit.SECONDS) && result.get() == "true"
        }
        try {
            AppLocale.cache(context, language)
            compose.setContent { if (showing.value) PluginHomeScreen(record, onBack = {}) }
            compose.waitUntil(10_000) {
                instrumentation.runOnMainSync { browser.set(WindowInspector.getGlobalWindowViews().firstNotNullOfOrNull(::find)) }
                browser.get() != null
            }
            compose.waitUntil(15_000) { script("!!document.querySelector('[data-act=\"release-notes\"]')") }
            assertTrue(script("document.querySelector('[data-act=\"release-notes\"]').click(); true"))
            val expectedLabel = Json.encodeToString(imageLabel)
            compose.waitUntil(12_000) {
                script("""
                    (() => {
                      const images = [...document.querySelectorAll('.release-image')];
                      images.forEach(image => { image.loading = 'eager'; });
                      return images.length === 2 &&
                        images.some(image => image.alt === $expectedLabel) &&
                        images.every(image => image.complete && image.naturalWidth > 0 &&
                          image.src.startsWith('data:image/webp;base64,'));
                    })()
                """.trimIndent())
            }
        } finally {
            compose.runOnIdle { showing.value = false }
            compose.waitForIdle()
            AppLocale.cache(context, previous)
            directory.deleteRecursively()
        }
    }

    @Test fun pluginPageKeepsContentGesturesUntilItLeaves() {
        val gestures = com.x500x.cursimple.feature.plugin.ui.EmbeddedPageGestures()
        val visible = mutableStateOf(true)
        val record = com.x500x.cursimple.core.plugin.install.InstalledPluginRecord(
            pluginId = "gesture-fixture", name = "Gesture fixture", version = "1", versionCode = 1,
            storagePath = "/missing-gesture-fixture", installedAt = "2026-11-20",
            source = com.x500x.cursimple.core.plugin.install.PluginInstallSource.Local,
        )
        compose.setContent {
            CompositionLocalProvider(com.x500x.cursimple.feature.plugin.ui.LocalEmbeddedPageGestures provides gestures) {
                if (visible.value) PluginHomeScreen(record = record, onBack = {})
            }
        }
        compose.runOnIdle { assertTrue(gestures.ownsContentGestures) }
        compose.runOnIdle { visible.value = false }
        compose.runOnIdle { assertFalse(gestures.ownsContentGestures) }
    }

    @SuppressLint("SetJavaScriptEnabled")
    @Test fun percentageHeightPortalRendersItsEntriesAndResizes() {
        val loaded = AtomicBoolean(false)
        val height = mutableStateOf(400.dp)
        lateinit var webView: WebView
        compose.setContent {
            Column(Modifier.fillMaxSize()) {
                Spacer(Modifier.height(48.dp))
                AndroidView(
                    factory = { context ->
                        webView = WebView(context).apply {
                            applyPluginBrowserSettings("")
                            webViewClient = object : WebViewClient() {
                                override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse =
                                    WebResourceResponse("text/html", "UTF-8", """
                                        <!doctype html><html><head>
                                        <meta name="viewport" content="width=device-width,initial-scale=1">
                                        <style>html,body,#app{height:100%;margin:0}</style></head>
                                        <body><div id="app"></div><script>
                                        if (document.getElementById('app').clientHeight > 0) {
                                          document.getElementById('app').textContent = 'Academic system';
                                        }
                                        </script></body></html>
                                    """.trimIndent().byteInputStream())

                                override fun onPageFinished(view: WebView?, url: String?) { loaded.set(true) }
                            }
                        }
                        createPluginHomeWebViewHost(context, webView, "https://portal.example.edu/")
                    },
                    modifier = Modifier.fillMaxWidth().height(height.value),
                )
            }
        }
        compose.waitUntil(15_000) { loaded.get() }
        fun evaluate(script: String): String {
            val result = AtomicReference<String?>(null)
            compose.runOnIdle { webView.evaluateJavascript(script) { result.set(it) } }
            compose.waitUntil(5_000) { result.get() != null }
            return result.get()!!
        }
        try {
            assertEquals("\"Academic system\"", evaluate("document.getElementById('app').textContent"))
            val original = evaluate("document.getElementById('app').clientHeight").toInt()
            assertTrue(original > 100)
            compose.runOnIdle { height.value = 220.dp }
            compose.waitForIdle()
            val resized = evaluate("document.getElementById('app').clientHeight").toInt()
            assertTrue(resized in 100 until original)
            assertEquals(resized.toString(), evaluate("document.documentElement.clientHeight"))
        } finally {
            compose.runOnIdle { webView.stopLoading(); webView.destroy() }
        }
    }
}
