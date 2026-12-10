package com.only4.keel.model.view.ddl

import com.only4.keel.model.loader.KeelModelLoader
import com.only4.keel.model.loader.ModelPaths
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.nio.file.Path
import java.nio.file.Paths

class DdlOptionsTest {

    private val examplesDir: Path =
        Paths.get(System.getProperty("keel.examples.dir") ?: error("缺少 system property keel.examples.dir"))

    @Test
    fun defaultDialectIsH2() {
        assertEquals(SqlDialect.H2, DdlOptions().dialect)
        val model = KeelModelLoader.load(
            ModelPaths(
                examplesDir,
                listOf(
                    "_shared.model.yaml",
                    "website-customer.model.yaml",
                    "website-demand.model.yaml",
                    "website-demand.api.model.yaml",
                ),
            ),
        )
        assertEquals(
            DdlRenderer.render(model),
            DdlRenderer.render(model, DdlOptions(SqlDialect.H2)),
        )
    }
}
