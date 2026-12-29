package com.canlialtyazi.app

import java.util.Locale

/** Konuşma kaydını SRT video altyazısına çevirir (masaüstündeki masaustu/src/srt.ts ile aynı kurallar). */
object Srt {
    data class Kayit(val metin: String, val bas: Long, val son: Long)

    private const val EN_UZUN = 84      // bir altyazıdaki en çok harf (2 satır × 42)
    private const val EN_AZ_MS = 1000L

    fun zaman(ms: Long): String {
        val n = maxOf(0L, ms)
        return String.format(Locale.ROOT, "%02d:%02d:%02d,%03d", n / 3_600_000, n / 60_000 % 60, n / 1000 % 60, n % 1000)
    }

    /** Metni kelime ortasından bölmeden en çok EN_UZUN harflik parçalara ayırır. */
    private fun bol(metin: String): List<String> {
        val parcalar = ArrayList<String>()
        var s = ""
        for (k in metin.split(Regex("\\s+")).filter { it.isNotEmpty() }) {
            if (s.isNotEmpty() && s.length + 1 + k.length > EN_UZUN) { parcalar.add(s); s = k }
            else s = if (s.isEmpty()) k else "$s $k"
        }
        if (s.isNotEmpty()) parcalar.add(s)
        return parcalar
    }

    /** Uzun altyazı iki dengeli satıra bölünür. */
    private fun ikiSatir(metin: String): String {
        if (metin.length <= 42) return metin
        val en = metin.indices.filter { metin[it] == ' ' }.minByOrNull { kotlin.math.abs(2 * it - metin.length) } ?: return metin
        return metin.substring(0, en) + "\n" + metin.substring(en + 1)
    }

    /** baslangic: Başlat'a basılan an (videonun sıfır noktası). */
    fun yap(kayitlar: List<Kayit>, baslangic: Long): String {
        val satirlar = kayitlar.filter { it.metin.isNotBlank() }.sortedBy { it.bas }
        if (satirlar.isEmpty()) return ""
        val sifir = minOf(baslangic, satirlar[0].bas)
        val sb = StringBuilder()
        var no = 0
        satirlar.forEachIndexed { i, k ->
            // sonraki cümlenin üstüne binmesin
            val sonraki = satirlar.getOrNull(i + 1)?.bas ?: Long.MAX_VALUE
            val son = maxOf(k.bas + 1, minOf(maxOf(k.son, k.bas + EN_AZ_MS), sonraki))
            val parcalar = bol(k.metin)
            val toplam = parcalar.sumOf { it.length }
            var gecen = 0
            for (p in parcalar) {
                val b = k.bas + (son - k.bas) * gecen / toplam
                gecen += p.length
                val e = k.bas + (son - k.bas) * gecen / toplam
                if (no > 0) sb.append("\n")
                sb.append(++no).append("\n").append(zaman(b - sifir)).append(" --> ").append(zaman(e - sifir))
                    .append("\n").append(ikiSatir(p)).append("\n")
            }
        }
        return sb.toString()
    }
}
