import org.gradle.kotlin.dsl.support.serviceOf
import java.io.ByteArrayOutputStream
import java.util.*

plugins {
    id("org.asciidoctor.jvm.convert") version "4.0.5"
}

val documentationVersion = project.version.toString()

tasks.register<Copy>("generateModuleDependencyGraphs") {
    group = "documentation"
    description = "Copies the module dependency graphs to the asciidoc images folder"

    destinationDir = project.layout.buildDirectory.dir("asciidoc/images/modules").get().asFile

    frameworkModules().forEach { module ->
        dependsOn(module.tasks.named("generateDependencyGraph"))

        val graphFile = module.file("build/reports/dependency-graph/dependency-graph.svg")
        val relativePath = module.projectDir.relativeTo(rootDir).path

        from(graphFile) {
            into("$relativePath/build/reports/dependency-graph")
        }
    }
}

tasks.register("generateI18nValuesPage") {
    group = "documentation"
    description = "Generates the i18n asciidoc page"

    inputs.files(frameworkModules().filter { module ->
        module.plugins.hasPlugin("java")
    }.map { module ->
        module.sourceSets.main.get().resources.matching {
            include("**/*.properties")
        }
    })
    outputs.file(file("src/docs/asciidoc/technical/i18n-values.adoc"))
    outputs.cacheIf { true }

    doLast {
        val outputFile = file("src/docs/asciidoc/technical/i18n-values.adoc")
        val moduleFiles = mutableMapOf<String, List<File>>()

        frameworkModules().filter { module ->
            module.plugins.hasPlugin("java")
        }.forEach { module ->
            val files = module.sourceSets.main.get().resources.matching {
                include("**/*.properties")
            }.files.toList().sortedBy { it.path }
            if (files.isNotEmpty()) {
                moduleFiles[module.name] = files
            }
        }

        outputFile.writeText(generateI18nAsciidoc(moduleFiles))
    }
}

tasks.asciidoctor {
    dependsOn("generateModuleDependencyGraphs", "generateI18nValuesPage")
    rootProject.subprojects.filter { it.name.startsWith("demo-") }.forEach { demo ->
        inputs.files(demo.sourceSets.main.get().allSource)
        inputs.files(demo.sourceSets.test.get().allSource)
    }
    // the chapters and docinfo, which are not sources, so that changing them triggers the conversion
    inputs.dir("src/docs/asciidoc")

    setOutputDir(project.layout.buildDirectory.dir("asciidoc"))

    baseDirFollowsSourceFile()
    sources {
        // the manual and technical chapters are converted as parts of manual.adoc and technical.adoc only
        include("*.adoc", "manual/manual.adoc", "technical/technical.adoc", "technical/i18n-values.adoc",
            "tutorials/**/*.adoc", "help/**/*.adoc")
    }
    attributes(
        mapOf(
            "codion-version" to documentationVersion,
            "revnumber" to documentationVersion, "sectnums" to 4, "sectanchors" to true, "prewrap" to false,
            "experimental" to true, "reproducible" to true, "linkcss" to true, "tabsize" to 2,
            "diagram-cachedir" to
                    project.layout.buildDirectory.dir("asciidoc/images/diagram-cache").get().asFile.absolutePath,
            "url-jdk-javadoc" to
                    "https://docs.oracle.com/en/java/javase/" + project.findProperty("jdkVersion") + "/docs/api",
            "common-db" to "/is.codion.common.db",
            "common-model" to "/is.codion.common.model",
            "common-reactive" to "/is.codion.common.reactive",
            "common-rmi" to "/is.codion.common.rmi",
            "common-utilities" to "/is.codion.common.utilities",
            "framework-db" to "/is.codion.framework.db",
            "framework-db-http" to "/is.codion.framework.db.http",
            "framework-db-local" to "/is.codion.framework.db.local",
            "framework-db-rmi" to "/is.codion.framework.db.rmi",
            "framework-domain" to "/is.codion.framework.domain",
            "framework-domain-test" to "/is.codion.framework.domain.test",
            "framework-json-domain" to "/is.codion.framework.json.domain",
            "framework-json-db" to "/is.codion.framework.json.db",
            "framework-model" to "/is.codion.framework.model",
            "framework-model-test" to "/is.codion.framework.model.test",
            "framework-server" to "/is.codion.framework.server",
            "framework-servlet" to "/is.codion.framework.servlet",
            "plugin-jasperreports" to "/is.codion.plugin.jasperreports",
            "swing-common-model" to "/is.codion.swing.common.model",
            "tools-loadtest-model" to "/is.codion.tools.loadtest.model",
            "swing-common-ui" to "/is.codion.swing.common.ui",
            "tools-loadtest-ui" to "/is.codion.tools.loadtest.ui",
            "swing-framework-model" to "/is.codion.swing.framework.model",
            "tools-generator-model" to "/is.codion.tools.generator.model",
            "swing-framework-ui" to "/is.codion.swing.framework.ui"
        )
    )
    asciidoctorj {
        setVersion("3.0.0")
        modules {
            diagram.use()
        }
        attributes(mapOf("source-highlighter" to "rouge"))
    }
}

