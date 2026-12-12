import org.gradle.api.artifacts.component.ModuleComponentIdentifier

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

android {
    namespace = "fi.jspit.stockcounter"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "fi.jspit.stockcounter"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
    }

    signingConfigs {
        // Release builds are signed only when a keystore is given in the environment (the release workflow does
        // this); otherwise the release APK is unsigned.
        val keystore = providers.environmentVariable("STOCK_COUNTER_KEYSTORE").orNull
        if (!keystore.isNullOrBlank()) {
            create("release") {
                storeFile = file(keystore)
                storePassword = providers.environmentVariable("STOCK_COUNTER_KEYSTORE_PASSWORD").get()
                keyAlias = providers.environmentVariable("STOCK_COUNTER_KEY_ALIAS").get()
                keyPassword = providers.environmentVariable("STOCK_COUNTER_KEY_PASSWORD").get()
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    androidResources {
        // Lists the app's languages (English and Finnish) for the per-app language setting of Android 13 and later.
        generateLocaleConfig = true
    }

    // No dependency metadata blob in the APK: it is only useful to Google Play.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    lint {
        abortOnError = true
        checkDependencies = false
        // New library versions are proposed by Dependabot.
        disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion")
    }

    packaging {
        resources {
            excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "/META-INF/LICENSE*.md")
        }
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all { test ->
                test.maxHeapSize = "2g"
                // ./gradlew testDebugUnitTest -Pscreenshots renders the README screenshots into docs/screenshots.
                if (providers.gradleProperty("screenshots").isPresent) {
                    test.systemProperty("stockcounter.screenshots", rootProject.file("docs/screenshots").absolutePath)
                    test.systemProperty("roborazzi.test.record", "true")
                    test.outputs.upToDateWhen { false }
                }
            }
        }
    }
}

room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.extended)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.camerax.camera2)
    implementation(libs.camerax.lifecycle)
    implementation(libs.camerax.view)
    implementation(libs.zxing.cpp)
    implementation(libs.kotlinx.coroutines.android)

    constraints {
        // Guava comes in through CameraX (Media3), which asks for 33.3.1; versions before 33.7.2 have a known
        // vulnerability (GHSA-xxph-c9ww-hj94).
        implementation(libs.guava)
    }

    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.room.testing)
}

// Checks that every library in the release APK has a licence compatible with the MIT licence of the app.
/** Each library in the release APK with the licence names from its POM (or a parent POM). */
fun releaseLicences(): List<Pair<String, List<String>>> {
    val factory = javax.xml.parsers.DocumentBuilderFactory.newInstance().apply {
        setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
    }
    fun pomOf(id: String): org.w3c.dom.Element? = runCatching {
        val conf = configurations.detachedConfiguration(dependencies.create("$id@pom")).apply { isTransitive = false }
        factory.newDocumentBuilder().parse(conf.singleFile).documentElement
    }.getOrNull()
    fun child(e: org.w3c.dom.Element, name: String): org.w3c.dom.Element? {
        val nodes = e.childNodes
        for (i in 0 until nodes.length) {
            val n = nodes.item(i)
            if (n is org.w3c.dom.Element && n.tagName == name) return n
        }
        return null
    }
    fun licenses(id: String, depth: Int = 0): List<String> {
        val pom = pomOf(id) ?: return emptyList()
        val own = child(pom, "licenses")?.getElementsByTagName("name")?.let { list ->
            (0 until list.length).map { list.item(it).textContent.trim() }
        }.orEmpty()
        if (own.isNotEmpty() || depth > 4) return own
        val parent = child(pom, "parent") ?: return emptyList()
        val pid = listOf("groupId", "artifactId", "version").joinToString(":") { child(parent, it)?.textContent?.trim().orEmpty() }
        return licenses(pid, depth + 1)
    }
    return configurations.getByName("releaseRuntimeClasspath").incoming.resolutionResult.allComponents
        .mapNotNull { it.id as? ModuleComponentIdentifier }
        .distinctBy { "${it.group}:${it.module}" }
        .sortedBy { "${it.group}:${it.module}" }
        .map { m -> "${m.group}:${m.module}:${m.version}" to licenses("${m.group}:${m.module}:${m.version}") }
}

