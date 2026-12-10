plugins {
    id("buildsrc.convention.kotlin-jvm")
}

dependencies {
    api(project(":runtime:starters:keel-runtime-core-starter"))
    api(project(":runtime:keel-runtime-endpoint-http"))
    api(libs.spring.web.mvc)
    api(libs.spring.tomcat)
    implementation(libs.spring.boot.starter)

    testImplementation(libs.spring.boot.starter.test) {
        exclude(group = "org.junit.vintage", module = "junit-vintage-engine")
    }
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}
