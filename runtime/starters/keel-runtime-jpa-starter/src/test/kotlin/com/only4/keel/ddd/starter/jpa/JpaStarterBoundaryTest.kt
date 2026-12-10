package com.only4.keel.ddd.starter.jpa

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class JpaStarterBoundaryTest {
    @Test
    fun `imports only JPA owned auto configurations`() {
        assertEquals(
            setOf(
                "com.only4.keel.ddd.domain.repo.JpaRepositoryAutoConfiguration",
                "com.only4.keel.ddd.domain.web.ClearDomainContextAutoConfiguration",
            ),
            ownAutoConfigurationImports("JpaRepositoryAutoConfiguration"),
        )
    }

    @Test
    fun `JPA starter does not select advanced implementations`() {
        assertNotOnClasspath("com.only4.keel.ddd.application.distributed.locker.JdbcLocker")
        assertNotOnClasspath("com.only4.keel.ddd.application.saga.JpaSagaRecordRepository")
        assertNotOnClasspath("com.only4.keel.ddd.application.command.JpaCommandRecordRepository")
        assertNotOnClasspath("com.only4.keel.ddd.domain.event.JpaEventRecordRepository")
    }

    private fun ownAutoConfigurationImports(marker: String): Set<String> =
        javaClass.classLoader
            .getResources("META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports")
            .toList()
            .map { resource -> resource.readText().lineSequence().filter(String::isNotBlank).toSet() }
            .single { imports -> imports.any { it.contains(marker) } }

    private fun assertNotOnClasspath(className: String) {
        assertThrows(ClassNotFoundException::class.java) { Class.forName(className) }
    }
}
