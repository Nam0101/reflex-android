package androidshowcase.reflex.platform

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidshowcase.reflex.domain.platform.Analytics
import androidshowcase.reflex.domain.platform.Analytics.Companion.SCREEN_VIEW

/**
 * Holds each `screen_view` until an Activity is resumed, then hands them to [backend] in order. Firebase drops the ones
 * logged while the app is in the background, and the first (Splash) is logged in `Application.onCreate`, before any
 * Activity exists. Every other event goes through at once.
 */
internal class ForegroundScreenViews(application: Application, private val backend: Analytics) :
  Analytics,
  Application.ActivityLifecycleCallbacks {
  private val main = Handler(Looper.getMainLooper())
  private val waiting = mutableListOf<Map<String, String>>()
  private var isForeground = false
  private val release = Runnable {
    synchronized(waiting) {
      isForeground = true
      waiting.forEach { backend.log(SCREEN_VIEW, it) }
      waiting.clear()
    }
  }

  init {
    application.registerActivityLifecycleCallbacks(this)
  }

  override fun log(event: String, params: Map<String, String>) {
    if (event != SCREEN_VIEW) return backend.log(event, params)
    synchronized(waiting) {
      if (isForeground) backend.log(event, params) else waiting += params
    }
  }

  /** Posted, so the backend's own lifecycle callback has seen this resume, whichever of the two registered first. */
  override fun onActivityResumed(activity: Activity) {
    val _ = main.post(release)
  }

  override fun onActivityPaused(activity: Activity) {
    main.removeCallbacks(release)
    synchronized(waiting) { isForeground = false }
  }

  override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit

  override fun onActivityStarted(activity: Activity) = Unit

  override fun onActivityStopped(activity: Activity) = Unit

  override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

  override fun onActivityDestroyed(activity: Activity) = Unit
}
