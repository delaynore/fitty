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

    private fun sourceRoot(): File =
        listOf(File("src/main/java/com/delaynore/fitty"), File("app/src/main/java/com/delaynore/fitty"))
            .first(File::isDirectory)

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
