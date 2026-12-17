# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]
### Added
- Gradle plugin: `${md.version}` token in plugin.xml, filled with the MagicDraw version (the `mdVersion` property, else `mdVersionShort` with spaces for underscores, e.g. "2026x"). Use it for the version of a required MagicDraw plugin such as `com.nomagic.requirements`, so it follows the MagicDraw version instead of going stale
- foojay toolchain resolver: Gradle downloads the `jvmVersion` JDK when it is not installed
- `.gitattributes` keeping shell scripts LF and Windows scripts CRLF, so they run on Linux CI
- Agent desktop (`compose.yaml`, `docker/`, `QA/`): the example plugin's MagicDraw in a Linux desktop container, driven by `QA/scripts/qa`, for checking framework behaviour in the real UI
- `McpServerFeature` (`omf-public-features`): MCP server for LLM agents on `127.0.0.1:9852/mcp`, Kotlin MCP SDK, optional bearer token (env options)
- Example test plugin: `FrameworkFixesBatch`, and `-PtestBatches=<simple class names>` on `runTests`/`runTestsNoLog`/`debugTests` to run only some batches
### Changed
- **BREAKING**: OMF plugins no longer start an MCP server on their own. `DefaultMCPFeature` moved from `omf-core-framework` (`feature.mcp`) to `omf-public-features` (`mcp_reflective`): a plugin that wants it registers it in `initFeatures()`. It is no longer hidden from the feature activation options, so users can switch it off
- **BREAKING**: a listener on a *project* option (`addListener`, `addListenerToRegister`) now hears only that option, once per change of its value, in every open project; the event's source is that project's `ProjectOptions` and its property name the option id. `Option.addProjectListener`/`removeProjectListener` are removed (they hung a listener on whichever project was active)
- `Option.removeListener`, `removeAllListeners` and `unregister` now remove the listeners: `getRegisteredListener()` was never filled
### Fixed
- `@MDAction(keyStroke = ["ctrl", "shift", "F11"])` gave no shortcut, silently: the elements were joined with "->". They are now joined with spaces, so the split and one-string forms are the same shortcut; a declaration Swing cannot read is reported on the system console
- `StateAction` checkboxes showed the state of the selection taken when the action last ran, not of the current one; the diagram and menu variants also mixed up their browser/diagram/menu state checks
- Registering a listener on a project option while no project was open (MagicDraw start-up, where features register) threw an NPE and the whole plugin failed to load
- A notification raised before MagicDraw's main window exists (a warning from a plugin's init, or from a menu `StateAction`'s `checkState`) threw an NPE that stopped MagicDraw's start-up. It now goes to the system console and is shown once the window exists
- 0-DEV-2026 did not build: the MCP server, merge, display, copy-id and reverse-item-flow code used a non-generic `AUIAction`, and `omf-example-plugin` was configured before the projects whose publications it reads
- Example plugin: `com.nomagic.requirements` was required at version "2021x Refresh2", now `${md.version}`
- Logs written without a feature (UI console and notifications) showed the plugin name twice, e.g. `[Error][MyPlugin][MyPlugin]`
### Removed

## [2.3.0] - 2026-06-30
### Added
- Support for MagicDraw/Cameo MCSE 2026x
- Two new `AUIAction` subclasses: `ElementUIAction` and `V2ElementUIAction` to handle SysMLV2 elements alongside standard UML elements

Examples
- `ActionShowcaseFeature`: comprehensive showcase of menu action types and configurations (browser-only, diagram-only, multi-select, type filters, keyboard shortcuts, icons/mnemonics, groups, separators, stateful checkboxes, per-context availability)
- `OptionsExampleFeature`: demonstrates how to define and use environment and project property options

### Changed
- **BREAKING**: OMF plugins no longer start an MCP server on their own. `DefaultMCPFeature` moved from `omf-core-framework` (`feature.mcp`) to `omf-public-features` (`mcp_reflective`): a plugin that wants it registers it in `initFeatures()`. It is no longer hidden from the feature activation options, so users can switch it off
- **BREAKING**: Migrated to 2026x API — several API changes in SysMLV2, TWC, and diagram management
- **BREAKING**: JVM version upgraded from 17 to 21
- Kotlin upgraded to 2.4.0
- OMF User Guide added to README
- OMF Developer Guide added to ARCHITECTURE.md
- MagicDraw API secret documentation significantly expanded

### Fixed
- Issues with the Stereotypes feature; added example configuration files

