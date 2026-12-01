dependencies {
    api(project(":codion-common-utilities"))

    implementation(libs.slf4j.api)
    implementation(libs.ayza)
}

// The keystore of the ssl tests, on the test classpath, for a keystore specified on the classpath
sourceSets.test.get().resources.srcDir(rootProject.file("framework/server/src/main/config"))

tasks.processTestResources {
    dependsOn(tasks.named("createServerKeystore"))
}