//! TinyASR yardımcı süreci: canli_altyazi/tiny.py başlatır, yalnızca stdin/stdout ile konuşur (ağ ve dosya yok).
//!
//! İstek: tür (1 bayt) + uzunluk (u32 LE) + veri. Yanıt: 'O' (tamam) ya da 'E' (hata) + uzunluk + UTF-8 metin.
//!   V: silero_vad.onnx baytları     M: .tzf modeli (açılmış)
//!   L: "dil\niş parçacığı sayısı" → modeli yükler; yanıt: modelin dilleri
//!   C: öncelikli kelimeler, satır başına bir tane (boş: temizle)
//!   D: 16 kHz mono f32 LE ses → yazıya döker
use std::io::{self, Read, Write};
use tinyasr::{DEFAULT_BEAM, Files, Models, Transcription};

const EN_BUYUK: usize = 256 << 20;

#[derive(Default)]
struct Durum {
    vad: Vec<u8>,
    asr: Vec<u8>,
    model: Option<Models>,
    dil: String,
    kelimeler: Vec<String>,
}

fn metin(veri: Vec<u8>) -> Result<String, String> {
    String::from_utf8(veri).map_err(|_| "UTF-8 değil".to_string())
}

impl Durum {
    fn isle(&mut self, tur: u8, veri: Vec<u8>) -> Result<String, String> {
        match tur {
            b'V' => { self.vad = veri; Ok(String::new()) }
            b'M' => { self.asr = veri; Ok(String::new()) }
            b'L' => {
                let s = metin(veri)?;
                let (dil, n) = s.split_once('\n').ok_or("dil ve iş parçacığı bekleniyor")?;
                let mut m = Models::load(Files { asr: &self.asr, vad: &self.vad }).map_err(str::to_string)?;
                m.set_threads(n.trim().parse().unwrap_or(1));
                Transcription::new(&m, dil, 1)?; // dil modelde var mı
                let diller = m.langs().join(",");
                (self.asr, self.vad) = (Vec::new(), Vec::new());
                self.dil = dil.to_string();
                self.model = Some(m);
                Ok(diller)
            }
            b'C' => {
                self.kelimeler = metin(veri)?.lines().map(str::trim).filter(|k| !k.is_empty()).map(str::to_string).collect();
                Ok(String::new())
            }
            b'D' => {
                let m = self.model.as_ref().ok_or("model yüklenmedi")?;
                let ses: Vec<f32> = veri.chunks_exact(4).map(|b| f32::from_le_bytes([b[0], b[1], b[2], b[3]])).collect();
                let mut t = Transcription::new(m, &self.dil, DEFAULT_BEAM)?;
                let k: Vec<&str> = self.kelimeler.iter().map(String::as_str).collect();
                t.set_context_phrases(&k, 0.0);
                t.push(&ses);
                t.finish();
                let mut s = String::new();
                for w in t.flatten() {
                    if !s.is_empty() && !w.join { s.push(' '); }
                    s.push_str(&w.text);
                }
                Ok(s)
            }
            _ => Err("bilinmeyen istek".into()),
        }
    }
}

fn main() -> io::Result<()> {
    let (mut girdi, mut cikti) = (io::stdin().lock(), io::stdout().lock());
    let mut d = Durum::default();
    loop {
        let mut bas = [0u8; 5];
        if girdi.read_exact(&mut bas).is_err() {
            return Ok(()); // ana program kapandı
        }
        let n = u32::from_le_bytes([bas[1], bas[2], bas[3], bas[4]]) as usize;
        if n > EN_BUYUK {
            return Err(io::Error::other("istek çok büyük"));
        }
        let mut veri = vec![0u8; n];
        girdi.read_exact(&mut veri)?;
        let (kod, yanit) = match d.isle(bas[0], veri) { Ok(s) => (b'O', s), Err(e) => (b'E', e) };
        cikti.write_all(&[kod])?;
        cikti.write_all(&(yanit.len() as u32).to_le_bytes())?;
        cikti.write_all(yanit.as_bytes())?;
        cikti.flush()?;
    }
}
