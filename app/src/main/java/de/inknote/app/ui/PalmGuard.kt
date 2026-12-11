package de.inknote.app.ui

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput

/**
 * Handballen-Schutz: Solange der Stift in der Nähe ist (schwebt oder bis kurz nach dem letzten Kontakt)
 * und solange eine große Fläche (Handballen) aufliegt, reagieren Knöpfe und Regler nicht auf Finger.
 * Die Zeichenfläche selbst ist nicht betroffen – dort entscheidet weiter „Nur Stift zeichnet“.
 */
object PalmGuard {
    var enabled = true
    /** Sperrzeit nach dem letzten Stiftsignal. */
    private const val HOLD_MS = 1000L
    private const val PALM_MS = 500L
    private var until = 0L
    var stylusEverSeen = false; private set
    /** Für die Anzeige „Finger gesperrt“. */
    var shield by mutableStateOf(false); private set
    private val handler = Handler(Looper.getMainLooper())
    private val check = object : Runnable {
        override fun run() {
            val left = until - SystemClock.uptimeMillis()
            if (left > 0) handler.postDelayed(this, left + 16) else shield = false
        }
    }

    fun active(): Boolean = enabled && SystemClock.uptimeMillis() < until

    private fun extend(ms: Long) {
        if (!enabled) return
        val t = SystemClock.uptimeMillis() + ms
        if (t > until) until = t
        if (!shield) { shield = true; handler.removeCallbacks(check); handler.postDelayed(check, ms + 16) }
    }

    fun stylus() { stylusEverSeen = true; extend(HOLD_MS) }

    /** Aus Activity.dispatchTouchEvent / dispatchGenericMotionEvent: Stift erkennen, Handballen erkennen. */
    fun observe(e: MotionEvent, palmPx: Float) {
        var finger = false
        for (i in 0 until e.pointerCount) {
            when (e.getToolType(i)) {
                MotionEvent.TOOL_TYPE_STYLUS, MotionEvent.TOOL_TYPE_ERASER -> { stylus(); return }
                MotionEvent.TOOL_TYPE_FINGER -> if (e.getTouchMajor(i) > palmPx) finger = true
            }
        }
        if (finger && e.actionMasked != MotionEvent.ACTION_UP && e.actionMasked != MotionEvent.ACTION_CANCEL) extend(PALM_MS)
    }
}

/**
 * Für Leisten, Menüs und Dialoge: Fingerberührungen werden geschluckt, solange der Schutz aktiv ist.
 * Merkt sich auch Stift-Ereignisse (für Fenster, die nicht durch die Activity laufen, z. B. Dialoge).
 */
fun Modifier.palmSafe(): Modifier = this.pointerInput(Unit) {
    val blocked = HashSet<PointerId>()
    awaitPointerEventScope {
        while (true) {
            val ev = awaitPointerEvent(PointerEventPass.Initial)
            if (ev.changes.any { it.type == PointerType.Stylus || it.type == PointerType.Eraser }) PalmGuard.stylus()
            for (c in ev.changes) {
                if (c.type != PointerType.Touch) continue
                if (c.changedToDownIgnoreConsumed() && PalmGuard.active()) blocked += c.id
                if (c.id in blocked) {
                    c.consume()
                    if (!c.pressed) blocked -= c.id
                }
            }
        }
    }
}

private fun androidx.compose.ui.input.pointer.PointerInputChange.changedToDownIgnoreConsumed() = pressed && !previousPressed
