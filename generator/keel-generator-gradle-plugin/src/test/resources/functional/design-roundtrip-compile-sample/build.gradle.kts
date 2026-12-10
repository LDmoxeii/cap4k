plugins {
    id("io.github.ldmoxeii.keel.pipeline")
}

val schemaScriptPath = layout.projectDirectory.file("schema.sql").asFile.absolutePath.replace("\\", "/")
val databaseName = "cap4k_roundtrip_" +
    rootProject.projectDir.absolutePath.hashCode().toUInt().toString(16)
