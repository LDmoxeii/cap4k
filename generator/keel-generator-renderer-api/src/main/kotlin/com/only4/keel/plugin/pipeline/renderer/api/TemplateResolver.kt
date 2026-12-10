package com.only4.keel.plugin.pipeline.renderer.api

interface TemplateResolver {
    fun resolve(templateId: String): String
}
