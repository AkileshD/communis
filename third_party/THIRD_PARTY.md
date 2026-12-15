# Third-party software in communis

communis is licensed under GPL-3.0-or-later (see `LICENSE`). The release app includes the open-source
software below, unmodified. The app shows the same list under Profile → About communis → Open-source licences.

The list is kept by hand in `third_party/licences.json` (DECISIONS.md #209). The build's
`checkThirdPartyNotices` task fails if a module on the release runtime classpath isn't covered by an
entry, if an entry covers nothing (fonts excepted), or if this file doesn't name every entry.

| Component | Licence | Maven groups or modules |
|---|---|---|
| AndroidX (Jetpack, Compose, Room, DataStore and others) | Apache License 2.0 | `androidx.*` |
| Compose Multiplatform and JetBrains AndroidX libraries | Apache License 2.0 | `org.jetbrains.compose.*`, `org.jetbrains.androidx.*` |
| Kotlin standard library | Apache License 2.0 | `org.jetbrains.kotlin:kotlin-stdlib` |
| kotlinx.coroutines | Apache License 2.0 | `org.jetbrains.kotlinx:kotlinx-coroutines-*` |
| kotlinx.serialization | Apache License 2.0 | `org.jetbrains.kotlinx:kotlinx-serialization-*` |
| kotlinx atomicfu | Apache License 2.0 | `org.jetbrains.kotlinx:atomicfu*` |
| JetBrains Java Annotations | Apache License 2.0 | `org.jetbrains:annotations` |
| Dagger and Hilt | Apache License 2.0 | `com.google.dagger` |
| Guava ListenableFuture | Apache License 2.0 | `com.google.guava:listenablefuture` |
| Accompanist Drawable Painter | Apache License 2.0 | `com.google.accompanist:accompanist-drawablepainter` |
| JSR-305 annotations | Apache License 2.0 | `com.google.code.findbugs:jsr305` |
| javax.inject | Apache License 2.0 | `javax.inject:javax.inject` |
| Jakarta Dependency Injection | Apache License 2.0 | `jakarta.inject:jakarta.inject-api` |
| JSpecify | Apache License 2.0 | `org.jspecify:jspecify` |
| Coil | Apache License 2.0 | `io.coil-kt.coil3` |
| Okio | Apache License 2.0 | `com.squareup.okio` |
| SQLCipher for Android (with SQLite, public domain) | BSD 3-Clause (SQLCipher Community Edition) | `net.zetetic:sqlcipher-android` |
| Inter Tight (font) | SIL Open Font License 1.1 | bundled font files, `app/src/main/res/font/` |
| Literata (font) | SIL Open Font License 1.1 | bundled font files, `app/src/main/res/font/` |

Notes:

- **Apache License 2.0** text: https://www.apache.org/licenses/LICENSE-2.0. Apache-licensed libraries are compatible
  with GPL-3.0.
- **SQLCipher for Android** is Zetetic's Community Edition (BSD-style licence); it embeds SQLite, which is in the
  public domain, and its cryptography provider. Licence: https://www.zetetic.net/sqlcipher/license/.
- **Fonts**: Inter Tight and Literata, static TTFs under the SIL Open Font License 1.1; sources, commits and
  checksums are in `third_party/fonts/README.md`, the licence text in `third_party/fonts/OFL.txt`.
- Build-time tools (Android Gradle Plugin, Kotlin compiler, KSP, R8, lint) are not shipped in the app.
