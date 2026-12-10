plugins { application }

dependencies {
    implementation(platform("org.springframework.boot:spring-boot-dependencies:3.5.6"))
    implementation(project(":provider-adapter"))
    implementation("io.github.ldmoxeii:keel-runtime-core-starter:0.6.0-dev")
    implementation("io.github.ldmoxeii:keel-runtime-endpoint-rpc-http-starter:0.6.0-dev")
    implementation("org.springframework.boot:spring-boot")
    implementation("org.springframework.boot:spring-boot-autoconfigure")
}

application { mainClass.set("demo.providerstart.ProviderApplicationKt") }