### Removed
- **BREAKING**: Removed the "project only options" concept (`ProjectOnlyOptionFeatureItemRegisterer`) — project options must now be declared and configured at MagicDraw startup time like environment options

## [2.2.0] - 2025-06-26
### Added
- OMFDiagramConfigurator is now available for any diagram type
- AutoLayout Utility: Allows to apply the auto-layout on a diagram
- Parametric Elements available in Factory
- ElementAction add a new method to open specification dialog for a given element
- API Server: Add a new method to open the specification dialog for a given element
- TWC Utils: Adding new helper to deal with TWC, such as checking TWC accessibility, commits, etc.
- Limitation to the frequency of notifications 
- A "megaClean" gradle task to delete build directories of all omf subprojects
- Functionality to flag some features as deactivated by default on startup
- Feature to open magicdraw project automatically on startup
- Feature to facilitate generation of profile class (GenerateProfileClassWrapper)
- A more convenient method to log element link without specifying the element name

Examples
- Parametric Diagram Generation example

### Changed
- **BREAKING**: OMF plugins no longer start an MCP server on their own. `DefaultMCPFeature` moved from `omf-core-framework` (`feature.mcp`) to `omf-public-features` (`mcp_reflective`): a plugin that wants it registers it in `initFeatures()`. It is no longer hidden from the feature activation options, so users can switch it off
- Improve omf notification manager to be able to accept custom notifications
- Update gradle plugin to launch java with the jvmVersion specified in the gradle.properties (no need to change gradle jvm now !)
- Release process to maven central changed to use jrelease gradle plugin & the publish portal API as the previous way was deprecated

### Fixed
- Issue with batch analyzer taking too long on large event batches
- Issue where actions are launched in session even if no project is opened
- Plugin name not appearing in log prefix
- Gradle plugin, missing jvm arguments which where causing failure during magicdraw startup (when giving licence info)

## [2.1.1] 2024-09-08
### Added
- UMLUtils: 
  - DerivedProperty: Allows getting the value of a derived property from an element or stereotype instance
  - MetaClass: Allows getting the metaclass of an element or stereotype

### Changed
- **BREAKING**: OMF plugins no longer start an MCP server on their own. `DefaultMCPFeature` moved from `omf-core-framework` (`feature.mcp`) to `omf-public-features` (`mcp_reflective`): a plugin that wants it registers it in `initFeatures()`. It is no longer hidden from the feature activation options, so users can switch it off
### Fixed
- CloneManager: 
  - Fixed an issue where the clone manager would not clone the connectors anymore
  - Fixed the limitation of 93 max elements to clone

## [2.0.1] 2024-09-08
### Added
- display expanded text to ui console as well
- new notification method in OMFLog allowing to expand extra text
### Changed
- **BREAKING**: OMF plugins no longer start an MCP server on their own. `DefaultMCPFeature` moved from `omf-core-framework` (`feature.mcp`) to `omf-public-features` (`mcp_reflective`): a plugin that wants it registers it in `initFeatures()`. It is no longer hidden from the feature activation options, so users can switch it off
### Fixed

## [2.0.0] - 2024-09-07
### Added
- IntelliJ install info in README
- Error management documentation in README
- Several new hooks

### Changed
- **BREAKING**: OMF plugins no longer start an MCP server on their own. `DefaultMCPFeature` moved from `omf-core-framework` (`feature.mcp`) to `omf-public-features` (`mcp_reflective`): a plugin that wants it registers it in `initFeatures()`. It is no longer hidden from the feature activation options, so users can switch it off
- Feature hooks are now generic feature items
- Error management & logging 2.0 
- OMF Comparator was moved from omf-test-framework to omf-core-framework, and dependencies from omf-test were removed
- Revert to using the legacy comparator/test logger in the OMF Test Framework as the new one was causing issues
- Renamed a number of classes to follow OMF Conventions
- Fully renamed Rules to LiveActions
- Seperated normal vs test plugin classes : extend AOMFPlugin for normal plugin & AOMFTestPlugin for test plugins
- Use "AOMFPlugin.initPlugin()" rather than "AOMFPlugin.init()" now, and don't call super.init()

### Fixed
- Cleaned some legacy code & unused resources

## [1.2.0] - 2024-01-17
### Added
- OMFTestFramework : New class to deal with KO Test, AModelComparatorTestCaseKO
- Add 6 KO tests
- 2 new function to get test elements by name and human name in AbtractTestCase

