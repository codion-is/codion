import com.github.benmanes.gradle.versions.updates.DependencyUpdatesTask
import com.vanniktech.maven.publish.*
import org.gradle.kotlin.dsl.support.serviceOf

plugins {
    id("org.sonarqube") version "7.6.0.18749"
    id("com.vanniktech.dependency.graph.generator") version "0.8.0"
    id("com.diffplug.spotless") version "8.12.0"
    id("org.gradlex.extra-java-module-info") version "1.14.2"
    id("com.vanniktech.maven.publish") version "0.37.0" apply false
    id("io.github.f-cramer.jasperreports") version "0.0.4"
}

configure(frameworkModules()) {
    apply(plugin = "java-library")
    apply(plugin = "com.vanniktech.maven.publish")
    apply(plugin = "com.vanniktech.dependency.graph.generator")

    tasks.clean {
        doLast {
            //clean intellij output dir as well
            file("out").delete()
        }
    }

    tasks.withType<Javadoc>().configureEach {
        val docletOptions = options as StandardJavadocDocletOptions
        docletOptions.links(
            "https://docs.oracle.com/en/java/javase/" + project.findProperty("jdkVersion") + "/docs/api/",
            "https://jspecify.dev/docs/api/"
        )
        docletOptions.encoding = "UTF-8"
        // The web fonts JDK 25's javadoc bundles by default are 4 MB in each javadoc jar, Maven Central limiting the monthly release size
        docletOptions.addBooleanOption("-no-fonts", true)
        // Hybrid snippets, javadoc verifying each inline copy against its region in the demos' javadoc packages
        docletOptions.addStringOption("-snippet-path", snippetSourceDirs().joinToString(File.pathSeparator) { it.absolutePath })
        docletOptions.addStringOption("-add-stylesheet", snippetStylesheet().absolutePath)
        inputs.files(snippetSourceDirs().map { dir -> fileTree(dir) { include("**/javadoc/**") } })
            .withPathSensitivity(PathSensitivity.RELATIVE)
        inputs.file(snippetStylesheet())
            .withPathSensitivity(PathSensitivity.RELATIVE)
    }

    // The javadoc jar is only built on publishing, so check runs javadoc, failing on broken links and drifted snippets
    tasks.named("check") {
        dependsOn(tasks.named("javadoc"))
    }

    tasks.withType<Jar>().configureEach {
        manifest {
            attributes["Implementation-Title"] = project.name
            attributes["Implementation-Version"] = project.version
            attributes["Implementation-Vendor"] = "Codion"
            attributes["Implementation-URL"] = "https://codion.is"
            attributes["Sealed"] = "true"
        }
    }

    configure<MavenPublishBaseExtension> {
        publishToMavenCentral()
        signAllPublications()
        configure(JavaLibrary(javadocJar = JavadocJar.Javadoc(), sourcesJar = SourcesJar.Sources()))
        coordinates("is.codion", project.name, project.version.toString())
        pom(codionPom("is.codion:" + project.name, "Codion Application Framework"))
    }
    requireSigningForMavenCentral()

    if (hasSonarqubeProperties()) {
        sonar {
            System.setProperty("sonar.projectVersion", project.version as String)
            System.setProperty("sonar.java.source", project.findProperty("jdkVersion").toString())
            System.setProperty("sonar.sourceEncoding", "UTF-8")
            System.setProperty("sonar.exclusions", "**/*TestDomain.java")
            System.setProperty("sonar.coverage.exclusions", "**/is/codion/framework/model/test/**,**/is/codion/framework/domain/test/**")
        }
    }

    tasks.named("test") {
        dependsOn(tasks.named("createServerKeystore"))
        finalizedBy(tasks.named("jacocoTestReport"))
    }

    // R8 rules in the jar, META-INF/proguard, keeping the names of the module's classes in an application minified by
    // R8, an Android release for example, Codion's message bundles being found by the names of their classes and its
    // loggers named for them. One rule per package of the module's own, the application's classes left to its rules.
    // Not allowing optimization, with which R8 merges classes, a merged class's name no longer its own.
    val mainSources = the<SourceSetContainer>().named("main")
    val r8Rules = tasks.register("r8Rules") {
        group = "build"
        description = "Generates the R8 rules keeping the names of the module's classes"
        val srcDirs = mainSources.map { it.java.srcDirs }
        val outputDir = layout.buildDirectory.dir("generated/r8")
        val rulesPath = "META-INF/proguard/${project.name}-names.pro"
        inputs.files(mainSources.map { it.java }).withPathSensitivity(PathSensitivity.RELATIVE)
        outputs.dir(outputDir)
        doLast {
            val packages = srcDirs.get().flatMap { srcDir ->
                srcDir.walkTopDown()
                    .filter { it.isFile && it.extension == "java" && it.name != "module-info.java" && it.name != "package-info.java" }
                    .map { it.parentFile.relativeTo(srcDir).invariantSeparatorsPath.replace('/', '.') }
                    .toList()
            }.toSortedSet()
            val rules = outputDir.get().file(rulesPath).asFile
            rules.parentFile.deleteRecursively()
            rules.parentFile.mkdirs()
            rules.writeText(
                "# Generated by Codion's build. Keeps the names of this module's classes in an application minified by R8,\n" +
                        "# Codion's message bundles being found by the names of their classes and its loggers named for them.\n" +
                        "# Shrinking remains, but not optimization, which merges classes, a merged class's name no longer its own.\n" +
                        "# Only the module's own packages are named.\n" +
                        packages.joinToString("") { "-keep,allowshrinking class $it.*\n" }
            )
        }
    }
    mainSources.configure {
        resources.srcDir(r8Rules)
    }
}

