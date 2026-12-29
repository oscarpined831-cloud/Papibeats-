package com.genesis.papibeats.audio

import android.content.Context
import org.json.JSONObject

enum class EqFilterType(val code: String, val nativeId: Int) {
    BYPASS("BYPASS", 0),
    PK("PK", 1),
    LSC("LSC", 2),
    HSC("HSC", 3),
    HPF("HPF", 4),
    LPF("LPF", 5),
    BPF("BPF", 6);

    companion object {
        fun fromCode(code: String): EqFilterType =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: PK
    }
}

data class EqBand(
    val type: EqFilterType,
    val freqHz: Float,
    val gainDb: Float,
    val q: Float
)

data class AutoEqProfile(
    val id: String,
    val name: String,
    val brand: String,
    val category: String,
    val preampDb: Float,
    val speakerSim: Boolean = false,
    val hpfHz: Float = 62f,
    val harmonicMix: Float = 0.55f,
    val bands: List<EqBand>
)

class AutoEqRepository(private val context: Context) {

    fun loadProfiles(): List<AutoEqProfile> {
        val raw = context.assets.open("autoeq_profiles_v2.json").bufferedReader().use { it.readText() }
        val root = JSONObject(raw)
        val arr = root.getJSONArray("profiles")
        val list = ArrayList<AutoEqProfile>(arr.length())

        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val bandsJson = obj.getJSONArray("bands")
            val bands = ArrayList<EqBand>(bandsJson.length())
            for (b in 0 until bandsJson.length()) {
                val bObj = bandsJson.getJSONObject(b)
                bands.add(
                    EqBand(
                        type = EqFilterType.fromCode(bObj.getString("type")),
                        freqHz = bObj.getDouble("freq").toFloat(),
                        gainDb = bObj.getDouble("gain").toFloat(),
                        q = bObj.getDouble("q").toFloat()
                    )
                )
            }
            list.add(
                AutoEqProfile(
                    id = obj.getString("id"),
                    name = obj.getString("name"),
                    brand = obj.getString("brand"),
                    category = obj.getString("category"),
                    preampDb = obj.getDouble("preampDb").toFloat(),
                    speakerSim = obj.optBoolean("speakerSim", false),
                    hpfHz = obj.optDouble("hpfHz", 62.0).toFloat(),
                    harmonicMix = obj.optDouble("harmonicMix", 0.55).toFloat(),
                    bands = bands
                )
            )
        }
        return list
    }
}
