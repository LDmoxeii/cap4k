tasks.register("prepareFunctionalRepo") {
    group = "verification"
    description =
        "Publishes modules consumed by pipeline functional fixtures into the local functional repository."
    dependsOn(
        provider {
            subprojects.flatMap { project ->
                project.tasks.matching { task ->
                    task.name == "publishFunctionalPublicationToFunctionalRepoRepository"
                }
            }
        }
    )
}