val javadocModules = frameworkModules().filter { module -> module.plugins.hasPlugin("java") }
val snippetSourceDirs = listOf("demos/chinook/src/main/java", "demos/world/src/main/java", "demos/schemabrowser/src/main/java", "demos/manual/src/main/java")
    .map { rootProject.file(it) }
val snippetStylesheet = file("src/docs/javadoc/snippets.css")
val combinedJavadocSourceDir = layout.buildDirectory.dir("tmp/javadoc/combined-source")

tasks.register<Sync>("combinedJavadocSource") {
    group = "documentation"
    description = "Collects the framework module sources into a single --module-source-path tree"

    into(combinedJavadocSourceDir)
    javadocModules.forEach { module ->
        from(module.file("src/main/java")) {
            into(moduleName(module))
        }
    }
}

tasks.register<Javadoc>("combinedJavadoc") {
    group = "documentation"
    description = "Generates combined Javadocs for all framework modules"

    dependsOn("combinedJavadocSource")

    // The modules resolve each other through --module-path, added below, so the task classpath stays empty.
    val modulePath = files(javadocModules.map { module -> module.sourceSets.main.get().compileClasspath },
        javadocModules.map { module -> module.sourceSets.main.get().output })

    val javadocDir = layout.buildDirectory.dir("javadoc").get().asFile

    destinationDir = javadocDir
    source(combinedJavadocSourceDir.map { dir -> dir.asFileTree.matching { include("**/*.java") } })
    classpath = files()

    (options as StandardJavadocDocletOptions).apply {
        docTitle = "Codion Framework API $documentationVersion"
        windowTitle = "Codion Framework API $documentationVersion"
        encoding = "UTF-8"
        charSet = "UTF-8"
        author(true)
        use(true)
        noTimestamp(true)
        links(
            "https://docs.oracle.com/en/java/javase/${project.findProperty("jdkVersion")}/docs/api/",
            "https://jspecify.dev/docs/api/"
        )
        addStringOption("-add-modules", javadocModules.joinToString(",") { module -> moduleName(module) })
        // Hybrid snippets, javadoc verifying each inline copy against its region in the demos' javadoc packages
        addStringOption("-snippet-path", snippetSourceDirs.joinToString(File.pathSeparator) { it.absolutePath })
        addStringOption("-add-stylesheet", snippetStylesheet.absolutePath)
    }
    inputs.files(snippetSourceDirs.map { dir -> fileTree(dir) { include("**/javadoc/**") } })
        .withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.file(snippetStylesheet)
        .withPathSensitivity(PathSensitivity.RELATIVE)

    doFirst {
        // Javadoc writes into the output directory without clearing it, leaving pages for deleted classes
        // and legal notices from whichever JDK generated them last behind to be published.
        javadocDir.deleteRecursively()
        // The module path is only resolved once the modules have been built.
        options.modulePath = modulePath.files.toList()
        (options as StandardJavadocDocletOptions)
            .addStringOption("-module-source-path", combinedJavadocSourceDir.get().asFile.absolutePath)
    }
}

fun moduleName(module: Project) = "is." + module.name.replace("-", ".")

