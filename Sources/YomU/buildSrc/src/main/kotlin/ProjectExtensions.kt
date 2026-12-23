package yokai.build

import org.gradle.api.Project
import java.io.File

val Project.generatedBuildDir: File
    get() = layout.buildDirectory.dir("generated/yokai").get().asFile