/** The notice shown in Settings > Open-source licences: the libraries by licence, then the licence texts. */
fun licenceNotice(rows: List<Pair<String, List<String>>>): String {
    fun kind(names: List<String>): String {
        val lower = names.map { it.lowercase() }
        val apache = lower.any { "apache" in it }
        val bsd = lower.any { "bsd" in it }
        val mit = lower.any { "mit" in it }
        return when {
            apache && bsd -> "Apache License 2.0 and BSD 3-Clause License"
            apache -> "Apache License 2.0"
            mit -> "MIT License"
            bsd -> "BSD 3-Clause License"
            else -> names.joinToString("; ")
        }
    }
    val groups = rows.groupBy({ kind(it.second) }, { it.first.substringBeforeLast(':') }).toSortedMap()
    val rule = "=".repeat(40)
    return buildString {
        appendLine("Stock Counter is free software under the MIT License. It is built with these open-source libraries.")
        groups.forEach { (licence, ids) ->
            appendLine()
            appendLine(licence)
            ids.forEach { appendLine("  $it") }
        }
        if (groups.keys.any { "BSD" in it }) {
            appendLine()
            appendLine("Parts of the libraries listed under the BSD 3-Clause License are licensed under it; see")
            appendLine("https://opensource.org/licenses/BSD-3-Clause and the source code of those libraries for their copyright notices.")
        }
        appendLine()
        appendLine(rule)
        appendLine("Apache License 2.0")
        appendLine()
        appendLine(file("licences/apache-2.0.txt").readText().trimEnd())
        if (groups.keys.any { "MIT" in it }) {
            appendLine()
            appendLine(rule)
            appendLine("MIT License (org.checkerframework:checker-qual)")
            appendLine()
            appendLine(file("licences/checker-qual.txt").readText().trimEnd())
        }
    }
}

val licenceNoticeFile = file("src/main/assets/third-party-licences.txt")

tasks.register("updateLicenceNotice") {
    group = "build"
    description = "Writes the open-source licence notice shown in the app."
    notCompatibleWithConfigurationCache("Resolves the POM files of dependencies while running")
    doLast {
        licenceNoticeFile.writeText(licenceNotice(releaseLicences()))
        logger.lifecycle("Wrote ${licenceNoticeFile.relativeTo(rootDir)}")
    }
}

tasks.register("checkLicenses") {
    group = "verification"
    description = "Checks that the libraries in the release APK use MIT-compatible licences and that the notice in the app lists them."
    notCompatibleWithConfigurationCache("Resolves the POM files of dependencies while running")
    val report = layout.buildDirectory.file("reports/licenses.txt")
    doLast {
        val allowed = listOf("apache", "mit", "bsd", "public domain")
        val rows = releaseLicences()
        val bad = rows.filter { (_, l) -> l.isEmpty() || l.none { name -> allowed.any { name.lowercase().contains(it) } } }
        val file = report.get().asFile
        file.parentFile.mkdirs()
        file.writeText(rows.joinToString("") { (id, l) -> "$id\t${l.joinToString("; ").ifEmpty { "UNKNOWN" }}\n" })
        if (bad.isNotEmpty()) {
            throw GradleException("Libraries without an allowed licence:\n" + bad.joinToString("\n") { (id, l) -> "  $id: ${l.ifEmpty { listOf("unknown") }}" })
        }
        if (!licenceNoticeFile.exists() || licenceNoticeFile.readText() != licenceNotice(rows)) {
            throw GradleException("The licence notice in the app is out of date. Run ./gradlew updateLicenceNotice and commit the result.")
        }
        logger.lifecycle("All ${rows.size} libraries have allowed licences. Report: ${file.relativeTo(rootDir)}")
    }
}