tasks.register("checkI18nDocs") {
    group = "verification"
    description = "Verifies that i18n documentation is up to date"

    dependsOn("generateI18nValuesPage")

    doLast {
        val generatedFile = file("src/docs/asciidoc/technical/i18n-values.adoc")
        val tempFile = layout.buildDirectory.file("tmp/i18n-values-check.adoc").get().asFile

        // Save current content
        if (generatedFile.exists()) {
            tempFile.parentFile.mkdirs()
            generatedFile.copyTo(tempFile, overwrite = true)

            // Run generation
            tasks.named("generateI18nValuesPage")
                .get().actions.forEach { it.execute(tasks.named("generateI18nValuesPage").get()) }

            // Compare
            if (tempFile.readText() != generatedFile.readText()) {
                throw GradleException("i18n documentation is out of date. Run './gradlew :documentation:generateI18nValuesPage' to update it.")
            }

            tempFile.delete()
        }
    }
}

tasks.register("assembleDocs") {
    dependsOn("combinedJavadoc", "asciidoctor", "assembleTutorials")
    group = "documentation"
    description = "Creates the javadocs and asciidocs and combines them into the documentation directory"
    val docFolder = project.layout.buildDirectory.dir(documentationVersion).get()
    doLast {
        delete(docFolder)
        copy {
            from(project.layout.buildDirectory.dir("asciidoc").get())
            into(docFolder)
        }
        copy {
            from(project.layout.buildDirectory.dir("tutorials").get())
            into(docFolder.dir("tutorials"))
        }
        copy {
            from(project.layout.buildDirectory.dir("javadoc").get())
            into(docFolder.dir("api"))
        }
        copy {
            from(project.projectDir.resolve("src/docs/utilities"))
            into(docFolder.dir("utilities"))
        }
    }
}

