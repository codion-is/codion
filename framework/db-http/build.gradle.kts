dependencies {
    api(project(":codion-framework-db"))

    implementation(project(":codion-framework-json-domain"))
    implementation(project(":codion-framework-json-db"))

    implementation(libs.slf4j.api)

    testImplementation(project(":codion-common-rmi"))
    testImplementation(project(":codion-framework-db-rmi"))
    testImplementation(project(":codion-framework-server"))
    testImplementation(project(":codion-framework-servlet"))

    testRuntimeOnly(project(":codion-plugin-hikari-pool"))
    testRuntimeOnly(project(":codion-dbms-h2"))
    testRuntimeOnly(libs.h2)
}

tasks.test {
    // The default is no socket timeout, matching RMI - right for an application, wrong for a test run, where a
    // server that accepts the connection and never answers should fail the test rather than hang the build.
    systemProperty("codion.client.http.socketTimeout", "30000")
    // The https tests trust the server's certificate through the default trust store, set as the JVM starts,
    // the default ssl context being created once, on its first use anywhere in the JVM
    systemProperty("javax.net.ssl.trustStore", rootProject.file("framework/server/src/main/config/truststore.jks").absolutePath)
    systemProperty("javax.net.ssl.trustStorePassword", "changeit")
}