### Changed
- **BREAKING**: OMF plugins no longer start an MCP server on their own. `DefaultMCPFeature` moved from `omf-core-framework` (`feature.mcp`) to `omf-public-features` (`mcp_reflective`): a plugin that wants it registers it in `initFeatures()`. It is no longer hidden from the feature activation options, so users can switch it off
- OMFTestFramework : New comparator logger for OMF Test Framework, not nested anymore but taking the comparator output.

### Fixed
- If Stereotype instance file as empty lines, it will not crash anymore
- Stereotypes Test T1-T5 pass now. With new subcategories feature, StereotypeFeature path to trigger changed


## [1.1.0] - 2023-11-03
### Removed
- The concept of project only features due to limitations with open API rendering the concept unworkable.

### Added
- A delimiter option for the Stereotypes feature config files (defaults to `;`).
- A filter for the clone manager

### Fixed
- Added better error management for FeatureRegisterer.
- Error while right-clicking on non element object was returning a list of null elements
- Null point exception when right clicking in empty space in browser when using the example plugin.
- Fix issues with registering/unregistering menu actions.

### Changed
- **BREAKING**: OMF plugins no longer start an MCP server on their own. `DefaultMCPFeature` moved from `omf-core-framework` (`feature.mcp`) to `omf-public-features` (`mcp_reflective`): a plugin that wants it registers it in `initFeatures()`. It is no longer hidden from the feature activation options, so users can switch it off
- OMF actions moved to "OMF/OMF Test" parent category to tidy up the example plugin

## [1.0.60] - 2023-10-05
### Added
- filter to clone manager allow to specify which elements should be concerned by the cloning


## [1.0.54] - 2023-09-27
### Added Public Features
- **[FeaturesDeactivationFeature.java](omf-public-features%2Fsrc%2Fmain%2Fjava%2Fcom%2Fsamares_engineering%2Fomf%2Fomf_public_features%2Ffeaturedeactivation%2FFeaturesDeactivationFeature)** Create an Environment Option Group to allow to deactivate features
### Added
- [OMFErrorHandler] Improving ErrorManagement:
  - CriticalFeatureException: Allows to throw an exception which will disable the feature


## [1.0.50] - 2023-09-08

### Added Public Features
### Added
- [OMFErrorHandler] Improving ErrorManagement: 
    - Take into account the ECriticality on the notification window
    - does not display anything if ECriticality is SILENT
-  [CloneManager] CloneManager allows to clone deeply elements within a project.
  - Allows to clone ports with interface, relations, and all connectors (including connectors from nested ports)
  - Allows to clone parts with their block, relations, and all connectors (including connectors from nested ports)
  - Allow
- [GroupManager] GroupManager allows to group elements within a project.
  - Allows to group ports inside a new one updating connectors (including connectors from nested ports)
  - Allows to group parts inside a new one updating connectors (including connectors from nested ports)

- [InternalDiagramManagement] 
  - Display Path method added: Exactly as the action available in MagicDraw diagram, it allows to display all connection path from presentation elements. 
     

### Fixed
### Changed
- **BREAKING**: OMF plugins no longer start an MCP server on their own. `DefaultMCPFeature` moved from `omf-core-framework` (`feature.mcp`) to `omf-public-features` (`mcp_reflective`): a plugin that wants it registers it in `initFeatures()`. It is no longer hidden from the feature activation options, so users can switch it off

## [1.0.25] - 2023-08-17

### Added Public Features
- **Pattern** feature: Allows to define pattern in project and to generate it on its creation
- **TestGeneration** feature that adds an action generates test case code for creation tests from a test case in the model
- **GenerateModelArchitecture** feature which generates a UML model of the OMF project in Magicdraw

### Added
- Eclipse specific gradle tasks **debugPlugin** and **debugTests** to allow debugging on that IDE
- new method isInstanceOf in EventChecker allowing to check if an event is an instance of a given class and isTrue(customPredicate) 
to validate a custom predicate
- OMFSilentException has been added to allow to throw an exception without displaying anything on User Interface (no popup, no console)
- Handling of subcategories for UIActions by using "." as a separator in the action name
- Naming conventions to README.md

### Fixed
- Error messages relating to the API server feature
- Example test plugin was missing an option group
- Deliver plugin task was not working properly
- OMFErrorHandler will no more display user messages when it's blank or empty
- OMFFeatureException one missing constructor has been added to differentiate user message and developer message
- RuleEngine Rule field was not set properly when adding a rule
- AMagicDrawFactory allow to set Null Project but will throw an exception if you try to get the MagicDrawFactory

