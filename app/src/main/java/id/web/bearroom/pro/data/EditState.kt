package id.web.bearroom.pro.data

import kotlinx.serialization.Serializable

@Serializable
data class CurvePoint(val x: Float, val y: Float)

@Serializable
enum class CurveMode { POINT, PARAMETRIC }

@Serializable
data class ParametricCurveState(
    val highlights: Float = 0f, // -100..100
    val lights: Float = 0f,     // -100..100
    val darks: Float = 0f,      // -100..100
    val shadows: Float = 0f     // -100..100
)

@Serializable
data class ToneCurveState(
    val mode: CurveMode = CurveMode.POINT,
    val master: List<CurvePoint> = listOf(CurvePoint(0f, 0f), CurvePoint(1f, 1f)),
    val red: List<CurvePoint> = listOf(CurvePoint(0f, 0f), CurvePoint(1f, 1f)),
    val green: List<CurvePoint> = listOf(CurvePoint(0f, 0f), CurvePoint(1f, 1f)),
    val blue: List<CurvePoint> = listOf(CurvePoint(0f, 0f), CurvePoint(1f, 1f)),
    val parametric: ParametricCurveState = ParametricCurveState()
)

@Serializable
data class HslChannel(
    val hue: Float = 0f,        // -100..100
    val saturation: Float = 0f, // -100..100
    val luminance: Float = 0f   // -100..100
)

@Serializable
data class ColorMixerState(
    val isBlackAndWhite: Boolean = false,
    val red: HslChannel = HslChannel(),
    val orange: HslChannel = HslChannel(),
    val yellow: HslChannel = HslChannel(),
    val green: HslChannel = HslChannel(),
    val aqua: HslChannel = HslChannel(),
    val blue: HslChannel = HslChannel(),
    val purple: HslChannel = HslChannel(),
    val magenta: HslChannel = HslChannel()
) {
    fun asArray(): List<HslChannel> =
        listOf(red, orange, yellow, green, aqua, blue, purple, magenta)

    fun updated(index: Int, channel: HslChannel): ColorMixerState = when (index) {
        0 -> copy(red = channel)
        1 -> copy(orange = channel)
        2 -> copy(yellow = channel)
        3 -> copy(green = channel)
        4 -> copy(aqua = channel)
        5 -> copy(blue = channel)
        6 -> copy(purple = channel)
        else -> copy(magenta = channel)
    }
}

@Serializable
data class ColorWheel(
    val hue: Float = 0f,        // 0..360
    val saturation: Float = 0f, // 0..100
    val luminance: Float = 0f   // -100..100
)

@Serializable
data class ColorGradingState(
    val shadows: ColorWheel = ColorWheel(),
    val midtones: ColorWheel = ColorWheel(),
    val highlights: ColorWheel = ColorWheel(),
    val global: ColorWheel = ColorWheel(),
    val blending: Float = 50f,  // 0..100
    val balance: Float = 0f     // -100..100
)

@Serializable
data class ColorCalibrationState(
    val shadowTint: Float = 0f, // -100..100
    val redHue: Float = 0f,     // -100..100
    val redSat: Float = 0f,     // -100..100
    val greenHue: Float = 0f,   // -100..100
    val greenSat: Float = 0f,   // -100..100
    val blueHue: Float = 0f,    // -100..100
    val blueSat: Float = 0f     // -100..100
)

@Serializable
data class CornerQuad(
    val tlX: Float = 0f,
    val tlY: Float = 0f,
    val trX: Float = 1f,
    val trY: Float = 0f,
    val brX: Float = 1f,
    val brY: Float = 1f,
    val blX: Float = 0f,
    val blY: Float = 1f
)