tasks.register("upgradeDemoApps") {
    group = "documentation"
    description = "Updates the Codion version in all demo project libs.versions.toml files"

    doLast {
        val demoProjects = listOf("sdkboy", "llemmy", "petclinic", "world", "chinook")
        val versionPattern = Regex("""codion\s*=\s*"[^"]+"""")
        val newVersionLine = """codion = "$documentationVersion""""

        demoProjects.forEach { project ->
            val tomlFile = file("../../$project/gradle/libs.versions.toml")
            if (tomlFile.exists()) {
                val content = tomlFile.readText()
                val updatedContent = content.replace(versionPattern, newVersionLine)
                if (content != updatedContent) {
                    tomlFile.writeText(updatedContent)
                    println("Updated $project to Codion $documentationVersion")
                } else {
                    println("$project already at Codion $documentationVersion")
                }
            } else {
                println("Warning: $tomlFile not found")
            }
        }

        // The codion-materials repo pins its framework/demo checkouts to the
        // release version — keep the pin in lockstep with the demo versions
        val setupFile = file("../../codion-materials/setup.sh")
        if (setupFile.exists()) {
            val content = setupFile.readText()
            val updatedContent = content.replace(
                Regex("""CODION_VERSION="[^"]+""""), """CODION_VERSION="$documentationVersion"""")
            if (content != updatedContent) {
                setupFile.writeText(updatedContent)
                println("Updated codion-materials setup.sh to Codion $documentationVersion")
            } else {
                println("codion-materials setup.sh already at Codion $documentationVersion")
            }
        } else {
            println("Warning: $setupFile not found")
        }
    }
}

tasks.register("buildDemos") {
    group = "documentation"
    description = "Builds the demo projects"

    val execOperations = project.serviceOf<ExecOperations>()
    doLast {
        val demoProjects = listOf("sdkboy", "llemmy", "petclinic", "world", "chinook")

        demoProjects.forEach { project ->
            println("Building $project...")

            val projectDir = file("../../$project")

            val result = execOperations.exec {
                workingDir(projectDir)
                commandLine("./gradlew", "build")
                environment("JAVA_HOME", System.getenv("JAVA_HOME") ?: System.getProperty("java.home"))
                isIgnoreExitValue = true
            }
            if (result.exitValue != 0) {
                throw GradleException("Demo build failed for $project" +
                        "in $projectDir exited with ${result.exitValue}, see the output above")
            }
        }
    }
}

tasks.register("assembleTutorials") {
    group = "documentation"
    description = "Assembles tutorials from demo projects"

    val execOperations = project.serviceOf<ExecOperations>()
    doLast {
        val docFolder = project.layout.buildDirectory.dir("tutorials").get()
        val demoProjects = listOf(
            Triple("sdkboy", "asciidoctor", "build/docs/asciidoc"),
            Triple("llemmy", "asciidoctor", "llemmy/build/docs/asciidoc"),
            Triple("petclinic", "asciidoctor", "build/docs/asciidoc"),
            Triple("world", "documentation:asciidoctor", "documentation/build/docs/asciidoc"),
            Triple("chinook", "documentation:asciidoctor", "documentation/build/docs/asciidoc")
        )

        demoProjects.forEach { (project, task, outputPath) ->
            println("Processing $project...")

            val projectDir = file("../../$project")

            val result = execOperations.exec {
                workingDir(projectDir)
                commandLine("./gradlew", task)
                environment("JAVA_HOME", System.getenv("JAVA_HOME") ?: System.getProperty("java.home"))
                // report the failure ourselves, naming the project, rather than
                // leaving a bare 'finished with non-zero exit value'
                isIgnoreExitValue = true
            }
            if (result.exitValue != 0) {
                throw GradleException("Tutorial build failed for $project: './gradlew $task' " +
                        "in $projectDir exited with ${result.exitValue}, see the output above")
            }

            copy {
                from("../../$project/$outputPath")
                into(docFolder.dir(project))
            }
        }
    }
}

tasks.register("generateLlmsTxt") {
    dependsOn("asciidoctor")
    group = "documentation"
    description = "Generates llms.txt and llms-full.txt from the single page manual"

    val manualHtml = project.layout.buildDirectory.file("asciidoc/manual/manual.html")
    val llmsDir = project.layout.buildDirectory.dir("llms")
    inputs.file(manualHtml)
    outputs.dir(llmsDir)

    val execOperations = project.serviceOf<ExecOperations>()

    doLast {
        // llms-full.txt: the manual converted to markdown, post-processed to
        // strip the div wrapper noise pandoc leaves behind, normalize the
        // code fence language and collapse consecutive blank lines
        // Only stdout is captured, it being the conversion result; stderr is left
        // inheriting the console, so a failing pandoc gets to say why
        val markdown = ByteArrayOutputStream()
        val pandocResult = execOperations.exec {
            commandLine(
                "pandoc", "-f", "html", "-t", "gfm", "--wrap=none",
                manualHtml.get().asFile.absolutePath
            )
            standardOutput = markdown
            isIgnoreExitValue = true
        }
        if (pandocResult.exitValue != 0) {
            throw GradleException("pandoc exited with ${pandocResult.exitValue}, see the output above")
        }
        // The manual's relative links (../api, ../tutorials etc.) resolve
        // against doc/<version>/manual/ on the site — a standalone text file
        // needs them absolute, or an LLM reader dead-ends on every javadoc link
        val docRoot = "https://codion.is/doc/$documentationVersion"
        val relativeImage = Regex("src=\"(?!https?://)")
        val fullText = buildString {
            var blanks = 0
            markdown.toString(Charsets.UTF_8).lineSequence()
                .filterNot { it.startsWith("<div") || it == "</div>" }
                .map { if (it == "``` rouge") "``` java" else it }
                .map { it.replace("](../", "]($docRoot/") }
                .map { it.replace(relativeImage, "src=\"$docRoot/manual/") }
                .forEach { line ->
                    blanks = if (line.isEmpty()) blanks + 1 else 0
                    if (blanks <= 1) appendLine(line)
                }
        }
        val outputDir = llmsDir.get().asFile
        outputDir.mkdirs()
        outputDir.resolve("llms-full.txt").writeText(fullText)
        // llms.txt: the small index file, per the llms.txt convention
        outputDir.resolve("llms.txt").writeText(
            """
            # Codion

            > Codion is a full-stack, open-source Java rich client application framework based on the relational model — define a domain model over a SQL database and get a complete Swing CRUD application. Current version: $documentationVersion.

            ## Documentation

            - [Complete manual](https://codion.is/llms-full.txt): the full Codion manual as a single markdown file, all code examples compiled against the current release
            - [Manual (HTML)](https://codion.is/doc/$documentationVersion/manual/manual.html)

            ## LLM-assisted development

            - [codion-materials](https://github.com/codion-is/codion-materials): a skill plus grounding materials (framework source at the release tag, five demo applications) for writing and maintaining Codion applications with coding agents

            ## Source

            - [codion](https://github.com/codion-is/codion): framework source
            - Demo applications: [petclinic](https://github.com/codion-is/petclinic), [world](https://github.com/codion-is/world), [chinook](https://github.com/codion-is/chinook), [llemmy](https://github.com/codion-is/llemmy), [sdkboy](https://github.com/codion-is/sdkboy)

            """.trimIndent()
        )
    }
}

tasks.register<Copy>("copyLlmsTxt") {
    dependsOn("generateLlmsTxt")
    group = "documentation"
    description = "Copies llms.txt and llms-full.txt to the github pages project root"
    from(project.layout.buildDirectory.dir("llms"))
    into("../../codion-pages")
}

private val versionedCodion = Regex("codion[^\\n]*\\d+\\.\\d+\\.\\d+", RegexOption.IGNORE_CASE)

tasks.register("verifyMaterials") {
    group = "documentation"
    description = "Verifies that the codion-materials skill hardcodes no Codion version"

    val skillDir = file("../../codion-materials/skills")
    val codionVersion = project.version.toString()
    doLast {
        // the skill always describes the release setup.sh pins, a version in it can only go stale
        val versioned = skillDir.walkTopDown()
            .filter { it.isFile && it.extension == "md" }
            .flatMap { file ->
                file.readLines().asSequence()
                    .withIndex()
                    .filter { (_, line) -> line.contains(codionVersion) || versionedCodion.containsMatchIn(line) }
                    .map { (index, line) -> file.name + ":" + (index + 1) + "  " + line.trim() }
            }
            .toList()
        if (versioned.isNotEmpty()) {
            throw GradleException("Codion versions in the skill, CODION_VERSION in setup.sh is the only one:\n" +
                versioned.joinToString("\n"))
        }
    }
}

tasks.register<Copy>("updateMaterials") {
    dependsOn("generateLlmsTxt", "verifyMaterials")
    group = "documentation"
    description = "Updates manual.md in the codion-materials project"
    from(project.layout.buildDirectory.file("llms/llms-full.txt"))
    into("../../codion-materials")
    rename { "manual.md" }
}

tasks.register<Sync>("copyToGitHubPages") {
    dependsOn("linkcheck")
    group = "documentation"
    description = "Copies the assembled docs to the github pages project"
    from(project.layout.buildDirectory.dir(documentationVersion))
    into("../../codion-pages/doc/$documentationVersion")
}

tasks.register<Sync>("deploy") {
    dependsOn("clean", "copyToGitHubPages", "copyLlmsTxt", "updateMaterials")
    group = "documentation"
    description = "Clean, assembles and copies the docs to the github pages project"
}

tasks.register("linkcheck") {
    dependsOn("assembleDocs")
    group = "documentation"
    description = "Runs linkcheck on the assembled documentation"

    val execOperations = project.serviceOf<ExecOperations>()
    doLast {
        val docDir = project.layout.buildDirectory.dir(documentationVersion).get().asFile
        val port = 8080

        val javaHome = System.getenv("JAVA_HOME") ?: System.getProperty("java.home")
        val javaExecutable = file("$javaHome/bin/java").absolutePath

        val serverProcess =
            ProcessBuilder(javaExecutable, "-m", "jdk.httpserver", "-p", port.toString(), "-d", docDir.absolutePath)
                .redirectOutput(ProcessBuilder.Redirect.INHERIT)
                .redirectError(ProcessBuilder.Redirect.INHERIT)
                .start()

        println("Started jwebserver on port $port, serving ${docDir.absolutePath}")

        Thread.sleep(2000)

        if (!serverProcess.isAlive) {
            throw GradleException("Server process died immediately")
        }

        try {
            println("Running linkcheck...")
            val execResult = execOperations.exec {
                commandLine("docker", "run", "--rm", "--network=host", "tennox/linkcheck", "http://localhost:$port")
                isIgnoreExitValue = true // Don't fail on warnings (exit code 1), only on errors (exit code 2)
            }
            when (execResult.exitValue) {
                0 -> println("Linkcheck completed successfully")
                1 -> println("Linkcheck completed with warnings")
                2 -> throw GradleException("Linkcheck failed with errors")
                else -> throw GradleException("Linkcheck failed with unexpected exit code: ${execResult.exitValue}")
            }
        } finally {
            serverProcess.destroy()
            println("Stopped jwebserver")
        }
    }
}

tasks.register<Exec>("serveDocs") {
    dependsOn("assembleDocs")
    group = "documentation"
    description = "Assembles and serves the docs on localhost:8080"

    val javaHome = System.getenv("JAVA_HOME") ?: System.getProperty("java.home")
    val javaExecutable = file("$javaHome/bin/java").absolutePath

    commandLine = listOf(
        javaExecutable, "-m", "jdk.httpserver", "-p", "8080", "-d",
        project.layout.buildDirectory.dir(documentationVersion).get().asFile.absolutePath
    )
}

fun frameworkModules(): Iterable<Project> {
    return project.parent?.subprojects?.filter { project ->
        !project.name.startsWith("demo") && project.name != "documentation" && project.name != "db-local-test" &&
                !project.name.endsWith("-bom")
    } ?: emptyList()
}

fun generateI18nAsciidoc(moduleFiles: Map<String, List<File>>): String {
    val localePattern = Regex(".*_[a-z]{2}_[A-Z]{2}\\.properties")

    data class Resource(
        val owner: String,
        val locales: List<String>,
        val localeFiles: Map<String, File>,
        val localeProperties: Map<String, Properties>
    )

    fun parseLocale(file: File): String {
        val fileName = file.name
        val match = Regex("_([a-z]{2}_[A-Z]{2})\\.properties$").find(fileName)
        return match?.groupValues?.get(1) ?: "default"
    }

    fun loadProperties(file: File): Properties {
        return Properties().apply {
            file.inputStream().use { load(it) }
        }
    }

    fun cleanResourcePath(file: File): String {
        val path = file.path.replace("\\", "/")
        val resourcesIndex = path.indexOf("src/main/resources/")
        return if (resourcesIndex >= 0) {
            path.substring(resourcesIndex + 19)
        } else {
            file.name
        }
    }

    fun extractResourceOwner(file: File): String {
        val cleanPath = cleanResourcePath(file)
        return when {
            localePattern.matches(cleanPath) -> cleanPath.substring(0, cleanPath.length - 17)
            else -> cleanPath.substring(0, cleanPath.length - 11)
        }
    }

    val moduleResources = moduleFiles.map { (module, files) ->
        val resourceMap = files.groupBy { extractResourceOwner(it) }
            .map { (owner, ownerFiles) ->
                val localeFiles = ownerFiles.associateBy { parseLocale(it) }
                val localeProperties = localeFiles.mapValues { (_, file) -> loadProperties(file) }
                Resource(owner, localeFiles.keys.sorted(), localeFiles, localeProperties)
            }
        module to resourceMap
    }

    return buildString {
        appendLine("= Values")
        appendLine()
        appendLine("Overview of the available i18n properties files and their keys and values.")
        appendLine()

        moduleResources.forEach { (module, resources) ->
            appendLine("== $module")
            appendLine()

            resources.forEach { resource ->
                appendLine("=== ${resource.owner}.java")
                appendLine()
                appendLine("[source]")
                appendLine("----")
                resource.localeFiles.values.forEach { file ->
                    appendLine(cleanResourcePath(file))
                }
                appendLine("----")
                appendLine()

                // Table header
                append("[cols=\"")
                append((0..resource.locales.size).joinToString(",") { "1" })
                appendLine("\"]")
                appendLine("|===")
                append("|key")
                resource.locales.forEach { locale ->
                    append("|$locale")
                }
                appendLine()
                appendLine()

                // Table rows
                val defaultProperties = resource.localeProperties["default"] ?: Properties()
                val propertyNames = defaultProperties.stringPropertyNames().sorted()

                for (propertyName in propertyNames) {
                    append("|$propertyName")
                    for (locale in resource.locales) {
                        val value = resource.localeProperties[locale]?.getProperty(propertyName) ?: ""
                        append("|${value.replace("|", "\\|")}")
                    }
                    appendLine()
                }

                appendLine("|===")
                appendLine()
            }
        }
    }.trim()
}