### Changed
- **BREAKING**: OMF plugins no longer start an MCP server on their own. `DefaultMCPFeature` moved from `omf-core-framework` (`feature.mcp`) to `omf-public-features` (`mcp_reflective`): a plugin that wants it registers it in `initFeatures()`. It is no longer hidden from the feature activation options, so users can switch it off
- Gradle build configuration and project properties changed to allow development in environments with 
limited internet access and on the eclipse IDA
- A number of gradle tasks where renamed and reorganized.
- To declare a environment option group in a plugin, you now only have to declare an instance of OMFOptionsGroup instead
  of having to create a class that implements an abstract class from OMF.
- Framework now better handles case when no option group has been declared in a plugin.

### Removed
- The **mavenGroupId** and **testLauncher** gradle properties.
- ARule debug method is now deprecated and will be removed in a future version

## [1.0.0] - 2023-05-11

### Added
- Utils: EventChecker adding hasStereotype clause
- FeatureLibrary: SafeLock is now a Configurable Feature
- FeatureLibrary: FeatureActivationDeactivation is now a Configurable Feature
- Core: Listeners Interface has been refactor to improve their activation and deactivation
- Core: Core listeners can be now registered independently from FeatureListeners
- Core: ErrorHandling is now displaying a popup when an error occurs
- Core: More ErrorHandling has been added
- Core: Error Management handling inside OMF Core, allowing rollback in case of errors.
  - OMFError Handler throws a OMFRollbackException to trigger the rollback inside OMF Core.
  - Rollback can be triggered from LiveAction or UIActions.
- Core: FeatureRegisterer now uses a list of FeatureItemRegisterer allowing developer to customize how features registering are handling. 
 It also allows developer to add their own featureItems.
  
### Known Limitations
- Documentation is not up-to-date with the latest changes.
- OMFExample is not published yet.
- Popup Error needs to be improved, to be able to display more information (Exception tags, etc.)
- Exception tags are not yet implemented
- MainMenuAction: provided selectedElements come from both diagram and browser. Documentation need to be clarified on this point.

### Added
- Error Management handling inside OMF Core, allowing rollback in case of errors.
  - OMFError Handler throws a OMFRollbackException to trigger the rollback inside OMF Core.
  - Rollback can be triggered from LiveAction or UIActions.

### Fixed
- UIAction Menu could some time not be available in the menu bar.

### Changed
- **BREAKING**: OMF plugins no longer start an MCP server on their own. `DefaultMCPFeature` moved from `omf-core-framework` (`feature.mcp`) to `omf-public-features` (`mcp_reflective`): a plugin that wants it registers it in `initFeatures()`. It is no longer hidden from the feature activation options, so users can switch it off
- FeatureRegisterer now uses a list of FeatureItemRegisterer allowing developer to customize how features registering are handling. 
 It also allows developer to add their own featureItems. 

### Known Limitations
- Documentation is not up-to-date with the latest changes.
- OMFExample is not published yet.


## [0.0.92] - 2023-04-2

### Added
- This changelog file
- API server feature & functional tests
- HyperText feature

### Fixed
- Activate all features environment option which wasn't working at all

### Changed
- **BREAKING**: OMF plugins no longer start an MCP server on their own. `DefaultMCPFeature` moved from `omf-core-framework` (`feature.mcp`) to `omf-public-features` (`mcp_reflective`): a plugin that wants it registers it in `initFeatures()`. It is no longer hidden from the feature activation options, so users can switch it off
- Rename debugJava task to 'runPlugin'
- Change runPlugin to only use MagicDraw libs in classpath to better mimic the production environment
- Rename dependency configuration names to make them more explicit
- Rename omf gradle plugin classes to be in line with other omf projects
- Update Gradle wrapper to 7.5.1

## [0.0.83] - 2023-03-02

### Fixed
- Wrong group for dependencies in generated pom.xml
- Fix broken test batch launcher

### Added
- Capability to publish to Maven Central (artefact signing, javadoc/sources generation, custom pom generation)
- README.MD

### Changed
- **BREAKING**: OMF plugins no longer start an MCP server on their own. `DefaultMCPFeature` moved from `omf-core-framework` (`feature.mcp`) to `omf-public-features` (`mcp_reflective`): a plugin that wants it registers it in `initFeatures()`. It is no longer hidden from the feature activation options, so users can switch it off
- Rename java packages to be in line with our maven central namespace
- Consolidate OMF as well as the gradle plugin into a single repository (this one)

