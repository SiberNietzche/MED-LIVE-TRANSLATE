"""TinyASR (deneme): küçük, hızlı konuşma tanıma. Ayrı süreçte çalışır (tinyasr/tinyasr-sunucu.exe, GPL-3.0),
yalnızca stdin/stdout ile konuşur; çökerse ana motor etkilenmez, çağıran taraf Whisper'a döner."""
from __future__ import annotations

import gzip
import os
import struct
import subprocess
import sys
import threading

import numpy as np

KOK = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SUNUCU = os.path.join(KOK, "tinyasr", "tinyasr-sunucu.exe" if sys.platform == "win32" else "tinyasr-sunucu")
KLASOR = os.path.join(KOK, "modeller", "tinyasr")
VAD = "silero_vad.onnx.gz"
# program dili → (dil paketi, modelin dil kodu)
PAKETLER = {"kmr": ("ku.tzf.gz", "ku-Kurmanji"), "tr": ("tr-az.tzf.gz", "tr"),
            "en": ("en-es-it-pt.tzf.gz", "en"), "ar": ("ar.tzf.gz", "ar")}
ZAMAN_ASIMI = 60.0  # sn: yanıt gelmezse süreç kapatılır


def var(dil: str | None = None) -> bool:
    """Yardımcı program ve (verilen dilin / tüm dillerin) modeli kurulu mu."""
    paketler = [PAKETLER[dil][0]] if dil in PAKETLER else [p for p, _ in PAKETLER.values()]
    return os.path.isfile(SUNUCU) and all(os.path.isfile(os.path.join(KLASOR, d)) for d in [VAD, *paketler])


class Tiny:
    def __init__(self):
        self._surec: subprocess.Popen | None = None
        self._dil: str | None = None
        self._kelimeler: tuple[str, ...] = ()

    def _iste(self, tur: bytes, veri: bytes) -> str:
        s = self._surec
        if s is None:
            raise RuntimeError("TinyASR çalışmıyor")
        # takılan süreç öldürülür: aşağıdaki okuma hemen hata verir, motor sonsuza dek beklemez
        bekci = threading.Timer(ZAMAN_ASIMI, s.kill)
        bekci.daemon = True
        bekci.start()
        try:
            s.stdin.write(tur + struct.pack("<I", len(veri)))
            s.stdin.write(veri)
            s.stdin.flush()
            bas = s.stdout.read(5)
            if len(bas) != 5:
                raise RuntimeError(f"TinyASR kapandı (kod {s.poll()})")
            n = struct.unpack("<I", bas[1:])[0]
            metin = s.stdout.read(n)
            if len(metin) != n:
                raise RuntimeError("TinyASR yanıtı yarım kaldı")
        finally:
            bekci.cancel()
        if bas[:1] != b"O":
            raise RuntimeError("TinyASR: " + metin.decode("utf-8", "replace"))
        return metin.decode("utf-8")

    def calisiyor(self, dil: str) -> bool:
        return self._dil == dil and self._surec is not None and self._surec.poll() is None

    def baslat(self, dil: str, is_parcacigi: int) -> None:
        if self.calisiyor(dil):
            return
        self.kapat()
        paket, kod = PAKETLER[dil]
        bayrak = {"creationflags": subprocess.CREATE_NO_WINDOW} if sys.platform == "win32" else {}
        self._surec = subprocess.Popen([SUNUCU], stdin=subprocess.PIPE, stdout=subprocess.PIPE,
                                       stderr=subprocess.DEVNULL, **bayrak)
        try:
            for tur, dosya in ((b"V", VAD), (b"M", paket)):
                with gzip.open(os.path.join(KLASOR, dosya), "rb") as f:
                    self._iste(tur, f.read())
            self._iste(b"L", f"{kod}\n{is_parcacigi}".encode())
        except Exception:
            self.kapat()
            raise
        self._dil = dil

    def coz(self, ses: np.ndarray, kelimeler: tuple[str, ...] = ()) -> str:
        if kelimeler != self._kelimeler:
            self._iste(b"C", "\n".join(kelimeler).encode())
            self._kelimeler = kelimeler
        return self._iste(b"D", ses.astype("<f4", copy=False).tobytes())

    def kapat(self) -> None:
        s, self._surec, self._dil, self._kelimeler = self._surec, None, None, ()
        if s is None:
            return
        try:
            s.kill()
            s.wait(5)
        except Exception:
            pass
        for akis in (s.stdin, s.stdout):
            try:
                akis.close()
            except OSError:
                pass