@Serializable
data class TextLayer(
    val id: String,
    val text: String = "Sunmori 2026",
    val x: Float = 0.5f,
    val y: Float = 0.82f,
    val fontSize: Float = 42f,
    val colorHex: Long = 0xFFF4F4F5,
    val fontFamily: String = "sans",
    val bold: Boolean = true,
    val opacity: Float = 95f,
    val rotationDeg: Float = 0f,
    val shadow: Boolean = true
)

@Serializable
enum class MaskType { BRUSH, LINEAR, RADIAL, OBJECT, LUMA_RANGE, COLOR_RANGE }

@Serializable
enum class MaskOperation(val label: String, val symbol: String) {
    ADD("Tambahkan", "+"),
    SUBTRACT("Kecualikan", "-"),
    INTERSECT("Irisan", "∩")
}

@Serializable
enum class DetectedObjectType(val label: String) {
    FULL_SUBJECT("Subjek Utuh"),
    MOTORCYCLE("Sepeda Motor Saja"),
    PERSON("Pengendara / Orang"),
    BACKGROUND("Latar Belakang"),
    SKY("Langit"),
    TAP_SELECT("Pilih via Sentuhan")
}

@Serializable
data class MaskComponent(
    val id: String,
    val label: String,
    val operation: MaskOperation = MaskOperation.ADD,
    val objectType: DetectedObjectType? = null,
    val centerX: Float = 0.5f,
    val centerY: Float = 0.5f,
    val radiusX: Float = 0.25f,
    val radiusY: Float = 0.22f
)

@Serializable
data class MaskPoint(val x: Float, val y: Float, val radius: Float = 0.08f, val pressure: Float = 1f)

@Serializable
data class MaskAdjustments(
    val exposure: Float = 0f,
    val contrast: Float = 0f,
    val highlights: Float = 0f,
    val shadows: Float = 0f,
    val whites: Float = 0f,
    val blacks: Float = 0f,
    val temp: Float = 0f,
    val tint: Float = 0f,
    val saturation: Float = 0f,
    val hue: Float = 0f,
    val texture: Float = 0f,
    val clarity: Float = 0f,
    val dehaze: Float = 0f,
    val sharpness: Float = 0f,
    val noiseReduction: Float = 0f
)

@Serializable
data class MaskLayer(
    val id: String,
    val name: String,
    val type: MaskType,
    val operation: MaskOperation = MaskOperation.ADD,
    val objectType: DetectedObjectType? = null,
    val components: List<MaskComponent> = emptyList(),
    val inverted: Boolean = false,
    val visible: Boolean = true,
    // Geometry normalized [0..1]
    val centerX: Float = 0.5f,
    val centerY: Float = 0.5f,
    val radiusX: Float = 0.28f,
    val radiusY: Float = 0.22f,
    val rotationDeg: Float = 0f,
    val feather: Float = 50f,       // 0..100
    val flow: Float = 80f,          // 0..100
    val autoMask: Boolean = true,
    val startX: Float = 0.5f,
    val startY: Float = 0.2f,
    val endX: Float = 0.5f,
    val endY: Float = 0.6f,
    // Rentang Luminans & Warna
    val lumaMin: Float = 0.25f,     // 0..1
    val lumaMax: Float = 0.85f,     // 0..1
    val colorHue: Float = 200f,     // 0..360
    val colorRange: Float = 36f,    // 5..120
    val strokes: List<MaskPoint> = emptyList(),
    val adjustments: MaskAdjustments = MaskAdjustments()
)

@Serializable
enum class LensBlurMode { OFF, RADIAL, TILT_SHIFT, AUTO_SUBJECT }

@Serializable
data class LensBlurState(
    val mode: LensBlurMode = LensBlurMode.OFF,
    val amount: Float = 0f,        // 0..100
    val bokehBoost: Float = 35f,   // 0..100
    val feather: Float = 45f,      // 0..100
    val focusX: Float = 0.5f,
    val focusY: Float = 0.5f,
    val focusRadiusX: Float = 0.26f,
    val focusRadiusY: Float = 0.26f,
    val tiltAngleDeg: Float = 0f,
    val bokehShape: Int = 0,       // 0=Bulat, 1=Poligon, 2=Swirl Cat's Eye
    val visualizeDepth: Boolean = false,
    val subjectType: DetectedObjectType = DetectedObjectType.FULL_SUBJECT
)

