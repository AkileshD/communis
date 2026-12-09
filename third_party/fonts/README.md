# Bundled fonts

Static TTFs, unmodified, copied into `app/src/main/res/font/` (lower-case names for Android resources).
Licence: SIL Open Font License 1.1, see `OFL.txt`. Decision: `DECISIONS.md` #80, #89.

google/fonts (`ofl/intertight`, `ofl/literata`) ships only variable fonts, so the static files come from the
upstream repositories google/fonts builds from, at the exact commits its `METADATA.pb` records.

| File | Upstream file | Source (commit) | SHA-256 |
|---|---|---|---|
| intertight_regular.ttf | fonts/ttf/InterTight-Regular.ttf | rsms/inter-gf-tight @ c194f94c60b569b47876811321f5ef1f0c2614a2 | d85c374020716713e4ff2ff223d602919a1bb38f940205ea75b404859f0313a3 |
| intertight_medium.ttf | fonts/ttf/InterTight-Medium.ttf | rsms/inter-gf-tight @ c194f94c60b569b47876811321f5ef1f0c2614a2 | a930b0f99037dfacab9f1f071b3bdd61dd940f9e87a0a3f3a21345b41c8c72df |
| intertight_semibold.ttf | fonts/ttf/InterTight-SemiBold.ttf | rsms/inter-gf-tight @ c194f94c60b569b47876811321f5ef1f0c2614a2 | 975a7f22d6e9a45a7989e6d3cbec6ff5b3089cc2272099ac95638b36d4fc948a |
| intertight_bold.ttf | fonts/ttf/InterTight-Bold.ttf | rsms/inter-gf-tight @ c194f94c60b569b47876811321f5ef1f0c2614a2 | 54b8da2868f28324213e89607255c90e1ff8f2ff156b658ed8cf347f39b23843 |
| literata_regular.ttf | fonts/ttf/Literata-Regular.ttf | googlefonts/literata @ 0c2761b727a1b3a7cffd313c37f0f5163dfc7a63 | 0390890de9bb9d5862a6ba4125b82c61792ccc3d66b63e73eee75c1a16fcd208 |
| literata_medium.ttf | fonts/ttf/Literata-Medium.ttf | googlefonts/literata @ 0c2761b727a1b3a7cffd313c37f0f5163dfc7a63 | db2e5dab8536814ac5cf7e7f847778ec305010c2a7d681c219102803c49e6862 |

To check: `shasum -a 256 app/src/main/res/font/*.ttf`.
