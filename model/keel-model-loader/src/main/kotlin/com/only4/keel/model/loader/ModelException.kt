package com.only4.keel.model.loader

enum class ErrorCode {
    CONFIG,
    MODEL_SHAPE,
    DUPLICATE_DEFINITION,
    UNRESOLVED_REFERENCE,
}

/**
 * 模型装配失败。[file] 只保留文件名（不含目录），[path] 是点分键路径（数组下标写成 `[n]`）。
 */
class ModelException(
    val code: ErrorCode,
    val file: String,
    val path: String,
    message: String,
    cause: Throwable? = null,
) : RuntimeException(if (path.isBlank()) "[$file] $message" else "[$file] $path: $message", cause)
