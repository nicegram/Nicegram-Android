package app.nicegram

import android.app.Activity
import android.app.Application
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import java.util.Collections
import java.util.WeakHashMap
import kotlin.time.Duration
import kotlin.time.TimeSource

object NgActivityLocale : Application.ActivityLifecycleCallbacks {
    private val activities: MutableSet<Activity> = Collections.newSetFromMap(WeakHashMap())
    private val mainHandler = Handler(Looper.getMainLooper())

    @JvmStatic
    fun register(application: Application) {
        application.registerActivityLifecycleCallbacks(this)
    }

    @JvmStatic
    fun apply(activity: Activity) {
        applyIfNeeded(activity) { resources, config -> resources.updateConfiguration(config, resources.displayMetrics) }
    }

    private inline fun applyIfNeeded(activity: Activity, update: (Resources, Configuration) -> Unit) {
        val locale = activity.applicationContext.resources.configuration.locales[0] ?: return
        val resources = activity.resources
        if (resources.configuration.locales[0] == locale) return
        val config = Configuration()
        config.setLocale(locale)
        update(resources, config)
    }

    @JvmStatic
    fun applyAll() = applyAll(::recordStartupBreadcrumb)

    fun applyAll(breadcrumb: (String) -> Unit) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { applyAll(breadcrumb) }
            return
        }
        breadcrumb("locale.apply begin")
        val start = TimeSource.Monotonic.markNow()
        val snapshot = activities.toList()
        var changed = 0
        var updateTime = Duration.ZERO
        snapshot.forEach { activity ->
            applyIfNeeded(activity) { resources, config ->
                if (changed == 0) breadcrumb("locale.apply first_update")
                val updating = TimeSource.Monotonic.markNow()
                resources.updateConfiguration(config, resources.displayMetrics)
                updateTime += updating.elapsedNow()
                changed++
            }
        }
        breadcrumb("locale.apply done visited=${snapshot.size} changed=$changed update_ms=${updateTime.inWholeMilliseconds} total_ms=${start.elapsedNow().inWholeMilliseconds}")
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
        activities.add(activity)
        apply(activity)
    }

    override fun onActivityDestroyed(activity: Activity) {
        activities.remove(activity)
    }

    override fun onActivityStarted(activity: Activity) = Unit
    override fun onActivityResumed(activity: Activity) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivityStopped(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
}
