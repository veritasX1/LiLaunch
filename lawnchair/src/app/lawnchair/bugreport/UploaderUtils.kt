package app.lawnchair.bugreport

object UploaderUtils {
    // LiLaunch: Fehlerberichte werden nicht hochgeladen (Lawnchair: katb.in), Teilen und Kopieren bleiben
    const val IS_ALIVE_AVAILABLE = false

    fun upload(report: BugReport): String = throw UnsupportedOperationException("LiLaunch lädt keine Fehlerberichte hoch")
}
