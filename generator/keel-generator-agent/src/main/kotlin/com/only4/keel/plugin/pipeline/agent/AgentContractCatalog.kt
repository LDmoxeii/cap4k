package com.only4.keel.plugin.pipeline.agent

import com.only4.keel.plugin.pipeline.api.KEEL_AGENT_ANALYSIS_SCHEMA
import com.only4.keel.plugin.pipeline.api.KEEL_AGENT_CAPABILITIES_SCHEMA
import com.only4.keel.plugin.pipeline.api.KEEL_AGENT_DIAGNOSTICS_SCHEMA
import com.only4.keel.plugin.pipeline.api.KEEL_AGENT_INPUTS_SCHEMA
import com.only4.keel.plugin.pipeline.api.KEEL_AGENT_OWNERSHIP_SCHEMA
import com.only4.keel.plugin.pipeline.api.KEEL_AGENT_PROJECT_SCHEMA
import com.only4.keel.plugin.pipeline.api.KEEL_AGENT_RUNTIME_SCHEMA

data class AgentSectionContract(
    val id: String,
    val path: String,
    val schema: String,
)

object AgentContractCatalog {
    val PROJECT = AgentSectionContract("project", "project.json", KEEL_AGENT_PROJECT_SCHEMA)
    val CAPABILITIES = AgentSectionContract("capabilities", "capabilities.json", KEEL_AGENT_CAPABILITIES_SCHEMA)
    val INPUTS = AgentSectionContract("inputs", "inputs.json", KEEL_AGENT_INPUTS_SCHEMA)
    val OWNERSHIP = AgentSectionContract("ownership", "ownership.json", KEEL_AGENT_OWNERSHIP_SCHEMA)
    val RUNTIME = AgentSectionContract("runtime", "runtime.json", KEEL_AGENT_RUNTIME_SCHEMA)
    val ANALYSIS = AgentSectionContract("analysis", "analysis.json", KEEL_AGENT_ANALYSIS_SCHEMA)
    val DIAGNOSTICS = AgentSectionContract("diagnostics", "diagnostics.json", KEEL_AGENT_DIAGNOSTICS_SCHEMA)

    val sections: List<AgentSectionContract> = listOf(
        PROJECT,
        CAPABILITIES,
        INPUTS,
        OWNERSHIP,
        RUNTIME,
        ANALYSIS,
        DIAGNOSTICS,
    )
}