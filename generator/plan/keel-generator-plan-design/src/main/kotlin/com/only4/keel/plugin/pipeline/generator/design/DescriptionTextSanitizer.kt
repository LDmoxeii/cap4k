package com.only4.keel.plugin.pipeline.generator.design

internal fun String.toKDocCommentText(): String =
    replace("*/", "* /")
        .lineSequence()
        .joinToString("\n * ")

