import com.android.build.api.artifact.SingleArtifact
import java.util.Properties
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.room)
}

// Release signing (DECISIONS.md #201, #211): values come from environment variables or a git-ignored
// keystore.properties on the owner's Mac. Placeholder values ("REPLACE_…") count as missing; without all four
// values, release builds are produced unsigned. Never commit the keystore or this file.
val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.exists()) keystorePropsFile.inputStream().use { load(it) }
}

fun signingValue(property: String, env: String): String? =
    (providers.environmentVariable(env).orNull ?: keystoreProps.getProperty(property))
        ?.trim()?.takeIf { it.isNotEmpty() && !it.startsWith("REPLACE_") }

val releaseSigning: Map<String, String>? = mapOf(
    "storeFile" to signingValue("storeFile", "COMMUNIS_STORE_FILE"),
    "storePassword" to signingValue("storePassword", "COMMUNIS_STORE_PASSWORD"),
    "keyAlias" to signingValue("keyAlias", "COMMUNIS_KEY_ALIAS"),
    "keyPassword" to signingValue("keyPassword", "COMMUNIS_KEY_PASSWORD"),
).takeIf { values -> values.values.all { it != null } }?.mapValues { (_, v) -> v.orEmpty() }

// Versions (DECISIONS.md #203): the name lives only in gradle.properties; the code is computed from it.
val communisVersionName: String = providers.gradleProperty("communis.versionName").getOrElse("")
val versionPattern = Regex("""^(0|[1-9]\d{0,2})\.(0|[1-9]\d?)\.(0|[1-9]\d?)$""")

/** MAJOR*10000 + MINOR*100 + PATCH; a malformed name stops the build here, before AGP sees a bad code. */
fun versionCodeOf(name: String): Int {
    val (major, minor, patch) = versionPattern.matchEntire(name)?.destructured ?: throw GradleException(
        "communis.versionName in gradle.properties is '$name': it must be MAJOR.MINOR.PATCH, " +
            "MINOR and PATCH 0-99, no leading zeros (DECISIONS.md #203)",
    )
    return major.toInt() * 10_000 + minor.toInt() * 100 + patch.toInt()
}

android {
    namespace = "io.github.akileshd.communis"
    compileSdk {
        version = release(libs.versions.compileSdk.get().toInt()) {
            minorApiLevel = libs.versions.compileSdkMinor.get().toInt()
        }
    }

    defaultConfig {
        applicationId = "io.github.akileshd.communis"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = versionCodeOf(communisVersionName)
        versionName = communisVersionName
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (releaseSigning != null) {
            create("release") {
                storeFile = file(releaseSigning.getValue("storeFile").replaceFirst(Regex("^~"), System.getProperty("user.home")))
                storePassword = releaseSigning.getValue("storePassword")
                keyAlias = releaseSigning.getValue("keyAlias")
                keyPassword = releaseSigning.getValue("keyPassword")
                // minSdk 26 reads v2; v3 keeps the door open for Android's own checks. No v1 (JAR) signing,
                // no v4, and no key rotation: the one key never changes (CLAUDE.md §5a).
                enableV1Signing = false
                enableV2Signing = true
                enableV3Signing = true
                enableV4Signing = false
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            isDebuggable = false
            // Only 64-bit ARM phones (DECISIONS.md #53): drops ~6 MB of native code for other CPUs.
            // Debug builds keep every ABI so they run on any emulator.
            ndk { abiFilters += "arm64-v8a" }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = false
    }

    lint {
        abortOnError = true
        warningsAsErrors = true
        checkReleaseBuilds = true
        // Version-nag checks: upgrades are deliberate and recorded in DECISIONS.md.
        disable += setOf(
            "GradleDependency",
            "NewerVersionAvailable",
            "AndroidGradlePluginVersion",
            "OldTargetApi",
        )
        // Release ships arm64-v8a only on purpose (DECISIONS.md #53); ChromeOS is not a target.
        disable += "ChromeOsAbiSupport"
    }

    testOptions {
        // JVM unit tests never touch android.* for real; fail loudly if they try.
        unitTests.isReturnDefaultValues = false
    }

    // The app is English only, so library strings in ~80 other languages only grow resources.arsc
    // and would mix languages on screen (a translated date picker in an English app). Phase 6, A6.
    androidResources {
        localeFilters += "en"
    }

    packaging {
        // kotlin_builtins only serve kotlin-reflect, which the app doesn't use (A6).
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "DebugProbesKt.bin", "**/*.kotlin_builtins")
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.serialization.core)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)

    // Storage core (Phase 1, DECISIONS.md #39)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.sqlcipher.android)
    implementation(libs.androidx.datastore.preferences)

    // Phase 2 (DECISIONS.md #65, #69)
    implementation(libs.coil.compose)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)
    implementation(libs.androidx.exifinterface)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)

    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.room.testing)
}

