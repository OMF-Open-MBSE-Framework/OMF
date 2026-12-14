package com.samares_engineering.omf.omf_gradle_plugin

import com.samares_engineering.omf.omf_gradle_plugin.tasks.PackagePlugin
import com.samares_engineering.omf.omf_gradle_plugin.tasks.RunPlugin
import com.samares_engineering.omf.omf_gradle_plugin.tasks.RunTests
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.Copy
import org.gradle.api.tasks.Delete
import org.gradle.api.tasks.JavaExec
import org.gradle.api.tasks.bundling.Jar
import org.gradle.api.tasks.bundling.Zip
import org.gradle.api.tasks.compile.JavaCompile

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

class OmfGradlePlugin implements Plugin<Project> {
    OmfGradlePluginBuildExtension mdPluginBuild;

    void apply(Project project) {
        mdPluginBuild = project.extensions.create('mdPluginBuild', OmfGradlePluginBuildExtension)

        /*
          Declare project properties
         */
        project.ext.isRelease = !project.version.endsWith("-SNAPSHOT")
        project.ext.buildTimestamp = DateTimeFormatter.ofPattern("yyyy-MM-dd-HH:mm").format(LocalDateTime.now())
        project.ext.pluginPackageFolderName = 'packaged-plugin'
        project.ext.testPluginPackageFolderName = 'packaged-test-plugin'


        /*
         Declare dependency configurations. Configurations are dependency 'categories' that are used to separate
         dependencies that are used for different purposes
         */

        project.configurations {
            mdApplicationArchive
            zippedMDPlugin
            testImplementation.extendsFrom(testPluginLibrary)
            implementation.extendsFrom(pluginLibrary)
            implementation.extendsFrom(mdLibrary)
            compileOnly.extendsFrom(otherMDPluginLibrary)
        }

        /*
         Declare plugin usage
         */

        project.getPlugins().apply('java')

        /*
        Register tasks
         */

        registerTasks(project)

        /*
        Configure (mainly third party) tasks
         */

        project.tasks.withType(JavaExec).configureEach {
            classpath = project.configurations.mdLibrary
            workingDir 'build/install'
            args 'TESTER'
        }

        // TODO: Check if needed (might be default)
        project.tasks.withType(JavaCompile).configureEach {
            options.encoding = 'UTF-8'
        }

        // Customize clean task to not remove all the files from build dir
        project.afterEvaluate {
            project.tasks.clean {
                group = '_dev'
                // Don't delete build dir and sub Dir
                delete = []
                // Delete those specific dir :
                delete 'build/distributions',
                        "build/${project.pluginPackageFolderName}", 'build/libs',
                        'build/reports', "build/${project.testPluginPackageFolderName}",
                        'build/test-reports', 'build/resources'
            }
        }

        /*
        Add dependencies to third party tasks
         */

        project.tasks.compileJava.dependsOn 'installMagicDraw', 'installZippedMDPlugins', 'clean'

        // Publish tasks are generated with custom names starting with "publish" by the maven-publish plugin
        project.tasks.configureEach {
            if (name.startsWith 'publish') {
                dependsOn 'zipPluginLocally'
            }

            if (name.equals 'publish') {
                group = '_delivery'
            }
        }

    }

    private void registerTasks(Project project) {
        registerInstallZippedMDPluginsTask(project)
        registerCleanInstalledPluginsTask(project)
        registerInstallPluginTask(project)
        registerInstallTestPluginTask(project)
        registerRunPluginTask(project)
        registerDebugPluginTask(project)
        registerPackagePluginTask(project)
        registerPackageTestPluginTask(project)
        registerInstallMagicDrawTask(project)
        registerZipPluginLocallyTask(project)
        registerDeliverPluginLocallyTask(project)
        registerDeliverTestPluginLocallyTask(project)
        registerZipTestPluginLocallyTask(project)
        registerCleanMagicDrawTask(project)
        registerRunTestsTask(project)
        registerDebugTestsTask(project)
        registerRunTestsNoLogTask(project)
        registerRetrieveModelTask(project)
        registerTestJarTask(project)
        registerSourceJarTask(project)
    }

