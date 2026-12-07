package dev.sakwala.twilight.home

import android.content.Context

/** The user's saved sky, glow and accent choices. */
class SkyPrefs(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences("twilight_home", Context.MODE_PRIVATE)

    fun get(): SkyChoice = SkyChoice.parse(sp.getString("sky", null))

    fun set(choice: SkyChoice) {
        sp.edit().putString("sky", choice.key).apply()
    }

    fun glow(): GlowChoice = GlowChoice.parse(sp.getString("glow", null))

    fun setGlow(choice: GlowChoice) {
        sp.edit().putString("glow", choice.key).apply()
    }

    /** Whether the living sky moves (default on). */
    fun motion(): Boolean = sp.getBoolean("motion", true)

    fun setMotion(on: Boolean) {
        sp.edit().putBoolean("motion", on).apply()
    }

    /** Whether the ambient screen shows the family's pictures (default off). */
    fun ambientPhotos(): Boolean = sp.getBoolean("ambient_photos", false)

    fun setAmbientPhotos(on: Boolean) {
        sp.edit().putBoolean("ambient_photos", on).apply()
    }

    /** How the home screen shows what is playing (default both). */
    fun nowPlaying(): NowPlayingMode = NowPlayingMode.parse(sp.getString("now_playing", null))

    fun setNowPlaying(mode: NowPlayingMode) {
        sp.edit().putString("now_playing", mode.key).apply()
    }

    /** How light the home screen draws (default bright). */
    fun look(): LookChoice = LookChoice.parse(sp.getString("look", null))

    fun setLook(choice: LookChoice) {
        sp.edit().putString("look", choice.key).apply()
    }

    fun accent(): AccentChoice = AccentChoice.parse(sp.getString("accent", null))

    fun setAccent(choice: AccentChoice) {
        sp.edit().putString("accent", choice.key).apply()
    }
}
