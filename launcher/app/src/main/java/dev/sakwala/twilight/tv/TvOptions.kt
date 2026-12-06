package dev.sakwala.twilight.tv

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

/**
 * The per-TV options of the fork's examples/<tv>/config.json, built into the APK as the asset [ASSET]
 * (launcher/app/build.gradle.kts, -PtvConfig). Read once; never from a file the adb shell can write.
 * A missing, oversized or malformed file gives [NONE]: Twilight then behaves as it does without one.
 * Only the keys below are read; every other key is ignored.
 */
object TvOptions {
    const val ASSET = "tv.json"

    /** Larger than any config.json in examples/ by far; a bigger asset is not read at all. */
    private const val MAX_BYTES = 64 * 1024

    /**
     * The TV's own source picker. [component] is "package/class" (class may start with "."), [action] an intent
     * action; at least one is set. [extraName]/[extraValue] is the one int extra ("name=value"), both or neither.
     */
    data class SourcePanel(
        val component: String?,
        val action: String?,
        val extraName: String? = null,
        val extraValue: Int? = null,
    )

    data class Options(
        /** dock_apps: the first-run home row, in order; replaces AppPrefs.DEFAULT_PINNED when not empty. */
        val dockApps: List<String> = emptyList(),
        /** hidden_apps: hidden until the user unhides them (AppPrefs.effectiveHidden). */
        val hiddenApps: Set<String> = emptySet(),
        /** source_panel_service / _action / _extra: replaces the built-in HiSilicon Source tile intent. */
        val sourcePanel: SourcePanel? = null,
        /** live_tv_package: gets a tile in the Inputs row when installed with a launch intent. */
        val liveTvPackage: String? = null,
    )

    val NONE = Options()

    /** Android package names (and, by the same shape, intent actions); the pattern build-and-install.sh uses. */
    private val PACKAGE = Regex("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+")
    private val CLASS = Regex("\\.?[A-Za-z_$][A-Za-z0-9_$]*(\\.[A-Za-z_$][A-Za-z0-9_$]*)*")
    private val EXTRA_NAME = Regex("[A-Za-z_][A-Za-z0-9_.]*")
    private const val MAX_NAME = 255

    @Volatile
    private var loaded: Options? = null

    /** The options of this build, read from the asset on first use. */
    fun get(context: Context): Options = loaded ?: synchronized(this) {
        loaded ?: load(readAsset(context), ::jsonValues).also { loaded = it }
    }

    private fun readAsset(context: Context): String? = try {
        context.applicationContext.assets.open(ASSET).use { input ->
            val bytes = input.readNBytesCompat(MAX_BYTES + 1)
            if (bytes.size > MAX_BYTES) null else String(bytes, Charsets.UTF_8)
        }
    } catch (_: IOException) {
        null
    }

    private fun java.io.InputStream.readNBytesCompat(max: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (out.size() < max) {
            val n = read(buf, 0, minOf(buf.size, max - out.size()))
            if (n < 0) break
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    /** The top-level object as plain values: strings, numbers, booleans, null, and lists of those. */
    private fun jsonValues(text: String): Map<String, Any?> {
        val obj = JSONObject(text)
        val out = HashMap<String, Any?>()
        for (key in obj.keys()) {
            out[key] = when (val v = obj.opt(key)) {
                is JSONArray -> (0 until v.length()).map { i -> v.opt(i).takeUnless { it == JSONObject.NULL } }
                JSONObject.NULL -> null
                else -> v
            }
        }
        return out
    }

    /** [text] parsed by [toMap]; no text, or any failure to parse it, gives [NONE]. Pure. */
    fun load(text: String?, toMap: (String) -> Map<String, Any?>): Options {
        if (text == null) return NONE
        val values = try {
            toMap(text)
        } catch (_: Exception) {
            return NONE
        }
        return from(values)
    }

    /** The options from already-parsed [values]; a wrong type or an invalid name drops that value only. Pure. */
    fun from(values: Map<String, Any?>): Options = Options(
        dockApps = packages(values["dock_apps"]),
        hiddenApps = packages(values["hidden_apps"]).toSet(),
        sourcePanel = sourcePanel(values["source_panel_service"], values["source_panel_action"], values["source_panel_extra"]),
        liveTvPackage = (values["live_tv_package"] as? String)?.trim()?.takeIf(::isPackage),
    )

    fun isPackage(s: String): Boolean = s.length <= MAX_NAME && PACKAGE.matches(s)

    /** "package/class" with a valid package and class name, else null. */
    fun component(s: String): String? {
        val parts = s.trim().split('/')
        if (parts.size != 2) return null
        val (pkg, cls) = parts
        return if (isPackage(pkg) && cls.length <= MAX_NAME && CLASS.matches(cls)) "$pkg/$cls" else null
    }

    /** The package names of a list value, in order, without invalid ones and repeats. A non-list gives none. */
    fun packages(value: Any?): List<String> =
        (value as? List<*>).orEmpty().mapNotNull { (it as? String)?.trim()?.takeIf(::isPackage) }.distinct()

    /**
     * The source panel: needs a valid component or action. Any part that is given (a non-blank string) but invalid
     * drops the whole panel, so a bad component never leaves an action alone that another app could answer.
     */
    fun sourcePanel(service: Any?, action: Any?, extra: Any?): SourcePanel? {
        val s = given(service)
        val a = given(action)
        val e = given(extra)
        if (s == INVALID || a == INVALID || e == INVALID) return null
        val comp = (s as String?)?.let { component(it) ?: return null }
        val act = (a as String?)?.let { if (isPackage(it)) it else return null }
        if (comp == null && act == null) return null
        val pair = (e as String?)?.let { extra(it) ?: return null }
        return SourcePanel(comp, act, pair?.first, pair?.second)
    }

    /** "name=value" with an int value, else null. */
    fun extra(s: String): Pair<String, Int>? {
        val i = s.indexOf('=')
        if (i <= 0) return null
        val name = s.substring(0, i).trim()
        val value = s.substring(i + 1).trim().toIntOrNull() ?: return null
        return if (name.length <= MAX_NAME && EXTRA_NAME.matches(name)) name to value else null
    }

    private val INVALID = Any()

    /** null when absent, null or blank; the trimmed string when a string; [INVALID] for any other type. */
    private fun given(v: Any?): Any? = when (v) {
        null -> null
        is String -> v.trim().ifEmpty { null }
        else -> INVALID
    }
}