    private void registerDeliverPluginLocallyTask(Project project) {
        project.tasks.register('deliverPluginLocally', Copy) {
            group = "_delivery"
            description = "Deliver the plugin to the local file system"
            dependsOn 'zipPluginLocally'

            from "$project.buildDir/builtPlugin/${project.mdVersionShort}/$project.version/${mdPluginBuild.pluginDeliveryName.get()}.zip"
            into mdPluginBuild.localDeliveryDirectory.get()
            doLast {
                print "Plugin delivered to file:///${mdPluginBuild.localDeliveryDirectory.get()}"
            }
        }
    }

    private void registerDeliverTestPluginLocallyTask(Project project) {
        project.tasks.register('deliverTestPluginLocally', Copy) {
            group = "_delivery"
            description = "Deliver the test plugin to the local file system"
            dependsOn 'zipTestPluginLocally'

            from "$project.buildDir/builtPlugin/${project.mdVersionShort}/$project.version/${mdPluginBuild.testPluginDeliveryName.get()}.zip"
            into mdPluginBuild.localDeliveryDirectory.get()
            doLast {
                print "Test plugin delivered to file:///${mdPluginBuild.localDeliveryDirectory.get()}"
            }
        }
    }

    private void registerZipPluginLocallyTask(Project project) {
        project.tasks.register('zipPluginLocally', Zip) {
            group = "_build"
            description = "Zip the packaged plugin"
            dependsOn 'packagePlugin'

            from "$project.buildDir/$project.pluginPackageFolderName"

            archiveFileName = "${mdPluginBuild.pluginDeliveryName.get()}.zip"
            destinationDirectory = project.file("$project.buildDir/builtPlugin/${project.mdVersionShort}/$project.version")
        }
    }

    private void registerZipTestPluginLocallyTask(Project project) {
        project.tasks.register('zipTestPluginLocally', Zip) {
            group = "_build"
            description = "Zip the packaged test plugin"
            dependsOn 'packageTestPlugin'

            from "$project.buildDir/${project.testPluginPackageFolderName}"

            archiveFileName = "${mdPluginBuild.testPluginDeliveryName.get()}.zip"
            destinationDirectory = project.file("$project.buildDir/builtPlugin/${project.mdVersionShort}/$project.version")
        }
    }

    private void registerInstallMagicDrawTask(Project project) {
        project.tasks.register('installMagicDraw') {
            group = "_install"
            description = "Install MagicDraw from the archive specified with the configuration 'mdApplicationArchive'" +
                    " into the build/install directory"
            dependsOn project.configurations.mdApplicationArchive

            def cameoConf = project.configurations.mdApplicationArchive
            doLast {
                def installDir = project.file("$project.buildDir/install")
                // A leftover directory without the launcher files still makes runPlugin fail with
                // "could not open `bin/vm.options'".
                def installComplete = new File(installDir, 'bin/vm.options').isFile() &&
                        new File(installDir, 'data/application.conf').isFile()
                if (cameoConf.isEmpty()) {
                    //throw new GradleException("Can't install Magicdraw as magicdraw dependency has not been configured")
                } else if (installComplete) {
                    print "Skipping installing Magicdraw as it is already installed"
                } else {
                    print "Installing Magicdraw"
                    project.copy {
                        from project.zipTree(cameoConf.first())
                        into installDir
                    }
                }
            }
        }
    }

    private void registerRunPluginTask(Project project) {
        project.tasks.register('runPlugin', RunPlugin) {
            group = "_dev"
            description = "Run MagicDraw with the plugin installed. If using IntelliJ you can also run in debug mode. If" +
                    " using Eclipse use the dedicated 'debugPlugin' task"
            dependsOn 'installPlugin'
        }
    }

    private void registerDebugPluginTask(Project project) {
        project.tasks.register('debugPlugin', RunPlugin) {
            group = "_dev_eclipse"
            description = "Run functional tests with verbose output in debug mode (needed to debug when using Eclipse)." +
                    " Connect with a remote debugger on port 5005 (default)"
            dependsOn 'installPlugin'

            jvmArgs += [
                    "-Xdebug",
                    "-Xrunjdwp:transport=dt_socket,server=y,suspend=y,address=$project.properties.javaDebugPort"
            ]
        }
    }

