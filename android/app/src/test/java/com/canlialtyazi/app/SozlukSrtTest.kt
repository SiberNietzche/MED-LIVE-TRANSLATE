package com.canlialtyazi.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Sozluk.kt ve Srt.kt masaüstündekilerle (sozluk.py, srt.ts) aynı sonucu vermeli. */
class SozlukSrtTest {
    @Test
    fun sozluk() {
        val s = Sozluk("# not\nHewlêr = Erbil\n\nSeyfi Polat\nAmed=Diyarbakır\nAli = Ali Bey\nİstanbul = Stenbol\n=boş\nx\nHewlêr Kevn = Eski Erbil\na.b* = nokta\$1")
        for ((a, d, b) in listOf(
            Triple("Ez çûm Hewlêrê.", "kmr", "Ez çûm Erbil."), Triple("HEWLÊR mezin e", "kmr", "Erbil mezin e"),
            Triple("li Hewlêr  Kevn bûm", "kmr", "li Eski Erbil bûm"), Triple("Aliya hat", "kmr", "Aliya hat"),
            Triple("Ali hat, Ali çû", "kmr", "Ali Bey hat, Ali Bey çû"), Triple("Amed'de", "tr", "Diyarbakır'de"),
            Triple("istanbul güzel, ISTANBUL", "tr", "Stenbol güzel, Stenbol"), Triple("Seyfi Polatê got", "kmr", "Seyfi Polatê got"),
            Triple("Amedspor", "tr", "Amedspor"), Triple("a.b* var", "tr", "nokta\$1 var"), Triple("", "tr", ""),
        )) assertEquals(a, b, s.uygula(a, d))
        assertEquals("abc", Sozluk("").uygula("abc", "tr"))
        assertEquals(300, Sozluk.oku((0 until 999).joinToString("\n") { "isim${it}a = y" }).size)
    }

    @Test
    fun koruma() {
        val liste = mapOf("zerdeşt" to 50, "çû" to 90)
        assertEquals("Zerdeşt çû", Kurmanci.duzelt(liste, "Zerdeşto çû"))
        assertEquals("Zerdeşto çû", Kurmanci.duzelt(liste, "Zerdeşto çû", Sozluk("Zerdeşto").koru))
    }

    @Test
    fun sureSiniri() {
        val normal = "Ez îro çûm bajêr û min hevalên xwe dîtin, em bi hev re axivîn."  // 62 harf, ~4 sn
        assertEquals(normal, Temizle.sureyeGore(normal, 4.0))
        assertEquals("Belê, ez baş im", Temizle.sureyeGore("Belê, ez baş im", 0.6))
        val dongu = "Ez hatim malê " + (1..150).joinToString(" ")                     // sayı döngüsü: tekrar() yakalamaz
        assertEquals(dongu, Temizle.tekrar(dongu))
        val k = Temizle.sureyeGore(dongu, 6.0)
        assertTrue(k, k.length in 150..170 && k.startsWith("Ez hatim malê 1 2") && dongu.startsWith("$k "))
        assertEquals(170, Temizle.sureyeGore("a".repeat(438), 6.0).length)            // boşluksuz döngü
    }

    @Test
    fun srt() {
        assertEquals("01:02:03,004", Srt.zaman(3723004))
        val uzun = "Bugün burada sizlerle birlikte olmaktan büyük mutluluk duyuyorum ve hepinize tek tek teşekkür etmek istiyorum çünkü çok emek verdiniz."
        val t0 = 1_000_000L
        val s = Srt.yap(listOf(
            Srt.Kayit("Günaydın arkadaşlar", t0 + 2000, t0 + 4000), Srt.Kayit(uzun, t0 + 5000, t0 + 14000),
            Srt.Kayit("Belê", t0 + 13500, t0 + 13800), Srt.Kayit(" ", t0 + 20000, t0 + 21000)), t0)
        assertTrue(s, s.startsWith("1\n00:00:02,000 --> 00:00:04,000\nGünaydın arkadaşlar\n\n2\n00:00:05,000 --> 00:00:10,36"))
        assertTrue(s, s.endsWith("4\n00:00:13,500 --> 00:00:14,500\nBelê\n"))
        assertTrue(s, "Bugün burada sizlerle birlikte olmaktan\nbüyük mutluluk duyuyorum ve hepinize tek tek\n" in s)
        assertEquals("", Srt.yap(emptyList(), t0))
    }

    @Test
    fun bolucuZamani() {
        val b = ArrayList<Bolucu.Bolum>()
        val bol = Bolucu(false) { b.add(it) }
        val simdi = System.currentTimeMillis()
        bol.ekle(FloatArray(16000))                                            // 1 sn sessizlik
        bol.ekle(FloatArray(32000) { (0.3 * Math.sin(it * 0.1)).toFloat() })   // 2 sn ses
        bol.ekle(FloatArray(16000))                                            // 1 sn sessizlik
        assertEquals(1, b.size)
        assertEquals(2000.0, (b[0].bit - b[0].bas).toDouble(), 350.0)          // sondaki sessizlik sayılmaz
        assertTrue(b[0].bas < simdi)
    }
}
