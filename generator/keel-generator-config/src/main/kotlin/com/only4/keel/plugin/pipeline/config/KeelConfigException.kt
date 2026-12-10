package com.only4.keel.plugin.pipeline.config

/**
 * `keel.yaml` 配置错误。消息固定以 `[keel.yaml] <键路径>` 开头，便于 CLI 直接透出。
 */
class KeelConfigException(
    val path: String,
    detail: String,
    cause: Throwable? = null,
) : RuntimeException(
    if (path.isBlank()) {
        "[keel.yaml] $detail"
    } else {
        "[keel.yaml] $path: $detail"
    },
    cause,
)
