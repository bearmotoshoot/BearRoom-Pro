package id.web.bearroom.pro.data

import android.content.Context
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

object PresetRepository {
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }

    val builtInPresets: List<PresetItem> = listOf(
        PresetItem("cine_teal", "Cinema Teal & Amber", "Cinematic", EditState(
            exposure = 0.1f, contrast = 18f, highlights = -28f, shadows = 24f, blacks = -12f,
            temp = -6f, vibrance = 14f, clarity = 16f, dehaze = 12f, vignetteAmount = -18f,
            colorGrading = ColorGradingState(
                shadows = ColorWheel(192f, 28f, -6f),
                highlights = ColorWheel(38f, 22f, 4f)
            )
        )),
        PresetItem("nordic_matte", "Nordic Matte", "Editorial", EditState(
            exposure = 0.15f, contrast = -12f, highlights = -34f, shadows = 32f, whites = -10f, blacks = 24f,
            temp = -10f, saturation = -18f, vibrance = 8f, grainAmount = 14f,
            toneCurve = ToneCurveState(master = listOf(CurvePoint(0f, 0.08f), CurvePoint(0.25f, 0.24f), CurvePoint(0.75f, 0.78f), CurvePoint(1f, 0.94f)))
        )),
        PresetItem("golden_editorial", "Golden Editorial", "Portrait", EditState(
            exposure = 0.2f, contrast = 8f, highlights = -22f, shadows = 18f,
            temp = 16f, tint = 4f, vibrance = 16f, texture = -8f, clarity = -6f,
            colorMixer = ColorMixerState(orange = HslChannel(hue = -4f, saturation = -6f, luminance = 10f))
        )),
        PresetItem("leica_mono", "Monochrome Classic", "B&W", EditState(
            contrast = 34f, highlights = -24f, shadows = 16f, whites = 18f, blacks = -20f,
            saturation = -100f, clarity = 28f, grainAmount = 22f, grainSize = 32f, vignetteAmount = -22f
        )),
        PresetItem("tropical_crisp", "Tropical Crisp", "Landscape", EditState(
            exposure = 0.05f, contrast = 14f, highlights = -30f, shadows = 28f,
            temp = 6f, vibrance = 26f, dehaze = 22f, clarity = 18f, sharpenAmount = 32f,
            colorMixer = ColorMixerState(
                aqua = HslChannel(hue = -8f, saturation = 18f, luminance = -4f),
                green = HslChannel(hue = -12f, saturation = -10f, luminance = -6f)
            )
        )),
        PresetItem("midnight_street", "Midnight Carbon", "Street", EditState(
            exposure = -0.25f, contrast = 28f, highlights = -40f, shadows = 30f, blacks = -18f,
            temp = -14f, vibrance = 18f, clarity = 24f, dehaze = 18f, vignetteAmount = -28f,
            colorGrading = ColorGradingState(
                shadows = ColorWheel(205f, 24f, -8f),
                midtones = ColorWheel(190f, 8f, 0f)
            )
        )),
        PresetItem("kodak_warm", "Warm Film 400", "Film", EditState(
            exposure = 0.12f, contrast = 10f, highlights = -20f, shadows = 22f, blacks = 10f,
            temp = 12f, tint = 8f, saturation = -8f, vibrance = 18f, grainAmount = 26f, grainRoughness = 62f,
            colorGrading = ColorGradingState(highlights = ColorWheel(42f, 16f, 3f))
        )),
        PresetItem("alpine_hdr", "Alpine Dynamic", "Landscape", EditState(
            highlights = -48f, shadows = 44f, whites = 14f, blacks = -14f,
            clarity = 22f, dehaze = 26f, vibrance = 20f, sharpenAmount = 38f
        )),
        PresetItem("pastel_skin", "Soft Portrait Glow", "Portrait", EditState(
            exposure = 0.25f, contrast = -8f, highlights = -18f, shadows = 26f, whites = 6f,
            temp = 4f, vibrance = 12f, texture = -16f, clarity = -10f, vignetteAmount = 8f
        )),
        PresetItem("clean_raw", "Neutral Master", "Base", EditState(
            highlights = -12f, shadows = 12f, sharpenAmount = 18f, noiseColor = 15f
        ))
    )

    private fun userFile(context: Context): File =
        File(context.filesDir, "custom_presets.json")

    fun loadCustomPresets(context: Context): List<PresetItem> = runCatching {
        val f = userFile(context)
        if (!f.exists()) return emptyList()
        json.decodeFromString<List<PresetItem>>(f.readText())
    }.getOrDefault(emptyList())

    fun saveCustomPresets(context: Context, list: List<PresetItem>) {
        userFile(context).writeText(json.encodeToString(list))
    }

    fun exportPresetJson(preset: PresetItem): String = json.encodeToString(preset)

    fun importPresetJson(raw: String): PresetItem =
        json.decodeFromString<PresetItem>(raw).copy(isBuiltIn = false)
}
