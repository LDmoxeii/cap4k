package com.only4.keel.plugin.pipeline.config

import com.only4.keel.plugin.pipeline.api.ConflictPolicy
import com.only4.keel.plugin.pipeline.api.ProjectLayout
import com.only4.keel.plugin.pipeline.api.TypeRegistryConverterKind
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class KeelConfigLoaderTest {

    @Test
    fun parsesFullExampleIntoProjectConfig(@TempDir projectDir: Path) {
        writeConfig(
            projectDir,
            """
            project:
              basePackage: com.acme.demo
              layout: multi-module

            modules:
              contract: contract
              domain: domain
              application: application
              adapter: adapter
              start: start

            model:
              dir: model
              include: ["*.model.yaml"]

            types:
              registry:
                Money:
                  fqn: java.math.BigDecimal
                  converter: { kind: nested }
                Payload:
                  fqn: com.acme.types.Payload
                  converter: { kind: explicit, fqn: com.acme.types.PayloadConverter }
                Plain:
                  fqn: com.acme.types.Plain
                  converter: { kind: none }
              registryFile: ""
              enumManifests: [manifests/enums.yaml]
              valueObjectManifests: [manifests/value-objects.yaml]

            sources:
              design-json:
                options:
                  files: ["design/design.json"]
                  maxDepth: 3
                  strict: true
                  ratio: 0.5
                  tags: [alpha, beta]
                  nested: { enabled: false }

            generators:
              aggregate:
                options:
                  unsupportedTablePolicy: SKIP

            templates:
              preset: ddd-default
              overrideDirs: [codegen/templates, shared/templates]
              conflictPolicy: overwrite
              templateConflictPolicies:
                design/command.kt.peb: fail

            artifactLayout:
              designCommand:
                packageRoot: app.commands
                packageSuffix: gen
                defaultPackage: default
              valueObject:
                id: types/value-object

            managedFields:
              identifierDefaultPolicy: identifier.uuid7
              columnPolicyDefaults:
                createdAt: enrichment.audit-time.created-at
            """.trimIndent(),
        )

        val loaded = KeelConfigLoader.load(projectDir)
        val config = loaded.config

        assertEquals(projectDir.toAbsolutePath().normalize(), loaded.projectDir)
        assertEquals("com.acme.demo", config.basePackage)
        assertEquals(ProjectLayout.MULTI_MODULE, config.layout)
        assertEquals(
            mapOf(
                "contract" to "contract",
                "domain" to "domain",
                "application" to "application",
                "adapter" to "adapter",
                "start" to "start",
            ),
            config.modules,
        )

        assertEquals("", config.typeRegistry.registryFile)
        assertEquals(listOf("manifests/enums.yaml"), config.typeRegistry.enumManifestFiles)
        assertEquals(listOf("manifests/value-objects.yaml"), config.typeRegistry.valueObjectManifestFiles)
        assertEquals("java.math.BigDecimal", config.typeRegistry.entries.getValue("Money").fqn)
        assertEquals(
            TypeRegistryConverterKind.NESTED,
            config.typeRegistry.entries.getValue("Money").converter.kind,
        )
        assertEquals(
            TypeRegistryConverterKind.EXPLICIT,
            config.typeRegistry.entries.getValue("Payload").converter.kind,
        )
        assertEquals(
            "com.acme.types.PayloadConverter",
            config.typeRegistry.entries.getValue("Payload").converter.fqn,
        )
        assertEquals(
            TypeRegistryConverterKind.NONE,
            config.typeRegistry.entries.getValue("Plain").converter.kind,
        )

        val designOptions = config.sources.getValue("design-json").options
        assertEquals(listOf("design/design.json"), designOptions["files"])
        assertEquals(3, designOptions["maxDepth"])
        assertEquals(true, designOptions["strict"])
        assertEquals(0.5, designOptions["ratio"])
        assertEquals(listOf("alpha", "beta"), designOptions["tags"])
        assertEquals(mapOf("enabled" to false), designOptions["nested"])
        assertEquals("SKIP", config.generators.getValue("aggregate").options["unsupportedTablePolicy"])

        assertEquals("ddd-default", config.templates.preset)
        assertEquals(
            listOf(
                projectDir.toAbsolutePath().normalize().resolve("codegen/templates").toString(),
                projectDir.toAbsolutePath().normalize().resolve("shared/templates").toString(),
            ),
            config.templates.overrideDirs,
        )
        assertEquals(ConflictPolicy.OVERWRITE, config.templates.conflictPolicy)
        assertEquals(
            ConflictPolicy.FAIL,
            config.templates.templateConflictPolicies.getValue("design/command.kt.peb"),
        )

        assertEquals("domain.aggregates", config.artifactLayout.aggregate.packageRoot)
        assertEquals("app.commands", config.artifactLayout.designCommand.packageRoot)
        assertEquals("gen", config.artifactLayout.designCommand.packageSuffix)
        assertEquals("default", config.artifactLayout.designCommand.defaultPackage)
        assertEquals("types/value-object", config.artifactLayout.valueObject.id)

        assertEquals("identifier.uuid7", config.managedFields.identifierDefaultPolicy)
        assertEquals(
            "enrichment.audit-time.created-at",
            config.managedFields.columnPolicyDefaults.getValue("createdAt"),
        )
    }

    @Test
    fun singleModuleLayoutUsesProjectRootForEveryRole(@TempDir projectDir: Path) {
        writeConfig(
            projectDir,
            """
            project:
              basePackage: com.acme.single
              layout: single-module
            """.trimIndent(),
        )

        val config = KeelConfigLoader.load(projectDir).config

        assertEquals(ProjectLayout.SINGLE_MODULE, config.layout)
        assertEquals(emptyMap<String, String>(), config.modules)
        assertEquals("", config.moduleRootOrNull("domain"))
        assertEquals("", config.moduleRootOrNull("application"))
        assertEquals("", config.moduleRootOrNull("unknown-role"))
    }

    @Test
    fun unknownKeyFailsWithKeyPath(@TempDir projectDir: Path) {
        writeConfig(
            projectDir,
            """
            project:
              basePackage: com.acme.demo
              unexpected: true
            """.trimIndent(),
        )

        val failure = assertThrows<KeelConfigException> { KeelConfigLoader.load(projectDir) }

        assertTrue(failure.message.orEmpty().startsWith("[keel.yaml] project.unexpected:"))
        assertTrue(failure.message.orEmpty().contains("未知键 unexpected"))
    }

    @Test
    fun retiredFlowAndDrawingBoardOutputRootsFailAsUnknownKeys(@TempDir projectDir: Path) {
        listOf("flow", "drawingBoard").forEach { retiredKey ->
            writeConfig(
                projectDir,
                """
                project:
                  basePackage: com.acme.demo
                  layout: single-module
                artifactLayout:
                  $retiredKey:
                    outputRoot: flows
                """.trimIndent(),
            )

            val failure = assertThrows<KeelConfigException> { KeelConfigLoader.load(projectDir) }

            assertTrue(failure.message.orEmpty().startsWith("[keel.yaml] artifactLayout.$retiredKey:"))
            assertTrue(failure.message.orEmpty().contains("未知键 $retiredKey"))
        }
    }

    @Test
    fun duplicateKeyFailsWithKeyPath(@TempDir projectDir: Path) {
        writeConfig(
            projectDir,
            """
            project:
              basePackage: com.acme.demo
              basePackage: com.acme.other
            """.trimIndent(),
        )

        val failure = assertThrows<KeelConfigException> { KeelConfigLoader.load(projectDir) }

        assertTrue(failure.message.orEmpty().startsWith("[keel.yaml] project.basePackage:"))
        assertTrue(failure.message.orEmpty().contains("重复键 basePackage"))
    }

    @Test
    fun duplicateNestedKeyFailsWithCompletePath(@TempDir projectDir: Path) {
        writeConfig(
            projectDir,
            """
            project:
              basePackage: com.acme.demo
              layout: single-module
            sources:
              design-json:
                options:
                  files: ["a.json"]
                  files: ["b.json"]
            """.trimIndent(),
        )

        val failure = assertThrows<KeelConfigException> { KeelConfigLoader.load(projectDir) }

        assertTrue(
            failure.message.orEmpty().startsWith("[keel.yaml] sources.design-json.options.files:"),
            failure.message,
        )
    }

    @Test
    fun registryFileKeepsLegacyConverterShapes(@TempDir projectDir: Path) {
        Files.writeString(
            projectDir.resolve("types.json"),
            """
            {
              "None": {"fqn": "com.acme.None", "converter": false},
              "Nested": {"fqn": "com.acme.Nested", "converter": "nested"},
              "Explicit": {"fqn": "com.acme.Explicit", "converter": "com.acme.ExplicitConverter"}
            }
            """.trimIndent(),
        )
        writeConfig(
            projectDir,
            """
            project:
              basePackage: com.acme.demo
              layout: single-module
            types:
              registryFile: types.json
            """.trimIndent(),
        )

        val entries = KeelConfigLoader.load(projectDir).config.typeRegistry.entries

        assertEquals(TypeRegistryConverterKind.NONE, entries.getValue("None").converter.kind)
        assertEquals(TypeRegistryConverterKind.NESTED, entries.getValue("Nested").converter.kind)
        assertEquals(TypeRegistryConverterKind.EXPLICIT, entries.getValue("Explicit").converter.kind)
        assertEquals("com.acme.ExplicitConverter", entries.getValue("Explicit").converter.fqn)
    }

    @Test
    fun typeMismatchFailsWithKeyPath(@TempDir projectDir: Path) {
        writeConfig(
            projectDir,
            """
            project:
              basePackage: com.acme.demo
              layout: multi-module
            modules:
              domain: 42
            """.trimIndent(),
        )

        val failure = assertThrows<KeelConfigException> { KeelConfigLoader.load(projectDir) }

        assertTrue(failure.message.orEmpty().startsWith("[keel.yaml] modules.domain:"))
        assertTrue(failure.message.orEmpty().contains("期望 字符串；实际 数字"))
    }

    @Test
    fun missingFileFails(@TempDir projectDir: Path) {
        val failure = assertThrows<KeelConfigException> { KeelConfigLoader.load(projectDir) }

        assertTrue(failure.message.orEmpty().startsWith("[keel.yaml]"))
        assertTrue(failure.message.orEmpty().contains("keel.yaml"))
    }

    @Test
    fun pathMustStayInsideProject(@TempDir projectDir: Path) {
        writeConfig(
            projectDir,
            """
            project:
              basePackage: com.acme.demo
              layout: multi-module
            modules:
              domain: C:/outside/domain
            """.trimIndent(),
        )
        val absoluteFailure = assertThrows<KeelConfigException> { KeelConfigLoader.load(projectDir) }
        assertTrue(absoluteFailure.message.orEmpty().startsWith("[keel.yaml] modules.domain:"))
        assertTrue(absoluteFailure.message.orEmpty().contains("绝对路径"))

        writeConfig(
            projectDir,
            """
            project:
              basePackage: com.acme.demo
              layout: multi-module
            modules:
              domain: ../outside
            """.trimIndent(),
        )
        val parentFailure = assertThrows<KeelConfigException> { KeelConfigLoader.load(projectDir) }
        assertTrue(parentFailure.message.orEmpty().startsWith("[keel.yaml] modules.domain:"))
        assertTrue(parentFailure.message.orEmpty().contains(".."))

        // Windows 盘符相对路径（`C:outside`、`C:`）不是仓库相对路径，不能因为当前平台不是 Windows 就放行。
        listOf("C:outside", "C:").forEach { driveRelative ->
            writeConfig(
                projectDir,
                """
                project:
                  basePackage: com.acme.demo
                  layout: multi-module
                modules:
                  domain: "$driveRelative"
                """.trimIndent(),
            )
            val driveRelativeFailure = assertThrows<KeelConfigException> { KeelConfigLoader.load(projectDir) }
            assertTrue(
                driveRelativeFailure.message.orEmpty().startsWith("[keel.yaml] modules.domain:"),
                driveRelativeFailure.message,
            )
            assertTrue(
                driveRelativeFailure.message.orEmpty().contains("绝对路径"),
                driveRelativeFailure.message,
            )
        }
    }

    @Test
    fun singleModuleRejectsModules(@TempDir projectDir: Path) {
        writeConfig(
            projectDir,
            """
            project:
              basePackage: com.acme.demo
              layout: single-module
            modules:
              domain: domain
            """.trimIndent(),
        )

        val failure = assertThrows<KeelConfigException> { KeelConfigLoader.load(projectDir) }

        assertTrue(failure.message.orEmpty().startsWith("[keel.yaml] modules:"))
        assertTrue(failure.message.orEmpty().contains("single-module"))
    }

    @Test
    fun missingProjectSectionFails(@TempDir projectDir: Path) {
        writeConfig(projectDir, "sources: {}")

        val failure = assertThrows<KeelConfigException> { KeelConfigLoader.load(projectDir) }

        assertTrue(failure.message.orEmpty().startsWith("[keel.yaml] project:"))
    }

    @Test
    fun modelSectionIsPassedThroughToModelLoader(@TempDir projectDir: Path) {
        writeConfig(
            projectDir,
            """
            project:
              basePackage: com.acme.demo
              layout: single-module
            model:
              dir: model
              include: ["*.model.yaml"]
              arbitrary:
                nested: value
            """.trimIndent(),
        )

        // D3：`model:` 的键由 keel-model-loader 负责，配置侧原样把子树交出去，不解释也不校验。
        val loaded = KeelConfigLoader.load(projectDir)

        assertEquals("model", loaded.yamlTree.get("model").get("dir").asText())
        assertEquals("value", loaded.yamlTree.get("model").get("arbitrary").get("nested").asText())
        assertNull(loaded.config.sources["model"])
    }

    @Test
    fun scalarsFollowYaml12CoreSchema(@TempDir projectDir: Path) {
        writeConfig(
            projectDir,
            """
            project:
              basePackage: com.acme.demo
              layout: single-module
            sources:
              design-json:
                options:
                  yesValue: yes
                  onValue: on
                  offValue: off
                  noValue: no
                  truthy: TRUE
                  falsey: false
                  count: 7
                  ratio: 0.5
            """.trimIndent(),
        )

        val options = KeelConfigLoader.load(projectDir).config.sources.getValue("design-json").options

        assertEquals("yes", options["yesValue"])
        assertEquals("on", options["onValue"])
        assertEquals("off", options["offValue"])
        assertEquals("no", options["noValue"])
        assertEquals(true, options["truthy"])
        assertEquals(false, options["falsey"])
        assertEquals(7, options["count"])
        assertEquals(0.5, options["ratio"])
    }

    @Test
    fun mergeKeyIsNotImplicitlyResolvedOutsideYaml12Core(@TempDir projectDir: Path) {
        writeConfig(
            projectDir,
            """
            project:
              <<:
                basePackage: com.acme.demo
                layout: single-module
            """.trimIndent(),
        )

        val failure = assertThrows<KeelConfigException> { KeelConfigLoader.load(projectDir) }

        assertTrue(failure.message.orEmpty().startsWith("[keel.yaml] project.<<:"), failure.message)
        assertTrue(failure.message.orEmpty().contains("未知键 <<"), failure.message)
    }

    private fun writeConfig(projectDir: Path, content: String) {
        Files.writeString(projectDir.resolve("keel.yaml"), content + "\n")
    }
}
