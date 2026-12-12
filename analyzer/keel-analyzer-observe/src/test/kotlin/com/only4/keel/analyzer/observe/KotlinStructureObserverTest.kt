package com.only4.keel.analyzer.observe

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class KotlinStructureObserverTest {
    @Test
    fun `observes declaration structure and anchored signature references across Kotlin files`() {
        val model = KotlinObservationSource(
            "domain/src/Domain.kt",
            """
                package demo.domain

                interface Resource
                class Owner
            """.trimIndent() + "\n",
        )
        val use = KotlinObservationSource(
            "app\\src\\Use.kt",
            """
                package demo.app

                import demo.domain.Owner as Person
                import demo.domain.Resource

                // UTF-8 text before the declaration: 数据 🌲
                class Record(
                    val owner: Person,
                ) : Resource {
                    class Nested
                    val owners: List<
                        demo.domain.Owner?
                    > = emptyList()
                    fun from(input: Nested): Person = TODO()
                }
            """.trimIndent() + "\n",
        )
        val canonicalIds = mapOf("demo.app.Record" to "aggregate:record", "demo.domain.Owner" to "aggregate:owner")
        val graph = KotlinStructureObserver.observe(listOf(model, use), canonicalIds)
        val observedFile = "app/src/Use.kt"

        assertTrue(graph.complete)
        assertTrue(ObservationNode("aggregate:record", "class", observedFile, 7) in graph.nodes)
        assertTrue(ObservationNode("demo.app.Record.owner", "property", observedFile, 8) in graph.nodes)
        assertTrue(ObservationRelationship("aggregate:record", "demo.domain.Resource", "inherits", observedFile, 9) in graph.relationships)
        assertTrue(ObservationRelationship("aggregate:record", "demo.app.Record.owner", "contains", observedFile, 8) in graph.relationships)
        assertTrue(ObservationRelationship("demo.app.Record.owner", "aggregate:owner", "references-type", observedFile, 8) in graph.relationships)
        assertTrue(ObservationRelationship("demo.app.Record.owners", "aggregate:owner", "references-type", observedFile, 12) in graph.relationships)
        assertTrue(ObservationRelationship("demo.app.Record.from", "demo.app.Record.Nested", "references-type", observedFile, 14) in graph.relationships)
        assertTrue(ObservationRelationship("demo.app.Record.from", "aggregate:owner", "references-type", observedFile, 14) in graph.relationships)
        assertEquals(graph, KotlinStructureObserver.observe(listOf(use, model), canonicalIds))
    }

    @Test
    fun `recovers declarations around Git diff3 markers without changing anchors`() {
        val source = KotlinObservationSource(
            "domain/Record.kt",
            """
                package demo

                class Target
                <<<<<<< HEAD
                val current: Target? = null
                ||||||| base
                val original: Target? = null
                =======
                val incoming: Target? = null
                >>>>>>> incoming
                val after: Target? = null
            """.trimIndent().replace("\n", "\r\n") + "\r\n",
        )
        val graph = KotlinStructureObserver.observe(listOf(source))

        assertFalse(graph.complete)
        assertEquals(listOf("demo.Target", "demo.current", "demo.original", "demo.incoming", "demo.after"), graph.nodes.map { it.id })
        assertEquals(
            listOf(5, 7, 9, 11),
            graph.relationships.filter { it.kind == "references-type" }.map { it.sourceLine },
        )
        assertTrue(graph.relationships.all { it.to == "demo.Target" && it.sourceFile == source.sourceFile })
    }

    @Test
    fun `marks tree-sitter syntax errors partial even without conflict markers`() {
        val graph = KotlinStructureObserver.observe(
            listOf(KotlinObservationSource("Broken.kt", "package demo\n\nclass Before\n\nval unfinished =")),
        )

        assertFalse(graph.complete)
        assertTrue(ObservationNode("demo.Before", "class", "Broken.kt", 3) in graph.nodes)
    }

    @Test
    fun `does not mistake a valid raw string fixture for an unresolved conflict`() {
        val quote = "\"\"\""
        val source = KotlinObservationSource(
            "Example.kt",
            """
                val example = $quote
                <<<<<<< HEAD
                current
                =======
                incoming
                >>>>>>> remote
                $quote
                class After
            """.trimIndent() + "\n",
        )
        val graph = KotlinStructureObserver.observe(listOf(source))

        assertTrue(graph.complete)
        assertTrue(ObservationNode("After", "class", "Example.kt", 8) in graph.nodes)
        assertFalse(KotlinStructureObserver.observe(listOf(source.copy(hasConflictMarkers = true))).complete)
    }

    @Test
    fun `does not resolve bare type names by global proximity or across ambiguous imports`() {
        val left = KotlinObservationSource(
            "Left.kt",
            "package left\n\nclass Shared\nclass Sole\nclass Generic<Shared>(val value: Shared)\n",
        )
        val right = KotlinObservationSource("Right.kt", "package right\n\nclass Shared\n")
        val noImport = KotlinObservationSource("NoImport.kt", "package none\n\nval missing: Sole? = null\n")
        val consumer = KotlinObservationSource(
            "Consumer.kt",
            """
                package consumer

                import left.*
                import right.*

                class Ambiguous(val value: Shared)
                val exact: left.Shared? = null
            """.trimIndent() + "\n",
        )
        // An explicit import from outside the source set must not resolve to an unrelated observed type.
        val explicit = KotlinObservationSource(
            "Explicit.kt",
            "package left\n\nimport outside.Shared\n\nval missing: Shared? = null\n",
        )
        val graph = KotlinStructureObserver.observe(listOf(left, right, noImport, consumer, explicit))

        assertTrue(graph.complete)
        assertEquals(
            listOf(ObservationRelationship("consumer.exact", "left.Shared", "references-type", "Consumer.kt", 7)),
            graph.relationships.filter { it.kind == "references-type" },
        )
    }

    @Test
    fun `keeps overloads and duplicate type declarations distinct without assigning ambiguous canonical IDs`() {
        val graph = KotlinStructureObserver.observe(
            listOf(
                KotlinObservationSource(
                    "A.kt",
                    "package demo\n\nclass Target\nfun adapt(input: Target) = input\nfun adapt(input: Int) = input\n",
                    hasConflictMarkers = true,
                ),
                KotlinObservationSource("B.kt", "package demo\n\nclass Target\nval use: Target? = null\n"),
            ),
            mapOf("demo.Target" to "target", "demo.adapt" to "operation:adapt"),
        )

        assertFalse(graph.complete)
        assertEquals(5, graph.nodes.size)
        assertEquals(5, graph.nodes.map { it.id }.toSet().size)
        assertTrue(graph.nodes.none { it.id == "target" || it.id == "operation:adapt" })
        assertTrue(graph.relationships.isEmpty())
    }
}