@Serializable
enum class AspectRatioOption(val label: String, val ratio: Float?) {
    ORIGINAL("Asli", null),
    FREE("Bebas", null),
    R1_1("1:1", 1f),
    R4_5("4:5", 4f / 5f),
    R3_2("3:2", 3f / 2f),
    R16_9("16:9", 16f / 9f),
    R9_16("9:16", 9f / 16f)
}

@Serializable
data class CropState(
    val quarterTurns: Int = 0,        // 0, 1, 2, 3 (putar 90° searah jarum jam)
    val rotationDeg: Float = 0f,      // -45..45
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val aspectRatio: AspectRatioOption = AspectRatioOption.ORIGINAL,
    val perspectiveVertical: Float = 0f,   // -100..100
    val perspectiveHorizontal: Float = 0f, // -100..100
    val useQuadTransform: Boolean = false,
    val quad: CornerQuad = CornerQuad(),
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f,
    val zoom: Float = 1f,       // 1.0..5.0
    val panX: Float = 0f,       // -1..1
    val panY: Float = 0f        // -1..1
)

@Serializable
data class EditState(
    // Cahaya
    val exposure: Float = 0f,        // -5.0..+5.0 EV
    val contrast: Float = 0f,        // -100..100
    val highlights: Float = 0f,      // -100..100
    val shadows: Float = 0f,         // -100..100
    val whites: Float = 0f,          // -100..100
    val blacks: Float = 0f,          // -100..100
    val toneCurve: ToneCurveState = ToneCurveState(),

    // Warna
    val temp: Float = 0f,            // -100..100
    val tint: Float = 0f,            // -100..100
    val vibrance: Float = 0f,        // -100..100
    val saturation: Float = 0f,      // -100..100
    val colorMixer: ColorMixerState = ColorMixerState(),
    val colorGrading: ColorGradingState = ColorGradingState(),
    val colorCalibration: ColorCalibrationState = ColorCalibrationState(),

    // Efek
    val texture: Float = 0f,         // -100..100
    val clarity: Float = 0f,         // -100..100
    val dehaze: Float = 0f,          // -100..100
    val vignetteAmount: Float = 0f,  // -100..100
    val vignetteMidpoint: Float = 50f,
    val vignetteRoundness: Float = 0f,
    val vignetteFeather: Float = 55f,
    val vignetteHighlights: Float = 0f,
    val grainAmount: Float = 0f,     // 0..100
    val grainSize: Float = 25f,      // 0..100
    val grainRoughness: Float = 50f, // 0..100

    // Optik
    val lensDistortion: Float = 0f,  // -100..100
    val lensVignette: Float = 0f,    // -100..100
    val chromaticAberration: Boolean = false,

    // Detail
    val sharpenAmount: Float = 0f,   // 0..150
    val sharpenRadius: Float = 1.0f, // 0.5..3.0
    val sharpenDetail: Float = 25f,  // 0..100
    val sharpenMasking: Float = 0f,  // 0..100
    val noiseLuminance: Float = 0f,  // 0..100
    val noiseDetail: Float = 50f,    // 0..100
    val noiseContrast: Float = 0f,   // 0..100
    val noiseColor: Float = 0f,      // 0..100

    // Masking Lokal, Blur Lensa, Potong, & Lapisan Teks Bebas
    val masks: List<MaskLayer> = emptyList(),
    val lensBlur: LensBlurState = LensBlurState(),
    val crop: CropState = CropState(),
    val textLayers: List<TextLayer> = emptyList(),
    val inpaintVersion: Int = 0,

    // Bokeh Pro (pass terpisah). Radius dalam px pada lebar acuan 1080.
    val lensBlurRadius: Float = 0f,     // 0..30
    val lensFocalDepth: Float = 1.0f,   // 0..1 (1 = subjek/dekat)
    val lensFocusRange: Float = 0.2f,   // 0.05..0.5
    val lensBokehBoost: Float = 0.8f    // 0..2
) {
    fun hasEdits(): Boolean = this != EditState()
}

