# Gaz Takip (Android)

Sayaç fotoğrafı (kamera/galeri, cihaz içi OCR) + Enerya PDF fatura → son okumadan bugüne m³ ve tahmini TL.

- Hesap: `sayaç değeri − faturadaki son endeks`; TL = m³ × (faturada ödenen TL ÷ faturalanan m³).
- 2026 aylık/günlük limit tablosu `Logic.kt` içindeki `Defaults.table` dizisindedir.
- APK: GitHub'a push → Actions → "APK Derle" → Artifacts → `GazTakip-debug-apk`.
