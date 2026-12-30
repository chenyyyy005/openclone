package dev.bill.openclone

import org.json.JSONObject
import kotlin.random.Random

/**
 * Per-clone Java-layer device spoof profile applied before the cloned app's
 * `Application.onCreate()`. Only public `android.os.Build` string fields and
 * JVM `http.agent` are touched; crash-prone fields like `SDK_INT` and ABIs are
 * intentionally never altered.
 */
data class DeviceSpoofProfile(
    val presetId: String,
    val displayName: String,
    val brand: String,
    val manufacturer: String,
    val model: String,
    val device: String,
    val product: String = device,
    val board: String = device,
    val hardware: String = "qcom",
    val fingerprint: String = "",
    val display: String = "",
    val buildId: String = "",
    val tags: String = "release-keys",
    val type: String = "user",
) {
    fun isEffective(): Boolean =
        brand.isNotBlank() || manufacturer.isNotBlank() || model.isNotBlank() || device.isNotBlank()

    fun summaryLabel(): String = displayName.trim().ifEmpty {
        listOf(brand.trim(), model.trim())
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString(" ")
            .ifEmpty { device.trim() }
    }

    fun toPropertiesMap(): LinkedHashMap<String, String> {
        val map = LinkedHashMap<String, String>()
        putIfNotBlank(map, "brand", brand)
        putIfNotBlank(map, "manufacturer", manufacturer)
        putIfNotBlank(map, "model", model)
        putIfNotBlank(map, "device", device)
        putIfNotBlank(map, "product", product.ifBlank { device })
        putIfNotBlank(map, "board", board.ifBlank { device })
        putIfNotBlank(map, "hardware", hardware)
        val resolvedFingerprint = fingerprint.ifBlank { synthesizeFingerprint() }
        putIfNotBlank(map, "fingerprint", resolvedFingerprint)
        putIfNotBlank(map, "display", display.ifBlank { buildId })
        putIfNotBlank(map, "build_id", buildId)
        putIfNotBlank(map, "tags", tags)
        putIfNotBlank(map, "type", type)
        return map
    }

    fun toJson(): String = JSONObject().apply {
        put("presetId", presetId)
        put("displayName", displayName)
        put("brand", brand)
        put("manufacturer", manufacturer)
        put("model", model)
        put("device", device)
        put("product", product)
        put("board", board)
        put("hardware", hardware)
        put("fingerprint", fingerprint)
        put("display", display)
        put("buildId", buildId)
        put("tags", tags)
        put("type", type)
    }.toString()

    private fun synthesizeFingerprint(): String {
        val b = sanitizeToken(brand.ifBlank { manufacturer }).ifEmpty { "generic" }
        val d = sanitizeToken(device.ifBlank { model }).ifEmpty { "device" }
        val p = sanitizeToken(product.ifBlank { d }).ifEmpty { d }
        val id = sanitizeToken(buildId).ifEmpty { "AP3A.240905.015" }
        return "$b/$p/$d:15/$id/1001:user/release-keys"
    }

    companion object {
        const val PRESET_RANDOM = "random"
        const val PRESET_CUSTOM = "custom"

        fun custom(
            brand: String,
            manufacturer: String,
            model: String,
            device: String,
            fingerprint: String = "",
        ): DeviceSpoofProfile {
            val cleanBrand = brand.trim()
            val cleanManufacturer = manufacturer.trim().ifEmpty { cleanBrand }
            val cleanModel = model.trim()
            val cleanDevice = device.trim().ifEmpty { sanitizeToken(cleanModel) }
            val label = listOf(cleanBrand, cleanModel)
                .filter { it.isNotEmpty() }
                .distinct()
                .joinToString(" ")
                .ifEmpty { cleanDevice }
            return DeviceSpoofProfile(
                presetId = PRESET_CUSTOM,
                displayName = label,
                brand = cleanBrand,
                manufacturer = cleanManufacturer,
                model = cleanModel,
                device = cleanDevice,
                product = cleanDevice,
                board = cleanDevice,
                hardware = "qcom",
                fingerprint = fingerprint.trim(),
                buildId = "AP3A.240905.015",
            )
        }

        fun fromJson(raw: String?): DeviceSpoofProfile? {
            if (raw.isNullOrBlank()) return null
            return runCatching {
                val obj = JSONObject(raw)
                DeviceSpoofProfile(
                    presetId = obj.optString("presetId", PRESET_CUSTOM),
                    displayName = obj.optString("displayName"),
                    brand = obj.optString("brand"),
                    manufacturer = obj.optString("manufacturer"),
                    model = obj.optString("model"),
                    device = obj.optString("device"),
                    product = obj.optString("product"),
                    board = obj.optString("board"),
                    hardware = obj.optString("hardware", "qcom"),
                    fingerprint = obj.optString("fingerprint"),
                    display = obj.optString("display"),
                    buildId = obj.optString("buildId"),
                    tags = obj.optString("tags", "release-keys"),
                    type = obj.optString("type", "user"),
                ).takeIf { it.isEffective() }
            }.getOrNull()
        }

        private fun putIfNotBlank(map: MutableMap<String, String>, key: String, value: String) {
            val trimmed = value.trim()
            if (trimmed.isNotEmpty()) {
                map[key] = trimmed
            }
        }

        private fun sanitizeToken(raw: String): String =
            raw.trim()
                .replace(Regex("""[^A-Za-z0-9._-]+"""), "_")
                .trim('_')
                .take(32)
    }
}

object DeviceSpoofPresets {