@Serializable
data class SyncSelection(
    val light: Boolean = true,
    val toneCurve: Boolean = true,
    val color: Boolean = true,
    val colorMixerAndGrading: Boolean = true,
    val effects: Boolean = true,
    val detail: Boolean = true,
    val masking: Boolean = false,
    val lensBlur: Boolean = false,
    val opticsAndCrop: Boolean = false
) {
    fun applyFrom(source: EditState, target: EditState): EditState {
        var result = target
        if (light) {
            result = result.copy(
                exposure = source.exposure,
                contrast = source.contrast,
                highlights = source.highlights,
                shadows = source.shadows,
                whites = source.whites,
                blacks = source.blacks
            )
        }
        if (toneCurve) {
            result = result.copy(toneCurve = source.toneCurve)
        }
        if (color) {
            result = result.copy(
                temp = source.temp,
                tint = source.tint,
                vibrance = source.vibrance,
                saturation = source.saturation
            )
        }
        if (colorMixerAndGrading) {
            result = result.copy(
                colorMixer = source.colorMixer,
                colorGrading = source.colorGrading,
                colorCalibration = source.colorCalibration
            )
        }
        if (effects) {
            result = result.copy(
                texture = source.texture,
                clarity = source.clarity,
                dehaze = source.dehaze,
                vignetteAmount = source.vignetteAmount,
                vignetteMidpoint = source.vignetteMidpoint,
                vignetteRoundness = source.vignetteRoundness,
                vignetteFeather = source.vignetteFeather,
                vignetteHighlights = source.vignetteHighlights,
                grainAmount = source.grainAmount,
                grainSize = source.grainSize,
                grainRoughness = source.grainRoughness
            )
        }
        if (detail) {
            result = result.copy(
                sharpenAmount = source.sharpenAmount,
                sharpenRadius = source.sharpenRadius,
                sharpenDetail = source.sharpenDetail,
                sharpenMasking = source.sharpenMasking,
                noiseLuminance = source.noiseLuminance,
                noiseDetail = source.noiseDetail,
                noiseContrast = source.noiseContrast,
                noiseColor = source.noiseColor
            )
        }
        if (masking) {
            result = result.copy(masks = source.masks)
        }
        if (lensBlur) {
            result = result.copy(
                lensBlur = source.lensBlur,
                lensBlurRadius = source.lensBlurRadius,
                lensFocalDepth = source.lensFocalDepth,
                lensFocusRange = source.lensFocusRange,
                lensBokehBoost = source.lensBokehBoost
            )
        }
        if (opticsAndCrop) {
            result = result.copy(
                lensDistortion = source.lensDistortion,
                lensVignette = source.lensVignette,
                chromaticAberration = source.chromaticAberration,
                crop = source.crop
            )
        }
        return result
    }
}

@Serializable
enum class ExportFormat(val extension: String, val mimeType: String, val label: String) {
    JPEG("jpg", "image/jpeg", "JPEG"),
    WEBP("webp", "image/webp", "WebP"),
    PNG("png", "image/png", "PNG Tanpa Kompresi")
}

@Serializable
enum class WatermarkMode(val label: String) {
    NONE("Tanpa"),
    TEXT("Teks"),
    LOGO("Logo PNG"),
    TEXT_AND_LOGO("Teks + Logo")
}

