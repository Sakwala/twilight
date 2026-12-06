package dev.sakwala.twilight.home

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.tv.TvContract
import android.media.tv.TvInputInfo
import android.media.tv.TvInputManager
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import dev.sakwala.twilight.R
import dev.sakwala.twilight.tv.TvOptions
import java.util.concurrent.ConcurrentHashMap

/** One tile of the Inputs row. */
class Shortcut(
    @StringRes val label: Int,
    @DrawableRes val icon: Int,
    val intent: Intent,
    @StringRes val heroName: Int = label,
    @StringRes val heroSub: Int = R.string.hero_sub_input,
    @StringRes val description: Int = label,
    /** The label the TV gives a hardware input; when set it replaces [heroName] and [description]. */
    val title: String? = null,
)

/**
 * The Inputs row: the HiSilicon vendor apps (present only on TVs built on that chipset), then one tile per hardware
 * input the TV reports through Android's TV Input Framework (home/PassthroughInputs.kt decides which), then
 * the TV's Live TV app when its build names one (tv/TvOptions.kt, live_tv_package).
 */
object HomeShortcuts {
    val ALL: List<Shortcut> = listOf(
        Shortcut(
            R.string.input_source, R.drawable.ic_source,
            Intent("com.hisilicon.tvsetting.action.quicksource").setPackage("com.hisilicon.tvsetting").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            R.string.input_source, R.string.hero_sub_input, R.string.desc_source,
        ),
        Shortcut(
            R.string.input_usb, R.drawable.ic_usb,
            component("com.hisilicon.explorer", "com.hisilicon.explorer.activity.TabBarExample"),
            R.string.input_usb, R.string.hero_sub_usb, R.string.desc_usb,
        ),
        Shortcut(
            R.string.input_mirroring, R.drawable.ic_cast,
            component("com.hisilicon.miracast", "com.hisilicon.miracast.activity.WelcomeActivity"),
            R.string.hero_cast, R.string.hero_sub_cast, R.string.desc_cast,
        ),
    )

    /** Input tiles already made, by input id and label: the same instances keep the row from being rebuilt on every reload. */
    private val inputTiles = ConcurrentHashMap<String, Shortcut>()

    /** The Source tile for the TV's own source panel, made once (the same instance keeps the row from being rebuilt). */
    @Volatile
    private var panelTile: Pair<TvOptions.SourcePanel, Shortcut>? = null

    /** The Live TV tile, by package and label, made once for the same reason. */
    private val liveTiles = ConcurrentHashMap<String, Shortcut>()

    /**
     * The shortcuts that resolve on this device: the vendor ones (the TV's source panel in place of the HiSilicon
     * Source intent when its build names one), then the TV's hardware inputs, then its Live TV app.
     */
    fun available(context: Context): List<Shortcut> {
        val pm = context.packageManager
        val tv = TvOptions.get(context)
        val vendor = tv.sourcePanel?.let { listOf(sourcePanelTile(it)) + ALL.drop(1) } ?: ALL
        return ShortcutFilter.filterResolvable(vendor) { resolves(pm, it.intent) } + inputs(context) + listOfNotNull(liveTv(context, tv.liveTvPackage))
    }

    /**
     * The Source tile started through the TV's own picker. Twilight only starts activities: a component that is a
     * service does not resolve as an activity, so that TV gets no Source tile (the old launcher started it as a service).
     */
    private fun sourcePanelTile(panel: TvOptions.SourcePanel): Shortcut {
        panelTile?.let { (p, s) -> if (p == panel) return s }
        val intent = Intent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        panel.component?.let { intent.component = ComponentName.unflattenFromString(it) }
        panel.action?.let { intent.action = it }
        if (panel.extraName != null && panel.extraValue != null) intent.putExtra(panel.extraName, panel.extraValue)
        val tile = Shortcut(R.string.input_source, R.drawable.ic_source, intent, R.string.input_source, R.string.hero_sub_input, R.string.desc_source)
        panelTile = panel to tile
        return tile
    }

    /** A tile for the TV's Live TV app [pkg]: only when it is installed and has a launch intent; its label is the app's. */
    private fun liveTv(context: Context, pkg: String?): Shortcut? {
        if (pkg == null) return null
        val pm = context.packageManager
        return try {
            val launch = pm.getLeanbackLaunchIntentForPackage(pkg) ?: pm.getLaunchIntentForPackage(pkg) ?: return null
            val title = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString().trim().ifEmpty { null }
            liveTiles.getOrPut(pkg + "\u0000" + title.orEmpty()) {
                Shortcut(
                    R.string.input_live_tv, R.drawable.ic_glyph_tv, launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    R.string.input_live_tv, R.string.input_live_tv, R.string.input_live_tv, title = title,
                )
            }
        } catch (_: PackageManager.NameNotFoundException) {
            null
        } catch (_: RuntimeException) {
            null
        }
    }

    private fun resolves(pm: PackageManager, intent: Intent): Boolean = try {
        ShortcutFilter.isLaunchable(pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.exported)
    } catch (_: RuntimeException) {
        false
    }

    /** One tile per passthrough hardware input (HDMI and the like); none when the TV reports none or refuses. */
    private fun inputs(context: Context): List<Shortcut> {
        val reported = try {
            context.getSystemService(TvInputManager::class.java)?.tvInputList.orEmpty()
        } catch (_: RuntimeException) {
            emptyList()
        }
        val found = reported.mapNotNull { info ->
            try {
                PassthroughInputs.Input(
                    id = info.id,
                    label = label(context, info),
                    hdmi = info.type == TvInputInfo.TYPE_HDMI,
                    passthrough = info.isPassthroughInput,
                    hidden = info.isHidden(context),
                    parentId = info.parentId,
                )
            } catch (_: RuntimeException) {
                null
            }
        }
        val pm = context.packageManager
        return PassthroughInputs.choose(found).mapNotNull { input ->
            val intent = try {
                Intent(Intent.ACTION_VIEW, TvContract.buildChannelUriForPassthroughInput(input.id))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            } catch (_: RuntimeException) {
                return@mapNotNull null
            }
            if (!resolves(pm, intent)) return@mapNotNull null
            val title = input.label.trim().ifEmpty { null }
            inputTiles.getOrPut(input.id + "\u0000" + title.orEmpty()) {
                // Labels come from the TV; an unlabelled input is called "Input" (hero_sub_input).
                Shortcut(R.string.hero_sub_input, R.drawable.ic_source, intent, title = title)
            }
        }
    }

    /** The input's own label: the one the user gave it, else the TV's. */
    private fun label(context: Context, info: TvInputInfo): String =
        (info.loadCustomLabel(context)?.toString()?.takeIf { it.isNotBlank() } ?: info.loadLabel(context)?.toString()).orEmpty()

    private fun component(pkg: String, cls: String) = Intent(Intent.ACTION_MAIN)
        .setComponent(ComponentName(pkg, cls))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
