dependencies {
    api(project(":codion-framework-db"))

    implementation(project(":codion-framework-db-local"))

    api(libs.junit.api)

    implementation(libs.slf4j.api)

    testRuntimeOnly(project(":codion-dbms-h2"))
    testRuntimeOnly(libs.h2)
}