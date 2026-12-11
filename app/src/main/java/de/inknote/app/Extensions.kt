package de.inknote.app

import de.inknote.app.ui.Stage2
import de.inknote.app.ui.Stage3

/** Registriert die Erweiterungen der Ausbaustufen 2 und 3. */
object Extensions {
    private var done = false
    fun install() {
        if (done) return
        done = true
        Stage2.install()
        Stage3.install()
    }
}
