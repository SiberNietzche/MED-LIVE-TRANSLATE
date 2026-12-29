// Konuşma kaydını SRT video altyazısına çevirir. Sıfır noktası Başlat'a basılan andır (oturum adı).
export interface SrtKayit { z: number; o: string; c: string; b?: number; e?: number }

const EN_UZUN = 84;  // bir altyazıdaki en çok harf (2 satır × 42)
const EN_AZ_MS = 1000;

function oturumBasi(oturum: string): number | null {
  const m = /^(\d{4})-(\d\d)-(\d\d)_(\d\d)-(\d\d)-(\d\d)$/.exec(oturum);
  return m ? new Date(+m[1], +m[2] - 1, +m[3], +m[4], +m[5], +m[6]).getTime() : null;
}

export function srtZaman(ms: number): string {
  const n = Math.max(0, Math.round(ms));
  const iki = (x: number) => String(x).padStart(2, "0");
  return `${iki(Math.floor(n / 3600000))}:${iki(Math.floor(n / 60000) % 60)}:${iki(Math.floor(n / 1000) % 60)},${String(n % 1000).padStart(3, "0")}`;
}

/** Metni kelime ortasından bölmeden en çok `sinir` harflik parçalara ayırır. */
function bol(metin: string, sinir: number): string[] {
  const parcalar: string[] = [];
  let s = "";
  for (const k of metin.split(/\s+/).filter(Boolean)) {
    if (s && s.length + 1 + k.length > sinir) { parcalar.push(s); s = k; } else s = s ? `${s} ${k}` : k;
  }
  if (s) parcalar.push(s);
  return parcalar;
}

/** Uzun altyazı iki dengeli satıra bölünür. */
function ikiSatir(metin: string): string {
  if (metin.length <= 42) return metin;
  let en = -1;
  for (let i = metin.indexOf(" "); i >= 0; i = metin.indexOf(" ", i + 1))
    if (en < 0 || Math.abs(i - metin.length / 2) < Math.abs(en - metin.length / 2)) en = i;
  return en < 0 ? metin : `${metin.slice(0, en)}\n${metin.slice(en + 1)}`;
}

export function srtYap(kayitlar: SrtKayit[], oturum: string, orijinal: boolean): string {
  const satirlar = kayitlar
    .map((k) => {
      const metin = (orijinal ? k.o : k.c || k.o).trim();
      // eski kayıtlarda konuşma zamanı yok: yazının geldiği andan ve uzunluğundan tahmin edilir
      const son = k.e ?? k.z;
      const bas = k.b ?? son - Math.max(1500, Math.min(8000, k.o.length * 65));
      return { metin, bas, son: Math.max(son, bas + EN_AZ_MS) };
    })
    .filter((k) => k.metin)
    .sort((a, b) => a.bas - b.bas);
  if (!satirlar.length) return "";
  const sifir = Math.min(oturumBasi(oturum) ?? satirlar[0].bas, satirlar[0].bas);
  const parcalar: { bas: number; son: number; metin: string }[] = [];
  satirlar.forEach((k, i) => {
    // sonraki cümlenin üstüne binmesin
    const son = Math.max(k.bas + 1, Math.min(k.son, satirlar[i + 1]?.bas ?? Infinity));
    const p = bol(k.metin, EN_UZUN);
    const toplam = p.reduce((n, x) => n + x.length, 0);
    let gecen = 0;
    for (const x of p) {
      const b = k.bas + ((son - k.bas) * gecen) / toplam;
      gecen += x.length;
      parcalar.push({ bas: b - sifir, son: k.bas + ((son - k.bas) * gecen) / toplam - sifir, metin: ikiSatir(x) });
    }
  });
  return parcalar.map((p, i) => `${i + 1}\n${srtZaman(p.bas)} --> ${srtZaman(p.son)}\n${p.metin}\n`).join("\n");
}