// Room schemas are exported here, committed, and used by migration tests (CLAUDE.md §8).
room {
    schemaDirectory("$projectDir/schemas")
}

// ---------------------------------------------------------------------------------------------
// Local checks (no CI). Rules come from CLAUDE.md §5/§6 and ARCHITECTURE.md -> Network.
// Source rules run before every build; manifest rules run on every assemble; all run on `check`.
// ---------------------------------------------------------------------------------------------

/** Scans main sources for APIs that are forbidden outright or only allowed in one package. */
abstract class CheckSourceRulesTask : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sources: ConfigurableFileCollection

    @get:Input
    abstract val sourceRoots: ListProperty<String>

    @TaskAction
    fun run() {
        // The ONLY file allowed to touch the network (CLAUDE.md §5, DECISIONS.md #202, #206).
        val networkFile = "io/github/akileshd/communis/core/network/update/UpdateChecker.kt"
        val networkApis = Regex(
            """java\.net\.|javax\.net\.|HttpURLConnection|HttpsURLConnection|openConnection|\bURL\(|""" +
                """\w*Socket\b|SocketChannel|okhttp3?|io\.ktor|retrofit2|DownloadManager|coil3?\.network|""" +
                """\bCronet|UrlRequest""",
        )
        val forbidden = listOf(
            Regex("""\bWebView\b""") to "WebView is forbidden",
            Regex("""DexClassLoader|PathClassLoader|InMemoryDexClassLoader""") to "dynamic code loading is forbidden",
            Regex("""Runtime\.getRuntime\(\)\.exec|ProcessBuilder""") to "process execution is forbidden",
            Regex("""\bGlobalScope\b""") to "GlobalScope is forbidden",
            Regex("""!!""") to "'!!' is forbidden in production code",
        )
        val roots = sourceRoots.get()
        val violations = mutableListOf<String>()
        sources.asFileTree.files.forEach { file ->
            val path = file.invariantSeparatorsPath
            val rel = roots.firstNotNullOfOrNull { root ->
                path.substringAfter("$root/", "").takeIf { it.isNotEmpty() }
            } ?: path
            file.readLines().forEachIndexed { i, line ->
                val code = line.substringBefore("//")
                if (networkApis.containsMatchIn(code) && rel != networkFile) {
                    violations += "$rel:${i + 1}: network API outside core/network/update/UpdateChecker.kt"
                }
                forbidden.forEach { (regex, msg) ->
                    if (regex.containsMatchIn(code)) violations += "$rel:${i + 1}: $msg"
                }
            }
        }
        if (violations.isNotEmpty()) {
            throw GradleException("Source rule violations:\n" + violations.joinToString("\n"))
        }
    }
}