    private void registerInstallTestPluginTask(Project project) {
        project.tasks.register('installTestPlugin') {
            group = "_install"
            description = "Installs the packaged test plugin into MagicDraw"
            dependsOn 'installPlugin', 'packageTestPlugin'

            // Fails on Jenkins if we don't do this for some reason
            doLast {
                project.copy {
                    setFileMode 0755
                    from "$project.buildDir/${project.testPluginPackageFolderName}"
                    into "$project.buildDir/install"
                }
            }
        }
    }

    private void registerInstallPluginTask(Project project) {
        project.tasks.register('installPlugin') {
            group = "_install"
            description = "Installs the packaged plugin into MagicDraw"
            dependsOn 'packagePlugin', 'cleanInstalledPlugins'

            // Fails on Jenkins if we don't do this for some reason
            doLast {
                project.copy {
                    setFileMode 0755
                    from "build/${project.pluginPackageFolderName}"
                    into "$project.buildDir/install"
                }
            }
        }
    }

    private void registerInstallZippedMDPluginsTask(Project project) {
        project.tasks.register('installZippedMDPlugins') {
            group = "_install"
            description = "Installs the plugins declared as dependencies using the 'zippedMDPlugin' configuration into" +
                    " MagicDraw"
            dependsOn project.configurations.zippedMDPlugin

            // Fails on Jenkins if we don't do this for some reason
            doLast {
                project.copy {
                    setFileMode 0755
                    from project.configurations.zippedMDPlugin.collect { project.zipTree(it) }
                    into "$project.buildDir/install"
                }
            }
        }
    }

    private void registerPackageTestPluginTask(Project project) {
        project.tasks.register('packageTestPlugin', PackagePlugin) {
            group = "_build"
            description = "Packages the test plugin into a zip file that can be installed into MagicDraw, containing the " +
                    "plugin, descriptors and other needed resources"

            dependsOn 'testJar', 'packagePlugin'

            humanVersion = mdPluginBuild.humanVersion
            pluginPackageFolderName = project.testPluginPackageFolderName
            myPluginMainClass = mdPluginBuild.myTestPluginMainClass
            myPackage = mdPluginBuild.myTestPackage
            myPluginName = mdPluginBuild.myTestPluginName
            myPluginId = mdPluginBuild.myTestPluginId
            pluginUnderTestId = mdPluginBuild.myPluginId
            pluginUnderTestName = mdPluginBuild.myPluginName
            mdVersion = mdVersionOf(project)
            // Lazy: resolving a configuration while tasks are configured forces the evaluation of
            // project dependencies mid-resolution, which forbids them from applying plugins that
            // register projectsEvaluated hooks (e.g. Kotlin in omf-public-features).
            resolvedArtifacts.set(project.provider { project.configurations.testPluginLibrary.toSet() })
        }
    }

    private void registerPackagePluginTask(Project project) {
        project.tasks.register('packagePlugin', PackagePlugin) {
            group = "_build"
            description = "Packages the plugin into a zip file that can be installed into MagicDraw, containing the " +
                    "plugin, descriptors and other needed resources"
            dependsOn "jar"

            humanVersion = mdPluginBuild.humanVersion
            pluginPackageFolderName = project.pluginPackageFolderName
            myPluginMainClass = mdPluginBuild.myPluginMainClass
            myPackage = mdPluginBuild.myPackage
            myPluginName = mdPluginBuild.myPluginName
            myPluginId = mdPluginBuild.myPluginId
            mdVersion = mdVersionOf(project)
            // Lazy: see registerPackageTestPluginTask.
            resolvedArtifacts.set(project.provider { project.configurations.pluginLibrary.toSet() })
        }
    }

    // MagicDraw version as MagicDraw writes it (e.g. "2026x", "2022x Refresh2"), for the ${md.version} plugin.xml token:
    // the mdVersion project property when set (needed when mdVersionShort is not a plain version, e.g. MSoSA_2026x),
    // otherwise mdVersionShort with spaces for underscores.
    private static Provider<String> mdVersionOf(Project project) {
        project.provider {
            def explicit = project.findProperty('mdVersion')
            def versionShort = project.findProperty('mdVersionShort')
            explicit ? explicit.toString() : versionShort?.toString()?.replace('_', ' ')
        }
    }

