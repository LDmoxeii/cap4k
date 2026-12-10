package com.only4.keel.model.schema

import com.fasterxml.jackson.databind.JsonNode
import com.networknt.schema.JsonNodePath
import com.networknt.schema.JsonSchema
import com.networknt.schema.JsonSchemaFactory
import com.networknt.schema.SpecVersion
import com.networknt.schema.ValidationMessage

/**
 * 模型切片与装配结果的局部形状校验入口。
 *
 * 只校验单对象内部形状；缺 `project.name`、`fields` 缺 `id`、`transport` 与
 * `method` / `path` 的联动、类型引用等跨键约束由 loader 负责。
 */
object ModelSchema {

    const val RESOURCE_PATH: String = "keel/model/model.schema.json"

    private val schema: JsonSchema by lazy {
        val stream = ModelSchema::class.java.classLoader.getResourceAsStream(RESOURCE_PATH)
            ?: error("模型 schema 资源缺失：$RESOURCE_PATH")
        stream.use { JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V7).getSchema(it) }
    }

    fun validate(model: JsonNode, fileName: String) {
        val errors = schema.validate(model).sortedWith(
            compareBy<ValidationMessage> { it.instanceLocation.toString() }.thenBy { it.message },
        )
        val first = errors.firstOrNull() ?: return
        throw ModelShapeException(fileName, toDotPath(first.instanceLocation), detail(first))
    }

    private fun detail(message: ValidationMessage): String {
        val text = message.message.substringAfter(": ", message.message)
        return "期望 $text；实际 不满足 model.schema.json"
    }

    private fun toDotPath(location: JsonNodePath): String {
        val builder = StringBuilder()
        for (index in 0 until location.nameCount) {
            val name = location.getName(index)
            if (name.toIntOrNull() != null) {
                builder.append('[').append(name).append(']')
            } else {
                if (builder.isNotEmpty()) builder.append('.')
                builder.append(name)
            }
        }
        return builder.toString()
    }
}