/** Fails on unpinned versions in the catalog or dependency coordinates declared outside it. */
abstract class CheckDependencyPinsTask : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val catalog: RegularFileProperty

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val buildScripts: ConfigurableFileCollection

    @TaskAction
    fun run() {
        val violations = mutableListOf<String>()
        val versionLine = Regex("""^\s*[\w.-]+\s*=\s*"([^"]*)"""")
        var inVersions = false
        catalog.get().asFile.readLines().forEachIndexed { i, line ->
            val trimmed = line.trim()
            if (trimmed.startsWith("[")) inVersions = trimmed == "[versions]"
            val value = if (inVersions) versionLine.find(line)?.groupValues?.get(1) else null
            val inline = Regex("""version\s*=\s*"([^"]*)"""").find(line)?.groupValues?.get(1)
            listOfNotNull(value, inline).forEach { v ->
                if (v.contains('+') || v.contains('[') || v.contains('(') || v.startsWith("latest.")) {
                    violations += "libs.versions.toml:${i + 1}: unpinned version '$v'"
                }
            }
            // Coil's network modules would add a second network door (ARCHITECTURE.md -> Network).
            if (line.substringBefore("#").contains("coil-network")) {
                violations += "libs.versions.toml:${i + 1}: Coil network artifacts are banned"
            }
            if (Regex("""\b(prefer|strictly|require|reject)\s*=""").containsMatchIn(line)) {
                violations += "libs.versions.toml:${i + 1}: use a plain exact version"
            }
        }
        val coordinate = Regex(""""[\w.-]+:[\w.-]+:[^"]+"""")
        buildScripts.files.forEach { f ->
            f.readLines().forEachIndexed { i, line ->
                if (coordinate.containsMatchIn(line.substringBefore("//"))) {
                    violations += "${f.name}:${i + 1}: declare dependencies in gradle/libs.versions.toml"
                }
            }
        }
        if (violations.isNotEmpty()) {
            throw GradleException("Dependency pin violations:\n" + violations.joinToString("\n"))
        }
    }
}

/**
 * Verifies the merged manifest: no unexpected permissions (exactly RECORD_AUDIO, USE_BIOMETRIC, INTERNET for the
 * opt-in update check and AndroidX's signature one, #122, #183, #202; never CAMERA or REQUEST_INSTALL_PACKAGES),
 * the network security config (HTTPS only, system CAs only, #206), backups off, and exactly two exported components, each with exactly its expected intent
 * filter: the launcher (MAIN/LAUNCHER) and the share activity (SEND, DEFAULT, mimeTypes
 * "image/" + "*" and "audio/" + "*"), DECISIONS.md #108, #124. Content providers are exactly the
 * camera FileProvider (not exported, per-URI grants, its paths file allowing only cacheDir/camera/)
 * and AndroidX Startup's initializer (no data); `<queries>` is exactly IMAGE_CAPTURE (#141).
 */
abstract class CheckMergedManifestTask : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val manifest: RegularFileProperty

    @get:Input
    abstract val allowedPermissions: SetProperty<String>

    @get:Input
    abstract val launcherActivity: Property<String>

    @get:Input
    abstract val shareActivity: Property<String>

    @get:Input
    abstract val applicationId: Property<String>

    /** Every source set's network_security_config.xml: exactly one may exist, so no variant can loosen it. */
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val networkSecurityConfigs: ConfigurableFileCollection

    /** Every source set's camera_paths.xml: exactly one may exist, so no variant can override it. */
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val cameraPaths: ConfigurableFileCollection

    private fun parse(file: File) = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = true
        setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
    }.newDocumentBuilder().parse(file)

    private fun Element.childElements(): List<Element> = (0 until childNodes.length).mapNotNull { childNodes.item(it) as? Element }

    /** `tag(attr=value,…){children}`, so any extra element or attribute shows up. [ns] attributes only when given. */
    private fun Element.signature(ns: String?): String {
        val attrs = (0 until attributes.length).map { attributes.item(it) }
            .filter { it.namespaceURI == ns && it.nodeName != "xmlns" }
            .map { "${it.localName ?: it.nodeName}=${it.nodeValue}" }.sorted()
        return "$tagName(${attrs.joinToString(",")}){${childElements().joinToString(";") { it.signature(ns) }}}"
    }

    private fun checkCamera(doc: org.w3c.dom.Document, ns: String, violations: MutableList<String>) {
        val nodes = doc.getElementsByTagName("provider")
        val providers = (0 until nodes.length).map { nodes.item(it) as Element }
        val fileProvider = "androidx.core.content.FileProvider"
        val startup = "androidx.startup.InitializationProvider"
        providers.map { it.getAttributeNS(ns, "name") }.filter { it != fileProvider && it != startup }
            .forEach { violations += "unexpected content provider: $it (#141)" }
        listOf(fileProvider, startup).forEach { name ->
            val count = providers.count { it.getAttributeNS(ns, "name") == name }
            if (count > 1 || (count == 0 && name == fileProvider)) violations += "expected exactly one $name (found $count)"
        }
        val want = "provider(authorities=${applicationId.get()}.camera,exported=false,grantUriPermissions=true,name=$fileProvider)" +
            "{meta-data(name=android.support.FILE_PROVIDER_PATHS,resource=@xml/camera_paths){}}"
        providers.filter { it.getAttributeNS(ns, "name") == fileProvider }.forEach {
            val got = it.signature(ns)
            if (got != want) violations += "camera FileProvider must be exactly $want (is $got)"
        }
        val queries = doc.documentElement.childElements().filter { it.tagName == "queries" }.flatMap { it.childElements() }.map { it.signature(ns) }
        val wantQueries = listOf("intent(){action(name=android.media.action.IMAGE_CAPTURE){}}")
        if (queries != wantQueries) violations += "<queries> must be exactly $wantQueries (is $queries)"
        val paths = cameraPaths.files.sorted()
        if (paths.size != 1) violations += "expected exactly one camera_paths.xml (found $paths)"
        paths.forEach { f ->
            val got = parse(f).documentElement.signature(null)
            val wantPaths = "paths(){cache-path(name=camera,path=camera/){}}"
            if (got != wantPaths) violations += "${f.name} may only allow cacheDir/camera/: want $wantPaths (is $got)"
        }
    }

    /** One intent filter as sorted lines such as "action:name=…" or "data:mimeType=…"; any extra element or attribute changes it. */
    private fun Element.filterSignature(ns: String): List<String> {
        val out = mutableListOf<String>()
        val kids = childNodes
        for (i in 0 until kids.length) {
            val el = kids.item(i) as? Element ?: continue
            val attrs = (0 until el.attributes.length).map { el.attributes.item(it) }
                .filter { it.namespaceURI == ns }
                .map { "${it.localName}=${it.nodeValue}" }
                .sorted()
            out += "${el.tagName}:" + attrs.joinToString(",")
        }
        // Filter-level attributes (priority, autoVerify, …) count too.
        val own = (0 until attributes.length).map { attributes.item(it) }.filter { it.namespaceURI == ns }
        out += own.map { "filter:${it.localName}=${it.nodeValue}" }
        return out.sorted()
    }

    @TaskAction
    fun run() {
        val ns = "http://schemas.android.com/apk/res/android"
        val doc = parse(manifest.get().asFile)
        val violations = mutableListOf<String>()
        checkCamera(doc, ns, violations)

        for (tag in listOf("uses-permission", "uses-permission-sdk-23")) {
            val perms = doc.getElementsByTagName(tag)
            for (i in 0 until perms.length) {
                val name = (perms.item(i) as Element).getAttributeNS(ns, "name")
                if (name == "android.permission.REQUEST_INSTALL_PACKAGES") violations += "REQUEST_INSTALL_PACKAGES must never be declared: Android's installer does updates (#202)"
                if (name == "android.permission.CAMERA") violations += "CAMERA must never be declared (#122, #129)"
                if (name.startsWith("android.permission.FOREGROUND_SERVICE")) violations += "$name: no foreground service (#122)"
                if (name !in allowedPermissions.get()) violations += "unexpected permission: $name"
            }
        }

        val app = doc.getElementsByTagName("application").item(0) as Element
        if (app.getAttributeNS(ns, "allowBackup") != "false") violations += "allowBackup must be false"
        if (app.getAttributeNS(ns, "dataExtractionRules").isEmpty()) violations += "dataExtractionRules missing"
        if (app.getAttributeNS(ns, "fullBackupContent").isEmpty()) violations += "fullBackupContent missing"
        if (app.getAttributeNS(ns, "usesCleartextTraffic") == "true") violations += "cleartext traffic enabled"
        val nsc = app.getAttributeNS(ns, "networkSecurityConfig")
        if (nsc != "@xml/network_security_config") violations += "networkSecurityConfig must be @xml/network_security_config (is '$nsc', #206)"
        val configs = networkSecurityConfigs.files.sorted()
        if (configs.size != 1) violations += "expected exactly one network_security_config.xml (found $configs)"
        configs.forEach { f ->
            val got = parse(f).documentElement.signature(null)
            val want = "network-security-config(){base-config(cleartextTrafficPermitted=false){trust-anchors(){certificates(src=system){}}}}"
            if (got != want) violations += "${f.name} must be exactly $want: HTTPS only, system CAs only (is $got)"
        }

        val expected = mapOf(
            launcherActivity.get() to listOf(
                "action:name=android.intent.action.MAIN",
                "category:name=android.intent.category.LAUNCHER",
            ),
            shareActivity.get() to listOf(
                "action:name=android.intent.action.SEND",
                "category:name=android.intent.category.DEFAULT",
                "data:mimeType=audio/*",
                "data:mimeType=image/*",
            ),
        )
        val exportedSeen = mutableSetOf<String>()
        for (tag in listOf("activity", "activity-alias", "service", "receiver", "provider")) {
            val nodes = doc.getElementsByTagName(tag)
            for (i in 0 until nodes.length) {
                val el = nodes.item(i) as Element
                val name = el.getAttributeNS(ns, "name")
                val exported = el.getAttributeNS(ns, "exported")
                val filters = el.getElementsByTagName("intent-filter")
                val wanted = expected[name]?.takeIf { tag == "activity" }
                if (wanted == null) {
                    if (exported != "false") violations += "$tag $name must set exported=false (is '$exported')"
                    continue
                }
                if (exported != "true") violations += "$tag $name must be exported=true (is '$exported')"
                exportedSeen += name
                if (filters.length != 1) violations += "$name must have exactly one intent-filter (has ${filters.length})"
                for (f in 0 until filters.length) {
                    val got = (filters.item(f) as Element).filterSignature(ns)
                    if (got != wanted.sorted()) violations += "$name intent-filter must be exactly $wanted (is $got)"
                }
            }
        }
        (expected.keys - exportedSeen).forEach { violations += "expected exported activity missing: $it" }
        if (violations.isNotEmpty()) {
            throw GradleException("Merged manifest violations (${manifest.get().asFile}):\n" + violations.joinToString("\n"))
        }
    }
}

