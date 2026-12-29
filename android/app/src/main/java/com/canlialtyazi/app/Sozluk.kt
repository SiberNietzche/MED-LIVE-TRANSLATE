package com.canlialtyazi.app

/**
 * Özel isim sözlüğü (masaüstündeki canli_altyazi/sozluk.py ile aynı kurallar). Kullanıcı satır satır yazar:
 *   Hewlêr = Erbil     konuşmada "Hewlêr" geçerse çeviride "Erbil" kullanılır
 *   Seyfi Polat        (= yok) isim olduğu gibi kalır; yazım düzeltme dokunmaz
 * Soldaki, KONUŞULAN dildeki yazılıştır. İsim çeviriden önce değiştirilir; ekrandaki orijinal metin değişmez.
 */
class Sozluk(metin: String) {
    val terimler: Map<String, String> = oku(metin)

    /** Yazım düzeltmenin dokunmayacağı tek tek kelimeler (Kurmancî küçük harfle). */
    val koru: Set<String> = terimler.keys.flatMap { it.split(' ') }.map { Kurmanci.kucuk(it) }.toSet()

    // uzun terim önce: "Hewlêr Kevn" varken "Hewlêr" onun içinde eşleşmesin
    private val sirali = terimler.entries.sortedByDescending { it.key.length }.map { it.key to it.value }
    private val desenler = HashMap<String, Regex>()

    private fun desen(dil: String) = desenler.getOrPut(dil) {
        Regex(sirali.joinToString("|") { (t, _) ->
            "(?<!$HARF)(${kalip(t)})${if (dil == "kmr" && t.length >= 4) KMR_EK else ""}(?!$HARF)"
        }, RegexOption.IGNORE_CASE)
    }

    /** Çevrilecek metinde terimleri karşılıklarıyla değiştirir (tek geçiş: sonuç yeniden taranmaz). */
    @Synchronized
    fun uygula(metin: String, dil: String): String {
        if (sirali.isEmpty() || metin.isEmpty()) return metin
        return desen(dil).replace(metin) { m ->
            val (terim, karsilik) = sirali[(1..sirali.size).first { m.groups[it] != null } - 1]
            // karşılık verilmemişse ek de korunur (söylendiği gibi kalır)
            if (karsilik == terim) m.value else karsilik
        }
    }

    companion object {
        private const val EN_COK = 300
        private const val HARF = "[\\p{L}\\p{M}\\p{N}_]"
        private const val KMR_EK = "(?:yê|ya|yên|yan|ên|an|ê|a|î)?"  // Kurmancî çekim ekleri (4+ harfli isimlerde)
        private val BOSLUK = Regex("\\s+")

        fun oku(metin: String): Map<String, String> {
            val sonuc = LinkedHashMap<String, String>()
            for (satir in metin.lines()) {
                if (satir.trimStart().startsWith("#")) continue
                val sol = satir.substringBefore('=').trim().replace(BOSLUK, " ").take(60)
                val sag = satir.substringAfter('=', "").trim().replace(BOSLUK, " ").take(60)
                if (sol.length >= 2 && sol.any { it.isLetter() }) {
                    sonuc[sol] = sag.ifEmpty { sol }
                    if (sonuc.size >= EN_COK) break
                }
            }
            return sonuc
        }

        private fun kalip(terim: String) = terim.map { c ->
            when (c) {
                'i', 'İ', 'ı', 'I' -> "[iİıI]"  // Türkçe i/ı büyük-küçük harf farkları
                ' ' -> "\\s+"
                else -> if (c.isLetterOrDigit()) c.toString() else Regex.escape(c.toString())
            }
        }.joinToString("")
    }
}
