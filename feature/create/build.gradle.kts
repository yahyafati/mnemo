plugins {
    alias(libs.plugins.mnemo.kmp.feature)
}

roborazzi {
    // Baselines of the Robolectric screenshot tests; the tests name their own files.
    outputDir.set(layout.projectDirectory.dir("src/androidHostTest/screenshots"))
}

compose.resources {
    packageOfResClass = "com.yahyafati.mnemo.feature.create.resources"
}

// Spike E5 (editing roadmap, ADR 0016): Compose Rich Editor, on a throwaway branch only. Material and Material3 are
// excluded so Mnemo's Material3 pin (1.9.0, ADR 0010) holds: the round trip needs only RichTextState (foundation).
kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation("com.mohamedrejeb.richeditor:richeditor-compose:1.2.1") {
                exclude(group = "org.jetbrains.compose.material")
                exclude(group = "org.jetbrains.compose.material3")
            }
        }
    }
}
