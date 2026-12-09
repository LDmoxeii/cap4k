tasks.register("prepareFunctionalRepo") {
    group = "verification"
    description =
        "Publishes cap4k runtime modules consumed by pipeline functional fixtures into build/functional-repo."
    dependsOn(
        provider {
            subprojects.flatMap { project ->
                project.tasks.matching { task ->
                    task.name == "publishFunctionalPublicationToFunctionalRepoRepository" ||
                        task.name == "publishFunctionalAliasPublicationToFunctionalRepoRepository"
                }
            }
        }
    )
}