/** The version is MAJOR.MINOR.PATCH and versionCode follows MAJOR*10000 + MINOR*100 + PATCH (DECISIONS.md #203). */
abstract class CheckVersionTask : DefaultTask() {
    @get:Input
    abstract val versionName: Property<String>

    @get:Input
    abstract val versionCode: Property<Int>

    @TaskAction
    fun run() {
        val name = versionName.get()
        val match = Regex("""^(0|[1-9]\d{0,2})\.(0|[1-9]\d?)\.(0|[1-9]\d?)$""").matchEntire(name)
            ?: throw GradleException(
                "communis.versionName in gradle.properties is '$name': it must be MAJOR.MINOR.PATCH, " +
                    "MINOR and PATCH 0-99, no leading zeros (DECISIONS.md #203)",
            )
        val (major, minor, patch) = match.destructured
        val want = major.toInt() * 10_000 + minor.toInt() * 100 + patch.toInt()
        if (versionCode.get() != want) {
            throw GradleException("versionCode is ${versionCode.get()} but $name needs $want (MAJOR*10000 + MINOR*100 + PATCH, #203)")
        }
    }
}

val checkVersion = tasks.register<CheckVersionTask>("checkVersion") {
    group = "verification"
    description = "versionName is MAJOR.MINOR.PATCH and versionCode follows the formula (DECISIONS.md #203)."
    versionName.set(communisVersionName)
    versionCode.set(versionCodeOf(communisVersionName))
}

