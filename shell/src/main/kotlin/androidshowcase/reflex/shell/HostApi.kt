package androidshowcase.reflex.shell

/**
 * Reaches past the screens into the app's object graph ([ReflexApp.service]): for the hosts that run the app
 * (Android, the CLI) and for behavior tests, to set up or read what no screen shows. One opt-in instead of a
 * property on [ReflexApp] for each repository a test needs, so the app's public surface does not grow with the
 * tests. What a user does still goes through actions.
 */
@RequiresOptIn("Reaches into the app's object graph past its screens: for hosts and tests only.")
@Retention(AnnotationRetention.BINARY)
@Target(AnnotationTarget.FUNCTION)
annotation class HostApi