    // Task to delete plugins created before a new build.
    // Previously in custom task clean, it was blocking the "hot debug" mode
    private void registerCleanInstalledPluginsTask(Project project) {
        project.tasks.register('cleanInstalledPlugins', Delete) {
            group = "_dev"
            description = "Deletes the currently installed plugin and test plugin."
            // We need the packagePlugin task to run first so that we know the file structure of the plugin package in
            // order to delete it properly

            doFirst {
                // TODO : Would be nice to also delete any "zippedMdPlugin" installed as well
                final pluginPkg = mdPluginBuild.myPackage.get()
                if (!pluginPkg.isEmpty() && !pluginPkg.isBlank() && !pluginPkg.isAllWhitespace()) {
                    delete 'build/install/plugins/' + pluginPkg
                }
                final testPluginPkg = mdPluginBuild.myTestPackage.get()
                if (!testPluginPkg.isEmpty() && !testPluginPkg.isBlank() && !testPluginPkg.isAllWhitespace()) {
                    delete 'build/install/plugins/' + testPluginPkg
                }
            }
        }
    }

    private void registerCleanMagicDrawTask(Project project) {
        project.tasks.register('cleanMagicDraw', Delete) {
            group = "_dev"
            description = "Deletes the current MagicDraw installation and reinstalls it. MagicDraw is not reinstalled " +
                    "except when this task is run."
            finalizedBy 'installMagicDraw'

            // TODO : Would be nice to also delete any "zippedMdPlugin" installed as well
            delete 'build/install'

        }
    }

    private void registerRunTestsTask(Project project) {
        project.tasks.register('runTests', RunTests) {
            dependsOn "installTestPlugin", "installPlugin"
            group = "_dev"
            description = "Run functional tests with verbose output."

            args += '-verbose'
        }
    }

    private void registerDebugTestsTask(Project project) {
        project.tasks.register('debugTests', RunTests) {
            dependsOn "installTestPlugin", "installPlugin"
            group = "_dev_eclipse"
            description = "Run functional tests with verbose output in debug mode (needed to debug when using Eclipse)." +
                    " Connect with a remote debugger on port 5005 (default)"

            args += '-verbose'
            jvmArgs += [
                    "-Xdebug",
                    "-Xrunjdwp:transport=dt_socket,server=y,suspend=y,address=$project.properties.javaDebugPort"
            ]
        }
    }

    private void registerRunTestsNoLogTask(Project project) {
        project.tasks.register('runTestsNoLog', RunTests) {
            dependsOn "installTestPlugin", "installPlugin"
            group = "_dev"
            description = "Run functional tests without MagicDraw logs (much faster)."

            args += '-verbose'
        }
    }

    private void registerRetrieveModelTask(Project project) {
        project.tasks.register('retrieveModelTask', RunTests) {
            group = "_dev"
            // TODO Add description, not sure what the task does
            description = ""

            args += '-verbose'
            jvmArgs += [
                "-Dcom.nomagic.magicdraw.commandline.action=" + project.properties.testRetriever,
                "-Dtest=false",
                    // TODO We shouldn't have hardcoded models here
                "-DprojectInitName=ModelForTestAuto_Init.mdzip",   // Mandatory
                "-DprojectFinalName=ModelForTestAuto_Final.mdzip", // Optional, can be left blanked
                "-DsaveLocation=${System.getProperty("user.dir")}\\..\\..\\src\\test\\resources\\projects"
            ]
        }
    }

    private void registerTestJarTask(Project project) {
        project.tasks.register('testJar', Jar) {
            group "_build"
            description "Creates a jar containing the compiled classes of the test plugin."

            archiveClassifier.set("tests")
            from project.sourceSets.test.output.classesDirs
        }
    }

    private void registerSourceJarTask(Project project) {
        project.tasks.register('sourceJar', Jar) {
            group "_build"
            description "Creates a jar containing the source code of the plugin and test plugin."
            archiveClassifier.set("sources")
            from project.sourceSets.main.allSource

            dependsOn 'classes'
        }
    }
}