configure(bomModules()) {
    apply(plugin = "java-platform")
    apply(plugin = "com.vanniktech.maven.publish")

    configure<MavenPublishBaseExtension> {
        publishToMavenCentral()
        signAllPublications()
        configure(JavaPlatform())
        coordinates("is.codion", project.name, project.version.toString())
        pom(codionPom("is.codion:" + project.name, "Codion Application Framework BOM"))
    }
    requireSigningForMavenCentral()
}

// Publishing to Maven Central must be confirmed by typing YES, so it can't happen by accident
gradle.taskGraph.whenReady {
    if (publishingToMavenCentral(this)) {
        print("Publish Codion ${project.version} to Maven Central? Type YES to confirm: ")
        System.out.flush()
        if (System.`in`.bufferedReader().readLine()?.trim() != "YES") {
            throw GradleException("Publishing to Maven Central not confirmed")
        }
    }
}

val junitVersion = libs.versions.junit.get()

configure(subprojects.filter { it.name != "codion-framework-bom" && it.name != "codion-common-bom" }) {
    apply(plugin = "java")
    apply(plugin = "jacoco")
    apply(plugin = "com.diffplug.spotless")

    spotless {
        java {
            licenseHeaderFile(rootProject.file("documentation/src/misc/license_header")).yearSeparator(" - ")
            targetExclude(
                "src/main/java/is/codion/framework/db/local/QueryFormatter.java",
                "src/main/java/is/codion/swing/common/model/component/button/NullableToggleButtonModel.java",
                "src/main/java/is/codion/swing/common/ui/component/button/NullableCheckBox.java",
                "src/main/java/is/codion/swing/common/ui/component/combobox/Completion.java",
                "src/main/java/is/codion/swing/common/ui/component/combobox/CompletionDocument.java",
                "src/main/java/is/codion/swing/common/ui/component/image/ImagePane.java"
            )
        }
        format("javaMisc") {
            target("src/**/package-info.java", "src/**/module-info.java")
            licenseHeaderFile("${rootDir}/documentation/src/misc/license_header", "\\/\\*\\*").yearSeparator(" - ")
        }
    }

    testing {
        suites {
            getByName<JvmTestSuite>("test") {
                useJUnitJupiter(junitVersion)
                targets {
                    all {
                        testTask.configure {
                            systemProperty("codion.db.url", "jdbc:h2:mem:h2db")
                            systemProperty("codion.db.initScripts", "src/test/sql/create_h2_db.sql")
                            systemProperty("codion.db.urlScopedInstance", "true")
                            systemProperty("codion.test.user", "scott:tiger")
                        }
                    }
                }
            }
        }
    }

    // -PtestJdk=21 runs the tests on another JDK, the lowest supported one, before a release
    // -PtestZone=Asia/Kolkata runs the tests in another time zone, America/St_Johns by default,
    // a half-hour offset with daylight saving, so that nothing passes by being in UTC
    // -PtestLocale=en-US runs the tests in another locale, nb-NO by default, with a decimal comma, a no-break space
    // for grouping, a minus sign which is not the hyphen and aa sorted last, so that nothing passes by being in en-US
    tasks.withType<Test>().configureEach {
        project.findProperty("testJdk")?.let { testJdk ->
            javaLauncher = javaToolchains.launcherFor { languageVersion = JavaLanguageVersion.of(testJdk.toString()) }
        }
        systemProperty("user.timezone", project.findProperty("testZone") ?: "America/St_Johns")
        val testLocale = (project.findProperty("testLocale") ?: "nb-NO").toString()
        val (language, country) = testLocale.split("-")
        systemProperty("user.language", language)
        systemProperty("user.country", country)
        // Gradle does not count these two among the inputs of a test task, a change of locale would not run the tests again
        inputs.property("testLocale", testLocale)
    }

    // Built by JDK 25, to Java 21 bytecode and API
    java {
        toolchain {
            languageVersion = JavaLanguageVersion.of(25)
        }
    }

    tasks.withType<JavaCompile>().configureEach {
        options.release = 21
        options.encoding = "UTF-8"
        options.isDeprecation = true
        options.compilerArgs.addAll(listOf("--module-version", project.version.toString()))
    }

    tasks.withType<JacocoReport>().configureEach {
        reports {
            xml.required = true
            html.required = true
            csv.required = true
        }
        dependsOn(tasks.test)
    }

    tasks.register("createServerKeystore") {
        group = "other"
        description = "Creates a key and truststore pair to use when running server unit tests and demos with remote connection"

        val keystoreDir = rootProject.layout.projectDirectory.dir("framework/server/src/main/config")
        val keystore = keystoreDir.file("keystore.jks")
        val truststore = keystoreDir.file("truststore.jks")
        val certificate = keystoreDir.file("certificate.cer")
        val keyToolExecutable = System.getProperty("java.home") + "/bin/keytool"

        onlyIf { !keystore.asFile.exists() }

        val execOperations = project.serviceOf<ExecOperations>()
        doLast {
            execOperations.exec {
                executable = keyToolExecutable
                args = listOf(
                    "-genkeypair", "-keyalg", "RSA", "-keystore", keystore.asFile.absolutePath, "-storepass", "crappypass",
                    "-keypass", "crappypass", "-dname", "CN=Dummy, OU=dummy, O=dummy.org, C=DU", "-alias", "Alias",
                    "-storetype", "pkcs12", "-ext", "SAN=dns:localhost"
                )
            }
            execOperations.exec {
                executable = keyToolExecutable
                args = listOf(
                    "-exportcert", "-keystore", keystore.asFile.absolutePath, "-storepass", "crappypass",
                    "-alias", "Alias", "-rfc", "-file", certificate.asFile.absolutePath
                )
            }
            execOperations.exec {
                executable = keyToolExecutable
                args = listOf(
                    "-import", "-alias", "Alias", "-storepass", "changeit", "-file", certificate.asFile.absolutePath,
                    "-keystore", truststore.asFile.absolutePath, "-noprompt", "-storetype", "pkcs12"
                )
            }
            delete(certificate)
        }
    }
}

