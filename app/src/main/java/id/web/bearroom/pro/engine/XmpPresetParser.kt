package id.web.bearroom.pro.engine

import android.content.Context
import android.net.Uri
import id.web.bearroom.pro.data.ColorCalibrationState
import id.web.bearroom.pro.data.ColorMixerState
import id.web.bearroom.pro.data.CurveMode
import id.web.bearroom.pro.data.CurvePoint
import id.web.bearroom.pro.data.EditState
import id.web.bearroom.pro.data.HslChannel
import id.web.bearroom.pro.data.ParametricCurveState
import id.web.bearroom.pro.data.PresetItem
import id.web.bearroom.pro.data.ToneCurveState
import java.util.UUID

/**
 * Parser 100% offline untuk preset Lightroom `.xmp` (Camera Raw Settings XML/RDF).
 * Memetakan Cahaya, Warna, WB, HSL 8 kanal, Color Calibration RGB Primaries,
 * Efek, Detail, dan Tone Curve (Point/Parametric) ke EditState BearRoom Pro.
 */
object XmpPresetParser {

    fun parseFromUri(context: Context, uri: Uri, fallbackName: String = "Preset XMP"): PresetItem? {
        val text = runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
        }.getOrNull() ?: return null
        return parse(text, fallbackName)
    }

    fun parse(xml: String, fallbackName: String = "Preset XMP"): PresetItem? {
        if (!xml.contains("crs:")) return null

        val rawTemp = readNumber(xml, "IncrementalTemperature") ?: readNumber(xml, "Temperature")
        val temp = when {
            rawTemp == null -> 0f
            rawTemp > 1000f -> (((rawTemp - 5500f) / 4500f) * 100f).coerceIn(-100f, 100f)
            else -> rawTemp.coerceIn(-100f, 100f)
        }

        val hsl = ColorMixerState(
            red = readHsl(xml, "Red"),
            orange = readHsl(xml, "Orange"),
            yellow = readHsl(xml, "Yellow"),
            green = readHsl(xml, "Green"),
            aqua = readHsl(xml, "Aqua"),
            blue = readHsl(xml, "Blue"),
            purple = readHsl(xml, "Purple"),
            magenta = readHsl(xml, "Magenta")
        )

        val cal = ColorCalibrationState(
            shadowTint = (readNumber(xml, "ShadowTint") ?: 0f).coerceIn(-100f, 100f),
            redHue = (readNumber(xml, "RedHue") ?: 0f).coerceIn(-100f, 100f),
            redSat = (readNumber(xml, "RedSaturation") ?: 0f).coerceIn(-100f, 100f),
            greenHue = (readNumber(xml, "GreenHue") ?: 0f).coerceIn(-100f, 100f),
            greenSat = (readNumber(xml, "GreenSaturation") ?: 0f).coerceIn(-100f, 100f),
            blueHue = (readNumber(xml, "BlueHue") ?: 0f).coerceIn(-100f, 100f),
            blueSat = (readNumber(xml, "BlueSaturation") ?: 0f).coerceIn(-100f, 100f)
        )

        val master = readCurve(xml, "ToneCurvePV2012") ?: readCurve(xml, "ToneCurve")
        val redC = readCurve(xml, "ToneCurvePV2012Red")
        val greenC = readCurve(xml, "ToneCurvePV2012Green")
        val blueC = readCurve(xml, "ToneCurvePV2012Blue")
        val param = ParametricCurveState(
            highlights = (readNumber(xml, "ParametricHighlights") ?: 0f).coerceIn(-100f, 100f),
            lights = (readNumber(xml, "ParametricLights") ?: 0f).coerceIn(-100f, 100f),
            darks = (readNumber(xml, "ParametricDarks") ?: 0f).coerceIn(-100f, 100f),
            shadows = (readNumber(xml, "ParametricShadows") ?: 0f).coerceIn(-100f, 100f)
        )
        val hasPointCurve = master != null || redC != null || greenC != null || blueC != null
        val defaultCurve = listOf(CurvePoint(0f, 0f), CurvePoint(1f, 1f))
        val toneCurve = ToneCurveState(
            mode = if (!hasPointCurve && param != ParametricCurveState()) CurveMode.PARAMETRIC else CurveMode.POINT,
            master = master ?: defaultCurve,
            red = redC ?: defaultCurve,
            green = greenC ?: defaultCurve,
            blue = blueC ?: defaultCurve,
            parametric = param
        )

        val state = EditState(
            exposure = (readNumber(xml, "Exposure2012") ?: readNumber(xml, "Exposure") ?: 0f).coerceIn(-5f, 5f),
            contrast = (readNumber(xml, "Contrast2012") ?: readNumber(xml, "Contrast") ?: 0f).coerceIn(-100f, 100f),
            highlights = (readNumber(xml, "Highlights2012") ?: 0f).coerceIn(-100f, 100f),
            shadows = (readNumber(xml, "Shadows2012") ?: 0f).coerceIn(-100f, 100f),
            whites = (readNumber(xml, "Whites2012") ?: 0f).coerceIn(-100f, 100f),
            blacks = (readNumber(xml, "Blacks2012") ?: 0f).coerceIn(-100f, 100f),
            toneCurve = toneCurve,
            temp = temp,
            tint = (readNumber(xml, "IncrementalTint") ?: readNumber(xml, "Tint") ?: 0f).coerceIn(-100f, 100f),
            vibrance = (readNumber(xml, "Vibrance") ?: 0f).coerceIn(-100f, 100f),
            saturation = (readNumber(xml, "Saturation") ?: 0f).coerceIn(-100f, 100f),
            colorMixer = hsl,
            colorCalibration = cal,
            texture = (readNumber(xml, "Texture") ?: 0f).coerceIn(-100f, 100f),
            clarity = (readNumber(xml, "Clarity2012") ?: readNumber(xml, "Clarity") ?: 0f).coerceIn(-100f, 100f),
            dehaze = (readNumber(xml, "Dehaze") ?: 0f).coerceIn(-100f, 100f),
            vignetteAmount = (readNumber(xml, "PostCropVignetteAmount") ?: 0f).coerceIn(-100f, 100f),
            vignetteMidpoint = (readNumber(xml, "PostCropVignetteMidpoint") ?: 50f).coerceIn(0f, 100f),
            vignetteFeather = (readNumber(xml, "PostCropVignetteFeather") ?: 55f).coerceIn(0f, 100f),
            grainAmount = (readNumber(xml, "GrainAmount") ?: 0f).coerceIn(0f, 100f),
            grainSize = (readNumber(xml, "GrainSize") ?: 25f).coerceIn(0f, 100f),
            grainRoughness = (readNumber(xml, "GrainFrequency") ?: 50f).coerceIn(0f, 100f),
            sharpenAmount = (readNumber(xml, "Sharpness") ?: 0f).coerceIn(0f, 150f),
            sharpenRadius = (readNumber(xml, "SharpenRadius") ?: 1f).coerceIn(0.5f, 3f),
            sharpenDetail = (readNumber(xml, "SharpenDetail") ?: 25f).coerceIn(0f, 100f),
            sharpenMasking = (readNumber(xml, "SharpenEdgeMasking") ?: 0f).coerceIn(0f, 100f),
            noiseLuminance = (readNumber(xml, "LuminanceSmoothing") ?: 0f).coerceIn(0f, 100f),
            noiseColor = (readNumber(xml, "ColorNoiseReduction") ?: 0f).coerceIn(0f, 100f)
        )

        val name = readPresetName(xml, fallbackName)
        return PresetItem(
            id = "xmp_${UUID.randomUUID()}",
            name = name,
            category = "XMP Impor",
            state = state,
            isBuiltIn = false
        )
    }

    private fun readHsl(xml: String, key: String): HslChannel = HslChannel(
        hue = (readNumber(xml, "HueAdjustment$key") ?: 0f).coerceIn(-100f, 100f),
        saturation = (readNumber(xml, "SaturationAdjustment$key") ?: 0f).coerceIn(-100f, 100f),
        luminance = (readNumber(xml, "LuminanceAdjustment$key") ?: 0f).coerceIn(-100f, 100f)
    )

    private fun readNumber(xml: String, key: String): Float? {
        val attr = Regex("""crs:$key\s*=\s*"([^"]+)"""", RegexOption.IGNORE_CASE).find(xml)
        attr?.groupValues?.getOrNull(1)?.toFloatOrNull()?.let { return it }
        val tag = Regex("""<crs:$key>([^<]+)</crs:$key>""", RegexOption.IGNORE_CASE).find(xml)
        return tag?.groupValues?.getOrNull(1)?.trim()?.toFloatOrNull()
    }

    private fun readCurve(xml: String, tag: String): List<CurvePoint>? {
        val block = Regex("""<crs:$tag>([\s\S]*?)</crs:$tag>""", RegexOption.IGNORE_CASE).find(xml)
            ?.groupValues?.getOrNull(1) ?: return null
        val pts = Regex("""<rdf:li>\s*([0-9.]+)\s*,\s*([0-9.]+)\s*</rdf:li>""", RegexOption.IGNORE_CASE)
            .findAll(block)
            .mapNotNull { m ->
                val x = m.groupValues[1].toFloatOrNull()?.div(255f) ?: return@mapNotNull null
                val y = m.groupValues[2].toFloatOrNull()?.div(255f) ?: return@mapNotNull null
                CurvePoint(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f))
            }
            .sortedBy { it.x }
            .take(16)
            .toList()
        return if (pts.size >= 2) pts else null
    }

    private fun readPresetName(xml: String, fallback: String): String {
        val tag = Regex("""<crs:Name>[\s\S]*?<rdf:li[^>]*>([^<]+)</rdf:li>""", RegexOption.IGNORE_CASE)
            .find(xml)?.groupValues?.getOrNull(1)?.trim()
        if (!tag.isNullOrBlank()) return tag
        val attr = Regex("""crs:Name="([^"]+)"""", RegexOption.IGNORE_CASE)
            .find(xml)?.groupValues?.getOrNull(1)?.trim()
        if (!attr.isNullOrBlank()) return attr
        return fallback.removeSuffix(".xmp").removeSuffix(".XMP").ifBlank { "Preset XMP" }
    }

    fun exportPresetToXmp(preset: PresetItem): String {
        val e = preset.state
        val tempRaw = (e.temp / 100f) * 4500f + 5500f
        return """
            <x:xmpmeta xmlns:x="adobe:ns:meta/" x:xmptk="Adobe XMP Core 7.0-c000 1.000000, 2021/01/01-00:00:00">
             <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#">
              <rdf:Description rdf:about=""
                xmlns:crs="http://ns.adobe.com/camera-raw-settings/1.0/"
                crs:Version="14.0"
                crs:ProcessVersion="11.0"
                crs:Name="${preset.name}"
                crs:Exposure2012="${e.exposure}"
                crs:Contrast2012="${e.contrast}"
                crs:Highlights2012="${e.highlights}"
                crs:Shadows2012="${e.shadows}"
                crs:Whites2012="${e.whites}"
                crs:Blacks2012="${e.blacks}"
                crs:Temperature="$tempRaw"
                crs:Tint="${e.tint}"
                crs:Vibrance="${e.vibrance}"
                crs:Saturation="${e.saturation}"
                crs:Texture="${e.texture}"
                crs:Clarity2012="${e.clarity}"
                crs:Dehaze="${e.dehaze}"
                crs:PostCropVignetteAmount="${e.vignetteAmount}"
                crs:GrainAmount="${e.grainAmount}"
                crs:Sharpness="${e.sharpenAmount}"
                crs:LuminanceSmoothing="${e.noiseLuminance}"
                crs:ColorNoiseReduction="${e.noiseColor}"/>
             </rdf:RDF>
            </x:xmpmeta>
        """.trimIndent()
    }
}