val checkSourceRules = tasks.register<CheckSourceRulesTask>("checkSourceRules") {
    group = "verification"
    description = "Forbidden APIs and network isolation (CLAUDE.md §5)."
    val roots = listOf("src/main/java", "src/main/kotlin")
    sources.from(roots.map { fileTree(it) { include("**/*.kt", "**/*.java") } })
    sourceRoots.set(roots.map { layout.projectDirectory.dir(it).asFile.invariantSeparatorsPath })
}

val checkDependencyPins = tasks.register<CheckDependencyPinsTask>("checkDependencyPins") {
    group = "verification"
    description = "Exact pinned versions, all declared in the version catalog (CLAUDE.md §6)."
    catalog.set(rootProject.layout.projectDirectory.file("gradle/libs.versions.toml"))
    buildScripts.from(
        rootProject.file("build.gradle.kts"),
        rootProject.file("settings.gradle.kts"),
        file("build.gradle.kts"),
    )
}

/**
 * The app's bundled What's new (DECISIONS.md #208) and licence list (#209), from CHANGELOG.md and
 * third_party/licences.json. What's new is this version's `## [x.y.z]` section in the Markdown subset the app
 * renders: `### Heading` becomes a bold line, `[text](url)` becomes its text. A release build fails without the section;
 * debug builds get an empty What's new.
 */
