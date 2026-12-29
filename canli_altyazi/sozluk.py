"""Özel isim sözlüğü. Kullanıcı satır satır yazar:

    Hewlêr = Erbil     konuşmada "Hewlêr" geçerse çeviride "Erbil" kullanılır
    Seyfi Polat        (= yok) isim olduğu gibi kalır; yazım düzeltme dokunmaz

Soldaki, KONUŞULAN dildeki yazılıştır. İsim çeviriden önce metinde değiştirilir; çeviri motoru ekleri
kendisi uydurur ("li Hewlêrê" → "li Erbil" → "Erbil'de"). Ekrandaki orijinal metin değişmez.
"""
from __future__ import annotations

import re

EN_COK = 300
_KMR_EK = "(?:yê|ya|yên|yan|ên|an|ê|a|î)?"  # Kurmancî çekim ekleri (yalnızca 4+ harfli isimlerde)
_ESIT = {"i": "iİıI", "ı": "ıIiİ"}          # Türkçe i/ı büyük-küçük harf farkları


def oku(metin: str | None) -> dict[str, str]:
    """{söylenen: çeviride kullanılacak}; hatalı/boş satırlar atlanır, # ile başlayan satır açıklamadır."""
    sonuc: dict[str, str] = {}
    for satir in str(metin or "").splitlines():
        if satir.lstrip().startswith("#"):
            continue
        sol, _, sag = satir.partition("=")
        sol, sag = " ".join(sol.split())[:60], " ".join(sag.split())[:60]
        if len(sol) >= 2 and any(c.isalpha() for c in sol):
            sonuc[sol] = sag or sol
            if len(sonuc) >= EN_COK:
                break
    return sonuc


def _kalip(terim: str) -> str:
    parca = []
    for c in terim:
        k = "i" if c in "iİ" else "ı" if c in "ıI" else c
        parca.append(f"[{_ESIT[k]}]" if k in _ESIT else r"\s+" if c == " " else re.escape(c))
    return "".join(parca)


class Sozluk:
    def __init__(self, metin: str | None = ""):
        self.terimler = oku(metin)
        self.kelimeler = tuple(self.terimler)
        # yazım düzeltmenin dokunmayacağı tek tek kelimeler
        self.koru = {p for t in self.terimler for p in t.split()}
        # uzun terim önce: "Hewlêr Kevn" varken "Hewlêr" onun içinde eşleşmesin
        self._sirali = sorted(self.terimler.items(), key=lambda x: -len(x[0]))
        self._onbellek: dict[str, re.Pattern] = {}

    def _desen(self, dil: str) -> re.Pattern:
        if dil not in self._onbellek:
            self._onbellek[dil] = re.compile("|".join(
                rf"(?<!\w)(?P<t{i}>{_kalip(t)}){_KMR_EK if dil == 'kmr' and len(t) >= 4 else ''}(?!\w)"
                for i, (t, _) in enumerate(self._sirali)), re.IGNORECASE)
        return self._onbellek[dil]

    def uygula(self, metin: str, dil: str) -> str:
        """Çevrilecek metinde terimleri karşılıklarıyla değiştirir (tek geçiş: sonuç yeniden taranmaz)."""
        if not self._sirali or not metin:
            return metin

        def degistir(m: re.Match) -> str:
            terim, karsilik = self._sirali[int(m.lastgroup[1:])]
            # karşılık verilmemişse ek de korunur (söylendiği gibi kalır)
            return m.group(0) if karsilik == terim else karsilik
        return self._desen(dil).sub(degistir, metin)
