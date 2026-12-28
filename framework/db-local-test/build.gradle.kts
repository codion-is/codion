import java.time.Duration

// Tests db-local on the databases supported, neither released nor a part of the build, apart from being compiled by it:
// ./gradlew databaseTest runs them on every database, embeddedDatabaseTest on those needing no Docker,
// and postgresqlTest, for example, on one
val embeddedDatabases = listOf("h2", "hsqldb", "derby", "sqlite")
val containerDatabases = listOf("postgresql", "oracle", "sqlserver", "mysql", "mariadb", "db2")

dependencies {
    implementation(project(":codion-framework-db-local"))
    implementation(project(":codion-framework-model"))
    implementation(project(":codion-framework-domain-db"))
    implementation(libs.junit.api)
    listOf("postgresql", "oracle-free", "mssqlserver", "mysql", "mariadb", "db2").forEach { implementation("org.testcontainers:testcontainers-$it:2.0.5") }

    (embeddedDatabases + containerDatabases).forEach { runtimeOnly(project(":codion-dbms-$it")) }

    // the versions to test with, whatever the other modules use
    runtimeOnly("com.h2database:h2:2.6.260")
    runtimeOnly("org.hsqldb:hsqldb:2.7.4")
    runtimeOnly("org.apache.derby:derby:10.17.1.0")
    runtimeOnly("org.apache.derby:derbytools:10.17.1.0")
    runtimeOnly("org.xerial:sqlite-jdbc:3.55.0.0")
    runtimeOnly("org.postgresql:postgresql:42.7.15")
    runtimeOnly("com.oracle.database.jdbc:ojdbc17:23.26.4.0.0")
    runtimeOnly("com.microsoft.sqlserver:mssql-jdbc:13.6.3.jre11")
    runtimeOnly("com.mysql:mysql-connector-j:26.10.0")
    runtimeOnly("org.mariadb.jdbc:mariadb-java-client:4.0.0")
    runtimeOnly("com.ibm.db2:jcc:12.1.5.0")
}

sonarqube {
    isSkipProject = true
}

fun databaseTest(database: String) = tasks.register<Test>("${database}Test") {
    group = "verification"
    description = "Runs the database tests on $database"
    // the tests are in the main source set, for every build to compile them
    testClassesDirs = sourceSets.main.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    useJUnitPlatform()
    systemProperty("codion.test.database", database)
    systemProperty("derby.stream.error.file", layout.buildDirectory.file("derby.log").get().asFile.path)
    // two connections may end up waiting for each other
    timeout = Duration.ofMinutes(10)
    // run when asked for, the database being no input Gradle knows of
    outputs.upToDateWhen { false }
}

val embeddedDatabaseTests = embeddedDatabases.map { databaseTest(it) }
val containerDatabaseTests = containerDatabases.map { databaseTest(it) }

tasks.register("embeddedDatabaseTest") {
    group = "verification"
    description = "Runs the database tests on the embedded databases"
    dependsOn(embeddedDatabaseTests)
}

tasks.register("databaseTest") {
    group = "verification"
    description = "Runs the database tests on every database"
    dependsOn(embeddedDatabaseTests, containerDatabaseTests)
}