tasks.register("tagRelease") {
    group = "other"
    description = "Tags the current version as a release"

    val execOperations = project.serviceOf<ExecOperations>()
    doLast {
        if (project.version.toString().contains("SNAPSHOT")) {
            throw GradleException("Thou shalt not tag a snapshot release")
        }
        val tagName = "v" + project.version
        execOperations.exec { commandLine("git", "push", "dev") }
        execOperations.exec { commandLine("git", "push", "origin") }
        execOperations.exec { commandLine("git", "tag", "-a", tagName, "-m", "$tagName release") }
        execOperations.exec { commandLine("git", "push", "dev", tagName) }
        execOperations.exec { commandLine("git", "push", "origin", tagName) }
    }
}

fun isNonStable(version: String): Boolean {
    val stableKeyword = listOf("RELEASE", "FINAL", "GA").any { version.uppercase().contains(it) }
    val regex = "^[0-9,.v-]+(-r)?$".toRegex()
    val isStable = stableKeyword || regex.matches(version)
    return isStable.not()
}

tasks.withType<DependencyUpdatesTask> {
    rejectVersionIf {
        isNonStable(candidate.version)
    }
}

fun codionPom(pomName: String, pomDescription: String) = Action<MavenPom> {
    name = pomName
    description = pomDescription
    url = "https://codion.is"
    licenses {
        license {
            name = "GPL-3.0"
            url = "https://www.gnu.org/licenses/gpl-3.0.en.html"
        }
    }
    developers {
        developer {
            id = "bjorndarri"
            name = "Björn Darri Sigurðsson"
            email = "bjorndarri@gmail.com"
        }
    }
    scm {
        connection = "scm:git:git://github.com/codion-is/codion.git"
        developerConnection = "scm:git:git://github.com/codion-is/codion.git"
        url = "https://github.com/codion-is/codion"
    }
}

fun publishingToMavenCentral(taskGraph: TaskExecutionGraph): Boolean =
    taskGraph.allTasks.any { it is PublishToMavenRepository && it.repository.name == "mavenCentral" }

// Signing is required only when publishing to Maven Central, so a local Maven repository can be published to without
// a signatory, the publications still signed when one is configured. The plugin requires it for any non-SNAPSHOT version.
fun Project.requireSigningForMavenCentral() {
    configure<SigningExtension> {
        setRequired(provider { publishingToMavenCentral(gradle.taskGraph) })
    }
}

fun hasSonarqubeProperties(): Boolean {
    return project.hasProperty("systemProp.sonar.host.url") &&
            project.hasProperty("systemProp.sonar.login") &&
            project.hasProperty("systemProp.sonar.password")
}

fun snippetSourceDirs(): List<File> =
    listOf("demos/chinook/src/main/java", "demos/world/src/main/java", "demos/schemabrowser/src/main/java", "demos/manual/src/main/java")
        .map { rootProject.file(it) }

fun snippetStylesheet(): File = rootProject.file("documentation/src/docs/javadoc/snippets.css")

fun frameworkModules(): Iterable<Project> {
    return subprojects.filter { project ->
        !project.name.startsWith("demo") && project.name != "documentation" && project.name != "db-local-test" &&
                project.name != "codion-framework-bom" && project.name != "codion-common-bom"
    }
}

fun bomModules(): Iterable<Project> {
    return subprojects.filter { project ->
        project.name.endsWith("-bom")
    }
}