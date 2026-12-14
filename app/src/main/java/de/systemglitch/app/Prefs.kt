package de.systemglitch.app

import android.content.Context

/** Einfache, lokale Einstellungen. Es werden keinerlei Daten gesammelt oder gesendet. */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("system_glitch", Context.MODE_PRIVATE)

    var folderUri: String?
        get() = sp.getString("folder_uri", null)
        set(v) { sp.edit().putString("folder_uri", v).apply() }

    var askedFolderOnce: Boolean
        get() = sp.getBoolean("asked_folder", false)
        set(v) { sp.edit().putBoolean("asked_folder", v).apply() }

    var imagesEnabled: Boolean
        get() = sp.getBoolean("images", true)
        set(v) { sp.edit().putBoolean("images", v).apply() }

    var videosEnabled: Boolean
        get() = sp.getBoolean("videos", true)
        set(v) { sp.edit().putBoolean("videos", v).apply() }

    var effectsEnabled: Boolean
        get() = sp.getBoolean("effects", true)
        set(v) { sp.edit().putBoolean("effects", v).apply() }

    var volume: Float
        get() = sp.getFloat("volume", 0.7f)
        set(v) { sp.edit().putFloat("volume", v).apply() }

    /** 1 (selten) bis 5 (sehr oft) */
    var frequency: Int
        get() = sp.getInt("frequency", 3)
        set(v) { sp.edit().putInt("frequency", v).apply() }

    /** Im Overlay-Modus das Hintergrundbild zufällig wechseln (wird am Ende wiederhergestellt). */
    var autoWallpaper: Boolean
        get() = sp.getBoolean("auto_wallpaper", false)
        set(v) { sp.edit().putBoolean("auto_wallpaper", v).apply() }

    var wallpaperChanged: Boolean
        get() = sp.getBoolean("wallpaper_changed", false)
        set(v) { sp.edit().putBoolean("wallpaper_changed", v).apply() }
}
