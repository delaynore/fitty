package com.delaynore.fitty

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class ArchitectureBoundaryTest {
    @Test
    fun domainPackageHasNoAndroidComposeUiOrPlatformImports() {
        val domainDir = sourceRoot().resolve("domain")
        val forbidden = listOf("android.", "androidx.", "com.delaynore.fitty.ui.", "com.delaynore.fitty.platform.")
        val violations = findViolations(domainDir, forbidden)
        assertTrue("Forbidden imports in domain/:\n${violations.joinToString("\n")}", violations.isEmpty())
    }

    @Test
    fun dataPackageHasNoComposeUiOrNavigationImports() {
        val dataDir = sourceRoot().resolve("data")
        val forbidden = listOf("androidx.compose.", "com.delaynore.fitty.ui.", "com.delaynore.fitty.navigation.")
        val violations = findViolations(dataDir, forbidden)
        assertTrue("Forbidden imports in data/:\n${violations.joinToString("\n")}", violations.isEmpty())
    }

    @Test
    fun uiAndNavigationPackagesHaveNoRoomOrLocalDatabaseImports() {
        val forbidden = listOf("com.delaynore.fitty.data.local.", "androidx.room.", "android.database.sqlite.")
        val violations = listOf("ui", "navigation").flatMap { pkg ->
            findViolations(sourceRoot().resolve(pkg), forbidden)
        }
        assertTrue(
            "Forbidden imports in ui/ or navigation/:\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    @Test
    fun rawColorLiteralsAreConfinedToUiThemeColorKt() {
        val root = sourceRoot()
        val rawColorCall = Regex("""\bColor\s*\(\s*0x""")
        val namedColor = Regex("""\bColor\.([A-Za-z_][A-Za-z0-9_]*)""")
        val violations = root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filterNot { file ->
                val normalized = file.invariantSeparatorsPath
                normalized.endsWith("/ui/theme/Color.kt")
            }
            .flatMap { file ->
                val isMainActivity = file.name == "MainActivity.kt"
                file.readLines().mapIndexedNotNull { index, rawLine ->
                    val line = rawLine.substringBefore("//")
                    val hasHex = rawColorCall.containsMatchIn(line)
                    val badNamed = namedColor.findAll(line)
                        .map { it.groupValues[1] }
                        .any { name ->
                            name != "Transparent" &&
                                name != "Unspecified" &&
                                !(isMainActivity && name == "TRANSPARENT")
                        }
                    if (hasHex || badNamed) {
                        "${file.name}:${index + 1}: ${rawLine.trim()}"
                    } else {
                        null
                    }
                }.asSequence()
            }
            .toList()
        assertTrue(
            "Raw Color literals outside ui/theme/Color.kt:\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    @Test
    fun adHocRoundedCornerShapesAreConfinedToUiThemeShapeKt() {
        val root = sourceRoot()
        val roundedShapeCall = Regex("""\bRoundedCornerShape\s*\(""")
        val violations = root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filterNot { file ->
                val normalized = file.invariantSeparatorsPath
                normalized.endsWith("/ui/theme/Shape.kt") ||
                    normalized.endsWith("/ui/exercises/ExerciseVisuals.kt")
            }
            .flatMap { file ->
                file.readLines().mapIndexedNotNull { index, rawLine ->
                    val line = rawLine.substringBefore("//")
                    if (roundedShapeCall.containsMatchIn(line)) {
                        "${file.name}:${index + 1}: ${rawLine.trim()}"
                    } else {
                        null
                    }
                }.asSequence()
            }
            .toList()
        assertTrue(
            "Ad-hoc RoundedCornerShape(...) outside ui/theme/Shape.kt (use MaterialTheme.shapes or CircleShape):\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    @Test
    fun modalBottomSheetsAreConfinedToFittyModalSheetKt() {
        val root = sourceRoot()
        val modalSheetCall = Regex("""\bModalBottomSheet\s*\(""")
        val violations = root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filterNot { file -> file.invariantSeparatorsPath.endsWith("/ui/FittyModalSheet.kt") }
            .flatMap { file ->
                file.readLines().mapIndexedNotNull { index, rawLine ->
                    val line = rawLine.substringBefore("//")
                    if (modalSheetCall.containsMatchIn(line)) {
                        "${file.name}:${index + 1}: ${rawLine.trim()}"
                    } else {
                        null
                    }
                }.asSequence()
            }
            .toList()
        assertTrue(
            "Direct ModalBottomSheet(...) outside ui/FittyModalSheet.kt (use FittyModalSheet):\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    @Test
    fun adHocFontFamiliesAreConfinedToUiThemeTypeKt() {
        val root = sourceRoot()
        val fontFamilyCall = Regex("""\bFontFamily\s*\(""")
        val violations = root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filterNot { file -> file.invariantSeparatorsPath.endsWith("/ui/theme/Type.kt") }
            .flatMap { file ->
                file.readLines().mapIndexedNotNull { index, rawLine ->
                    val line = rawLine.substringBefore("//")
                    if (fontFamilyCall.containsMatchIn(line)) {
                        "${file.name}:${index + 1}: ${rawLine.trim()}"
                    } else {
                        null
                    }
                }.asSequence()
            }
            .toList()
        assertTrue(
            "Ad-hoc FontFamily(...) outside ui/theme/Type.kt (use MaterialTheme.typography or FittyTheme.typography):\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    @Test
    fun allRoomMigrationTestsAreAnnotatedWithMigrationTestAndHaveSchemaSnapshots() {
        val migrationTestFile = androidTestRoot().resolve("data/local/FittyDatabaseMigrationTest.kt")
        assertTrue("Missing FittyDatabaseMigrationTest.kt", migrationTestFile.isFile)
        val lines = migrationTestFile.readLines()
        val missingMigrationAnnotation = mutableListOf<String>()
        var sawTestAnnotation = false
        var sawMigrationAnnotation = false
        lines.forEachIndexed { index, rawLine ->
            val trimmed = rawLine.trim()
            when {
                trimmed == "@Test" -> sawTestAnnotation = true
                trimmed == "@MigrationTest" -> sawMigrationAnnotation = true
                trimmed.startsWith("@") || trimmed.isEmpty() -> Unit
                trimmed.contains("fun ") -> {
                    if (sawTestAnnotation && !sawMigrationAnnotation) {
                        missingMigrationAnnotation += "${migrationTestFile.name}:${index + 1}: $trimmed"
                    }
                    sawTestAnnotation = false
                    sawMigrationAnnotation = false
                }
                else -> {
                    sawTestAnnotation = false
                    sawMigrationAnnotation = false
                }
            }
        }
        assertTrue(
            "Every @Test in FittyDatabaseMigrationTest must also declare @MigrationTest:\n${missingMigrationAnnotation.joinToString("\n")}",
            missingMigrationAnnotation.isEmpty(),
        )

        val dbSource = sourceRoot().resolve("data/local/FittyDatabase.kt").readText()
        val versionMatch = Regex("""const\s+val\s+VERSION\s*=\s*(\d+)""").find(dbSource)
        val currentVersion = requireNotNull(versionMatch?.groupValues?.get(1)?.toInt()) {
            "Could not parse FittyDatabase.VERSION"
        }
        val schemasDir = appRoot().resolve("schemas/com.delaynore.fitty.data.local.FittyDatabase")
        val missingSchemas = (1..currentVersion)
            .filterNot { version -> schemasDir.resolve("$version.json").isFile }
        assertTrue(
            "Missing exported Room schema JSON files for versions: $missingSchemas in ${schemasDir.path}",
            missingSchemas.isEmpty(),
        )
    }

    @Test
    fun mainActivityComposeTestsUseFittyDatabaseRuleBeforeComposeRule() {
        val violations = unitTestRoot().walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { it.name != "ArchitectureBoundaryTest.kt" }
            .mapNotNull { file ->
                val text = file.readText()
                if (!text.contains("createAndroidComposeRule<MainActivity>()")) return@mapNotNull null
                val hasOrderedDbRule = Regex("""@get:Rule\s*\(\s*order\s*=\s*0\s*\)\s+val\s+\w+\s*=\s*FittyDatabaseRule\s*\(\s*\)""")
                    .containsMatchIn(text)
                val closesDbInAfter = Regex("""@After[\s\S]*?(deleteDatabase|closeDatabase)\s*\(""")
                    .containsMatchIn(text)
                when {
                    !hasOrderedDbRule -> "${file.name}: must declare @get:Rule(order = 0) val ... = FittyDatabaseRule() before createAndroidComposeRule<MainActivity>()"
                    closesDbInAfter -> "${file.name}: must not call deleteDatabase()/closeDatabase() in @After (use FittyDatabaseRule with order = 0)"
                    else -> null
                }
            }
            .toList()
        assertTrue(
            "MainActivity Compose tests must tear down Room via FittyDatabaseRule(order = 0):\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    @Test
    fun robolectricTestsDoNotOverrideSdkAwayFromCachedApi36() {
        val sdkOverride = Regex("""@Config\s*\([^)]*\bsdk\s*=\s*\[([^\]]+)\]""")
        val violations = unitTestRoot().walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { it.name != "ArchitectureBoundaryTest.kt" }
            .flatMap { file ->
                val text = file.readText()
                if (!text.contains("RobolectricTestRunner")) return@flatMap emptySequence()
                sdkOverride.findAll(text).mapNotNull { match ->
                    val sdks = match.groupValues[1].trim()
                    if (sdks != "36") "${file.name}: @Config(sdk = [$sdks]) must use sdk = [36] to match CI Robolectric cache" else null
                }
            }
            .toList()
        assertTrue(
            "Robolectric tests must use the cached API 36 SDK:\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    @Test
    fun glbAssetsHaveValidBinaryMagicHeader() {
        val assetsDir = appRoot().resolve("src/main/assets")
        if (!assetsDir.isDirectory) return
        val expectedMagic = byteArrayOf(0x67, 0x6C, 0x54, 0x46) // ASCII "glTF"
        val violations = assetsDir.walkTopDown()
            .filter { it.isFile && it.extension.equals("glb", ignoreCase = true) }
            .mapNotNull { file ->
                val header = file.inputStream().use { stream ->
                    val buffer = ByteArray(4)
                    val read = stream.read(buffer)
                    if (read < 4) ByteArray(0) else buffer
                }
                if (!header.contentEquals(expectedMagic)) {
                    val hex = header.joinToString(" ") { "%02X".format(it) }
                    "${file.name}: expected glTF magic (67 6C 54 46), got [$hex] (check for text redirection/BOM corruption)"
                } else {
                    null
                }
            }
            .toList()
        assertTrue(
            "Invalid binary .glb assets:\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    @Test
    fun uiPackageDoesNotUseSurfaceTonalElevation() {
        val tonalElevationCall = Regex("""\btonalElevation\s*=""")
        val violations = sourceRoot().resolve("ui").walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .flatMap { file ->
                file.readLines().mapIndexedNotNull { index, rawLine ->
                    val line = rawLine.substringBefore("//")
                    if (tonalElevationCall.containsMatchIn(line)) {
                        "${file.name}:${index + 1}: ${rawLine.trim()}"
                    } else {
                        null
                    }
                }.asSequence()
            }
            .toList()
        assertTrue(
            "tonalElevation in ui/ (use explicit MaterialTheme.colorScheme.surfaceContainer* roles instead):\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    @Test
    fun uiPackageDoesNotCallSystemCurrentTimeMillisDirectly() {
        val directTimeCall = Regex("""\bSystem\.currentTimeMillis\s*\(""")
        val violations = sourceRoot().resolve("ui").walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .flatMap { file ->
                file.readLines().mapIndexedNotNull { index, rawLine ->
                    val line = rawLine.substringBefore("//")
                    if (directTimeCall.containsMatchIn(line)) {
                        "${file.name}:${index + 1}: ${rawLine.trim()}"
                    } else {
                        null
                    }
                }.asSequence()
            }
            .toList()
        assertTrue(
            "Direct System.currentTimeMillis() call in ui/ (inject a clock lambda instead):\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    @Test
    fun newTextInputsUseDraftTextFieldInsteadOfOutlinedTextField() {
        val outlinedCall = Regex("""\bOutlinedTextField\s*\(""")
        val legacyAllowlist = setOf(
            "/ui/SetFields.kt",
            "/ui/history/HistoryExerciseCorrectionSheets.kt",
            "/ui/settings/DataManagementScreen.kt",
        )
        val violations = sourceRoot().resolve("ui").walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filterNot { file ->
                val normalized = file.invariantSeparatorsPath
                legacyAllowlist.any(normalized::endsWith)
            }
            .flatMap { file ->
                file.readLines().mapIndexedNotNull { index, rawLine ->
                    val line = rawLine.substringBefore("//")
                    if (outlinedCall.containsMatchIn(line)) {
                        "${file.name}:${index + 1}: ${rawLine.trim()}"
                    } else {
                        null
                    }
                }.asSequence()
            }
            .toList()
        assertTrue(
            "Direct OutlinedTextField(...) outside legacy allowlist (use DraftTextField per ADR-0002):\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    private fun appRoot(): File =
        listOf(File("."), File("app"))
            .first { it.resolve("src/main/java/com/delaynore/fitty").isDirectory }

    private fun sourceRoot(): File = appRoot().resolve("src/main/java/com/delaynore/fitty")

    private fun unitTestRoot(): File = appRoot().resolve("src/test/java/com/delaynore/fitty")

    private fun androidTestRoot(): File = appRoot().resolve("src/androidTest/java/com/delaynore/fitty")

    private fun findViolations(root: File, forbiddenPrefixes: List<String>): List<String> =
        root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .flatMap { file ->
                file.readLines()
                    .asSequence()
                    .filter { it.startsWith("import ") }
                    .map { it.removePrefix("import ").trim() }
                    .filter { imported -> forbiddenPrefixes.any(imported::startsWith) }
                    .map { "${file.name}: import $it" }
            }
            .toList()
}
