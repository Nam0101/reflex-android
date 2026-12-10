package androidshowcase.reflex.domain.platform

/**
 * Platform port: where analytics events go (Firebase, Amplitude, …). A call never blocks and never fails, so a broken
 * analytics SDK cannot break a screen. Names are snake_case, as most backends want them. Android logs to Logcat until a
 * backend is wired in; the CLI records each event.
 */
fun interface Analytics {
  fun log(event: String, params: Map<String, String>)
}