abstract class GenerateAboutAssetsTask : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val changelog: RegularFileProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val licences: RegularFileProperty

    @get:Input
    abstract val versionName: Property<String>

    @get:Input
    abstract val requireSection: Property<Boolean>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun run() {
        val version = versionName.get()
        val lines = changelog.get().asFile.readLines()
        val start = lines.indexOfFirst { it.startsWith("## [$version]") }
        val section = if (!requireSection.get()) {
            // Debug builds bundle no What's new, so the sheet never shows while developing (#208).
            emptyList()
        } else if (start < 0) {
            if (requireSection.get()) {
                throw GradleException("CHANGELOG.md has no '## [$version]' section: every release has one, written for users (CLAUDE.md §5a)")
            }
            emptyList()
        } else {
            lines.drop(start + 1).takeWhile { !it.startsWith("## ") }
        }
        val link = Regex("""\[([^\]]+)]\([^)]*\)""")
        val text = section
            .map { line -> if (line.startsWith("### ")) "**${line.removePrefix("### ").trim()}**" else line }
            .map { line -> line.replace(link) { it.groupValues[1] } }
            .joinToString("\n")
            .trim()
        if (requireSection.get() && text.isEmpty()) throw GradleException("CHANGELOG.md's '## [$version]' section is empty")
        val dir = outputDir.get().asFile
        dir.mkdirs()
        dir.resolve("whatsnew.md").writeText(if (text.isEmpty()) "" else text + "\n")
        licences.get().asFile.copyTo(dir.resolve("licences.json"), overwrite = true)
    }
}

/**
 * third_party/licences.json covers every module on the release runtime classpath, every entry (fonts aside) covers
 * something, every link is https, and third_party/THIRD_PARTY.md names every entry (DECISIONS.md #209).
 */
abstract class CheckThirdPartyNoticesTask : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val licences: RegularFileProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val notice: RegularFileProperty

    @get:Input
    abstract val modules: SetProperty<String>

    @TaskAction
    fun run() {
        @Suppress("UNCHECKED_CAST")
        val entries = groovy.json.JsonSlurper().parse(licences.get().asFile) as List<Map<String, Any?>>
        val notice = notice.get().asFile.readText()
        val problems = mutableListOf<String>()
        fun covers(pattern: String, module: String): Boolean {
            val (group, name) = module.split(":", limit = 2)
            return when {
                ":" in pattern -> {
                    val (pg, pm) = pattern.split(":", limit = 2)
                    pg == group && Regex("^" + Regex.escape(pm).replace("*", "\\E.*\\Q") + "$").matches(name)
                }
                pattern.endsWith(".*") -> group == pattern.removeSuffix(".*") || group.startsWith(pattern.removeSuffix("*"))
                else -> group == pattern
            }
        }
        val patterns = entries.associate { e ->
            val name = e["name"] as? String ?: ""
            if (name.isBlank()) problems += "an entry has no name"
            if ((e["licence"] as? String).isNullOrBlank()) problems += "'$name' has no licence"
            if ((e["url"] as? String)?.startsWith("https://") != true) problems += "'$name' needs an https link"
            if (name.isNotBlank() && name !in notice) problems += "third_party/THIRD_PARTY.md doesn't name '$name'"
            @Suppress("UNCHECKED_CAST")
            name to ((e["covers"] as? List<String>) ?: emptyList())
        }
        val all = modules.get()
        all.filter { m -> patterns.values.none { ps -> ps.any { covers(it, m) } } }
            .forEach { problems += "$it is in the release app but no licences.json entry covers it" }
        patterns.filter { (_, ps) -> ps.isNotEmpty() && all.none { m -> ps.any { covers(it, m) } } }
            .forEach { (name, _) -> problems += "'$name' covers nothing on the release classpath any more" }
        if (problems.isNotEmpty()) throw GradleException("Open-source notices (third_party/):\n" + problems.joinToString("\n"))
    }
}