@Serializable
enum class WatermarkPosition {
    TOP_LEFT, TOP_CENTER, TOP_RIGHT,
    CENTER_LEFT, CENTER, CENTER_RIGHT,
    BOTTOM_LEFT, BOTTOM_CENTER, BOTTOM_RIGHT,
    TILE_DIAGONAL
}

@Serializable
data class WatermarkConfig(
    val id: String = "default",
    val presetName: String = "Bawaan",
    val mode: WatermarkMode = WatermarkMode.NONE,
    val text: String = "© BearRoom Pro",
    val fontFamily: String = "sans",
    val textColorHex: Long = 0xFFFFFFFF,
    val dropShadow: Boolean = true,
    val logoUri: String? = null,
    val position: WatermarkPosition = WatermarkPosition.BOTTOM_RIGHT,
    val sizePercent: Float = 16f,    // 5..45
    val marginPercent: Float = 4f,   // 0..15
    val opacityPercent: Float = 82f  // 10..100
)

@Serializable
enum class ColorSpaceOption(val label: String) {
    SRGB("sRGB"),
    DISPLAY_P3("Display P3")
}

@Serializable
enum class ExportSizePreset(val label: String) {
    MASTER("Resolusi Penuh"),
    IG_4_5("IG 4:5"),
    STORY_9_16("Story 9:16"),
    WA_LIGHT("WA Ringan"),
    CUSTOM("Kustom")
}

@Serializable
enum class ExportTargetMode {
    SELECTED,
    PICKED
}

@Serializable
enum class GridFitMode(val label: String) {
    CROP("Crop (Penuh)"),
    FIT("Fit (Rasio Asli)")
}

@Serializable
data class ExportSettings(
    val originalResolution: Boolean = true,
    val customLongEdgePx: Int = 2048,
    val sizePreset: ExportSizePreset = ExportSizePreset.MASTER,
    val format: ExportFormat = ExportFormat.JPEG,
    val quality: Int = 100,          // 50..100 (Default Master 100%)
    val colorSpace: ColorSpaceOption = ColorSpaceOption.SRGB,
    val filenameTemplate: String = "{NAMA}",
    val useAutoRename: Boolean = false,
    val autoRenamePrefix: String = "BearRoom",
    val autoRenameStart: Int = 1,
    val autoRenamePadding: Int = 3,
    val outputSubfolder: String = "BearRoomPro",
    val outputTreeUri: String? = null,
    val thermalCooldownEnabled: Boolean = false,
    val thermalCooldownEvery: Int = 25,
    val thermalCooldownMs: Int = 350,
    val preserveExif: Boolean = true,
    val watermark: WatermarkConfig = WatermarkConfig()
)

@Serializable
data class PresetItem(
    val id: String,
    val name: String,
    val category: String,
    val state: EditState,
    val isBuiltIn: Boolean = true
)

@Serializable
enum class PhotoFlag(val label: String) {
    NONE("Netral"),
    PICK("Dipilih"),
    REJECT("Ditolak")
}

@Serializable
enum class WorkspaceSortBy(val label: String) {
    IMPORT_DESC("Terbaru"),
    IMPORT_ASC("Terlama"),
    NAME_ASC("Nama A–Z"),
    NAME_DESC("Nama Z–A"),
    RATING_DESC("Bintang Tertinggi"),
    EDITED_FIRST("Sudah Diedit")
}

@Serializable
enum class WorkspaceFilter(val label: String) {
    ALL("Semua"),
    EDITED("Diedit"),
    UNEDITED("Belum"),
    PICKED("Pick"),
    REJECTED("Ditolak"),
    RATED("Berbintang"),
    BLURRY("Buram"),
    CROPPED("Terpotong")
}

@Serializable
enum class AiEngineMode(val label: String) {
    OFFLINE("Offline (MI-GAN & YOLO)"),
    ONLINE("Online (Gemini & Cloudflare)")
}

@Serializable
data class HistoryEntry(
    val label: String,
    val state: EditState,
    val timestamp: Long = System.currentTimeMillis()
)
