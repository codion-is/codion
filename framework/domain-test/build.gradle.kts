dependencies {
    api(project(":codion-framework-db"))

    implementation(project(":codion-framework-db-local"))
    implementation(project(":codion-framework-domain-db"))

    api(libs.junit.api)

    implementation(libs.slf4j.api)

    testRuntimeOnly(project(":codion-dbms-h2"))
    testRuntimeOnly(libs.h2)
}