    val ALL: List<DeviceSpoofProfile> = listOf(
        DeviceSpoofProfile(
            presetId = "xiaomi_15_ultra",
            displayName = "Xiaomi 15 Ultra",
            brand = "Xiaomi",
            manufacturer = "Xiaomi",
            model = "25010PN30C",
            device = "xuanyuan",
            product = "xuanyuan",
            board = "sun",
            hardware = "qcom",
            buildId = "AQ3A.240812.002",
            display = "OS2.0.104.0.VOACNXM",
            fingerprint = "Xiaomi/xuanyuan/xuanyuan:15/AQ3A.240812.002/OS2.0.104.0.VOACNXM:user/release-keys",
        ),
        DeviceSpoofProfile(
            presetId = "huawei_mate_70_pro",
            displayName = "HUAWEI Mate 70 Pro",
            brand = "HUAWEI",
            manufacturer = "HUAWEI",
            model = "PLR-AL00",
            device = "HWPLR",
            product = "PLR-AL00",
            board = "PLR",
            hardware = "kirin9020",
            buildId = "HUAWEIPLR-AL00",
            display = "PLR-AL00 4.3.0.130(C00E130R4P2)",
            fingerprint = "HUAWEI/PLR-AL00/HWPLR:12/HUAWEIPLR-AL00/104.3.0.130C00:user/release-keys",
        ),
        DeviceSpoofProfile(
            presetId = "samsung_s25_ultra",
            displayName = "Galaxy S25 Ultra",
            brand = "samsung",
            manufacturer = "samsung",
            model = "SM-S9380",
            device = "pa3q",
            product = "pa3qzcx",
            board = "sun",
            hardware = "qcom",
            buildId = "AP3A.240905.015.A2",
            display = "AP3A.240905.015.A2.S9380ZCU1AYB3",
            fingerprint = "samsung/pa3qzcx/pa3q:15/AP3A.240905.015.A2/S9380ZCU1AYB3:user/release-keys",
        ),
        DeviceSpoofProfile(
            presetId = "pixel_9_pro",
            displayName = "Pixel 9 Pro",
            brand = "google",
            manufacturer = "Google",
            model = "Pixel 9 Pro",
            device = "caiman",
            product = "caiman",
            board = "caiman",
            hardware = "caiman",
            buildId = "AP4A.250105.002",
            display = "AP4A.250105.002",
            fingerprint = "google/caiman/caiman:15/AP4A.250105.002/12701944:user/release-keys",
        ),
        DeviceSpoofProfile(
            presetId = "oppo_find_x8_pro",
            displayName = "OPPO Find X8 Pro",
            brand = "OPPO",
            manufacturer = "OPPO",
            model = "PKC110",
            device = "OP5D0DL1",
            product = "PKC110",
            board = "mt6991",
            hardware = "mt6991",
            buildId = "AP3A.240617.008",
            display = "PKC110_15.0.0.401(CN01)",
            fingerprint = "OPPO/PKC110/OP5D0DL1:15/AP3A.240617.008/V.1c2b8f0-1:user/release-keys",
        ),
        DeviceSpoofProfile(
            presetId = "vivo_x200_pro",
            displayName = "vivo X200 Pro",
            brand = "vivo",
            manufacturer = "vivo",
            model = "V2405A",
            device = "PD2405",
            product = "PD2405",
            board = "mt6991",
            hardware = "mt6991",
            buildId = "AP3A.240905.015.A2",
            display = "PD2405_A_15.0.18.21.W10",
            fingerprint = "vivo/PD2405/PD2405:15/AP3A.240905.015.A2/compiler12011200:user/release-keys",
        ),
        DeviceSpoofProfile(
            presetId = "oneplus_13",
            displayName = "OnePlus 13",
            brand = "OnePlus",
            manufacturer = "OnePlus",
            model = "PJZ110",
            device = "OP5D55L1",
            product = "PJZ110",
            board = "sun",
            hardware = "qcom",
            buildId = "AP3A.240617.008",
            display = "PJZ110_15.0.0.405(CN01)",
            fingerprint = "OnePlus/PJZ110/OP5D55L1:15/AP3A.240617.008/V.1d4e6f1-1:user/release-keys",
        ),
        DeviceSpoofProfile(
            presetId = "rog_phone_9",
            displayName = "ROG Phone 9 Pro",
            brand = "asus",
            manufacturer = "asus",
            model = "ASUS_AI2501",
            device = "AI2501",
            product = "CN_AI2501",
            board = "sun",
            hardware = "qcom",
            buildId = "AQ3A.240812.002",
            display = "AQ3A.240812.002.WW_Phone-35.1810.1810.214",
            fingerprint = "asus/CN_AI2501/AI2501:15/AQ3A.240812.002/35.1810.1810.214:user/release-keys",
        ),
    )

    fun byId(id: String?): DeviceSpoofProfile? = ALL.firstOrNull { it.presetId == id }

    fun random(random: Random = Random.Default): DeviceSpoofProfile =
        ALL[random.nextInt(ALL.size)]

    /**
     * Picks [count] profiles for multi-clone batching by cycling through a
     * shuffled copy of [ALL], ensuring the first `ALL.size` clones never collide.
     */
    fun pickBatchProfiles(count: Int, random: Random = Random.Default): List<DeviceSpoofProfile> {
        if (count <= 0) return emptyList()
        val shuffled = ALL.shuffled(random)
        return List(count) { idx -> shuffled[idx % shuffled.size] }
    }
}
