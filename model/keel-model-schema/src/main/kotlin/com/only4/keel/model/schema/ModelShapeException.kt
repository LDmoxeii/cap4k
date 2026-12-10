package com.only4.keel.model.schema

/**
 * 单个文件或装配结果未通过模型 schema 校验。
 *
 * [file] 只保留文件名（不含目录），[path] 是点分键路径（数组下标写成 `[n]`）。
 */
class ModelShapeException(
    val file: String,
    val path: String,
    val detail: String,
) : RuntimeException(if (path.isBlank()) "[$file] $detail" else "[$file] $path: $detail")
