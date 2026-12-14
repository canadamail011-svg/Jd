package de.systemglitch.app

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import java.io.File

/**
 * Setzt das Android-Hintergrundbild NUR auf ausdrückliche Nutzeraktion und sichert vorher
 * (wenn Android das erlaubt) das aktuelle Bild in den app-privaten Speicher.
 * Die Originaldateien im gewählten Medienordner werden nie angefasst.
 */
object WallpaperHelper {

    private fun backupFile(ctx: Context) = File(ctx.filesDir, "original_wallpaper.png")

    fun hasBackup(ctx: Context): Boolean = backupFile(ctx).exists()

    /** Sichert das aktuelle Hintergrundbild einmalig. Gibt true zurück, wenn eine Sicherung existiert. */
    private fun backupIfNeeded(ctx: Context, wm: WallpaperManager, prefs: Prefs): Boolean {
        val f = backupFile(ctx)
        if (f.exists()) return true
        if (prefs.wallpaperChanged) return false // schon verändert, aber ohne Sicherung
        return try {
            val d = wm.drawable ?: return false
            val bmp: Bitmap = if (d is BitmapDrawable && d.bitmap != null) {
                d.bitmap
            } else {
                val w = d.intrinsicWidth.coerceIn(1, 3000)
                val h = d.intrinsicHeight.coerceIn(1, 3000)
                val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                val c = Canvas(b)
                d.setBounds(0, 0, w, h)
                d.draw(c)
                b
            }
            f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            true
        } catch (e: Throwable) {
            // z. B. SecurityException: Android erlaubt das Auslesen des aktuellen Bildes nicht
            f.delete()
            false
        }
    }

    /** Stellt sicher, dass eine Sicherung des Originals existiert. false = Original nicht sicherbar. */
    fun ensureBackup(ctx: Context, prefs: Prefs): Boolean =
        try { backupIfNeeded(ctx, WallpaperManager.getInstance(ctx), prefs) } catch (e: Throwable) { false }

    data class Outcome(val ok: Boolean, val message: String)

    fun setFromUri(ctx: Context, uri: Uri, target: WallTarget, prefs: Prefs): Outcome {
        return try {
            val wm = WallpaperManager.getInstance(ctx)
            if (!wm.isWallpaperSupported || !wm.isSetWallpaperAllowed) {
                return Outcome(false, "Dieses Gerät erlaubt das Ändern des Hintergrunds nicht.")
            }
            val backedUp = backupIfNeeded(ctx, wm, prefs)

            var bmp = ImageUtil.decode(ctx, uri, 2400)
                ?: return Outcome(false, "Bild konnte nicht gelesen werden.")
            val maxSide = maxOf(bmp.width, bmp.height)
            if (maxSide > 3200) {
                val s = 3200f / maxSide
                bmp = Bitmap.createScaledBitmap(bmp, (bmp.width * s).toInt(), (bmp.height * s).toInt(), true)
            }
            val flags = when (target) {
                WallTarget.HOME -> WallpaperManager.FLAG_SYSTEM
                WallTarget.LOCK -> WallpaperManager.FLAG_LOCK
                WallTarget.BOTH -> WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
            }
            wm.setBitmap(bmp, null, true, flags)
            prefs.wallpaperChanged = true
            Outcome(
                true,
                if (backedUp) "Hintergrund gesetzt. Original wurde gesichert."
                else "Hintergrund gesetzt. Original konnte nicht gesichert werden – Wiederherstellen setzt auf Standard zurück."
            )
        } catch (e: Throwable) {
            Outcome(false, "Fehler: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    fun restore(ctx: Context, prefs: Prefs): Outcome {
        return try {
            val wm = WallpaperManager.getInstance(ctx)
            val f = backupFile(ctx)
            val msg: String
            if (f.exists()) {
                val bmp = android.graphics.BitmapFactory.decodeFile(f.absolutePath)
                if (bmp != null) {
                    wm.setBitmap(bmp, null, true, WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK)
                    msg = "Originaler Hintergrund wiederhergestellt."
                } else {
                    wm.clear()
                    msg = "Sicherung unlesbar – auf Standard-Hintergrund zurückgesetzt."
                }
                f.delete()
            } else {
                wm.clear()
                msg = "Keine Sicherung vorhanden – auf Standard-Hintergrund zurückgesetzt."
            }
            prefs.wallpaperChanged = false
            Outcome(true, msg)
        } catch (e: Throwable) {
            Outcome(false, "Fehler: ${e.message ?: e.javaClass.simpleName}")
        }
    }
}