val checkThirdPartyNotices = tasks.register<CheckThirdPartyNoticesTask>("checkThirdPartyNotices") {
    group = "verification"
    description = "third_party/licences.json covers the release runtime classpath (DECISIONS.md #209)."
    licences.set(rootProject.layout.projectDirectory.file("third_party/licences.json"))
    notice.set(rootProject.layout.projectDirectory.file("third_party/THIRD_PARTY.md"))
    modules.set(
        configurations.named("releaseRuntimeClasspath").flatMap { it.incoming.resolutionResult.rootComponent }.map { root ->
            val seen = mutableSetOf<org.gradle.api.artifacts.result.ResolvedComponentResult>()
            val out = sortedSetOf<String>()
            fun walk(c: org.gradle.api.artifacts.result.ResolvedComponentResult) {
                if (!seen.add(c)) return
                (c.id as? org.gradle.api.artifacts.component.ModuleComponentIdentifier)?.let { out += "${it.group}:${it.module}" }
                c.dependencies.filterIsInstance<org.gradle.api.artifacts.result.ResolvedDependencyResult>().forEach { walk(it.selected) }
            }
            walk(root)
            out
        },
    )
}

tasks.named("preBuild") { dependsOn(checkVersion, checkSourceRules, checkDependencyPins) }
tasks.named("check") { dependsOn(checkVersion, checkSourceRules, checkDependencyPins, checkThirdPartyNotices) }

androidComponents {
    onVariants { variant ->
        val cap = variant.name.replaceFirstChar { it.uppercase() }
        val verify = tasks.register<CheckMergedManifestTask>("check${cap}ManifestHardening") {
            group = "verification"
            description = "Merged manifest hardening for ${variant.name} (CLAUDE.md §5)."
            manifest.set(variant.artifacts.get(SingleArtifact.MERGED_MANIFEST))
            // RECORD_AUDIO is the one runtime permission (voice notes, #122); USE_BIOMETRIC is install-time, for the
            // app lock's BiometricPrompt (#183); INTERNET is install-time, for the opt-in update check only (#202).
            // Never USE_FINGERPRINT, CAMERA, ACCESS_NETWORK_STATE or REQUEST_INSTALL_PACKAGES.
            allowedPermissions.set(
                variant.applicationId.map {
                    setOf(
                        "android.permission.RECORD_AUDIO",
                        "android.permission.USE_BIOMETRIC",
                        "android.permission.INTERNET",
                        "$it.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
                    )
                },
            )
            launcherActivity.set("io.github.akileshd.communis.app.MainActivity")
            shareActivity.set("io.github.akileshd.communis.feature.share.ShareReceiverActivity")
            applicationId.set(variant.applicationId)
            cameraPaths.from(fileTree("src") { include("*/res/**/camera_paths.xml") })
            networkSecurityConfigs.from(fileTree("src") { include("*/res/**/network_security_config.xml") })
        }
        val aboutAssets = tasks.register<GenerateAboutAssetsTask>("generate${cap}AboutAssets") {
            changelog.set(rootProject.layout.projectDirectory.file("CHANGELOG.md"))
            licences.set(rootProject.layout.projectDirectory.file("third_party/licences.json"))
            versionName.set(communisVersionName)
            requireSection.set(variant.buildType == "release")
        }
        variant.sources.assets?.addGeneratedSourceDirectory(aboutAssets, GenerateAboutAssetsTask::outputDir)
        tasks.matching { it.name == "assemble$cap" }.configureEach {
            dependsOn(verify)
            if (variant.buildType == "release") dependsOn(checkThirdPartyNotices)
        }
        tasks.named("check") { dependsOn(verify) }
    }
}
