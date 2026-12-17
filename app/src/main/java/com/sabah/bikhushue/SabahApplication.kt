package com.sabah.bikhushue

import android.app.Application
import android.content.ComponentCallbacks2
import com.sabah.bikhushue.data.repository.QuranRepository

/**
 * كلاس التطبيق الرئيسي لإدارة دورة حياة الذاكرة وتفريغ الكاش المؤقت
 * عند إخفاء الواجهة أو انخفاض الذاكرة امتثالاً لمتطلبات Google Play (Memory Usage Optimization).
 */
class SabahApplication : Application() {

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
        ) {
            QuranRepository.clearMemoryCacheIfInitialized()
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        QuranRepository.clearMemoryCacheIfInitialized()
    }
}
