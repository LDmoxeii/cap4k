package com.only4.keel.model.view.ddl

import com.only4.keel.model.loader.KeelModel
import com.only4.keel.model.loader.KeelModelLoader
import com.only4.keel.model.loader.ModelPaths
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

class DdlRendererTest {

    private val examplesDir: Path =
        Paths.get(System.getProperty("keel.examples.dir") ?: error("缺少 system property keel.examples.dir"))

    private fun loadExamples(): KeelModel = KeelModelLoader.load(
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

    @Test
    fun rendersExpectedSchema() {
        val expected = Files.readString(examplesDir.resolve("expected-schema.sql"))
        assertEquals(expected, DdlRenderer.render(loadExamples()))
    }

    @Test
    fun rendersByteIdenticalOnSecondRun() {
        val model = loadExamples()
        assertEquals(DdlRenderer.render(model), DdlRenderer.render(model))
    }

    @Test
    fun readModelHasNoTable() {
        val sql = DdlRenderer.render(loadExamples())
        assertFalse(sql.contains("demand_summary"))
        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS website_demand"))
        assertTrue(sql.contains("FOREIGN KEY (customer_id) REFERENCES website_customer (id)"))
    }
}
