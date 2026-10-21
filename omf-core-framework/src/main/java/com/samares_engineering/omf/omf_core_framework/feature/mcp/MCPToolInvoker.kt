/*******************************************************************************
 * @copyright Copyright (c) 2022-2026 Samares-Engineering
 * @Licence: EPL 2.0
 ******************************************************************************/

package com.samares_engineering.omf.omf_core_framework.feature.mcp

import com.nomagic.magicdraw.core.Application
import com.nomagic.magicdraw.core.Project
import com.nomagic.magicdraw.openapi.uml.ModelElementsManager
import com.nomagic.magicdraw.core.options.GeneralOptionsGroup
import com.nomagic.magicdraw.core.project.ProjectDescriptorsFactory
import com.nomagic.magicdraw.uml.Finder
import com.nomagic.magicdraw.uml.symbols.DiagramPresentationElement
import com.nomagic.magicdraw.uml.symbols.PresentationElement
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Diagram
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Element
import com.nomagic.uml2.ext.magicdraw.auxiliaryconstructs.mdmodels.Model
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.NamedElement
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Property
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.TypedElement
import com.nomagic.uml2.ext.magicdraw.compositestructures.mdports.Port
import com.nomagic.uml2.ext.magicdraw.commonbehaviors.mdcommunications.Signal
import com.nomagic.magicdraw.sysml.util.SysMLProfile
import com.samares_engineering.omf.omf_core_framework.utils.factory.SysMLDiagramFactory
import com.nomagic.uml2.ext.jmi.helpers.ElementImageHelper
import com.nomagic.uml2.ext.jmi.helpers.ModelHelperInternal
import com.nomagic.uml2.ext.jmi.helpers.StereotypesHelper
import com.nomagic.uml2.ext.magicdraw.mdprofiles.Profile
import com.nomagic.uml2.ext.magicdraw.mdprofiles.ProfileApplication
import com.nomagic.uml2.ext.magicdraw.mdprofiles.Stereotype
import com.samares_engineering.omf.omf_core_framework.errors.cancelsession.UndoManager
import com.samares_engineering.omf.omf_core_framework.factory.AMagicDrawFactory
import com.samares_engineering.omf.omf_core_framework.factory.FactoryManager
import com.samares_engineering.omf.omf_core_framework.feature.registrables.actions.AUIAction
import com.samares_engineering.omf.omf_core_framework.feature.registrables.actions.UIAction
import com.samares_engineering.omf.omf_core_framework.feature.registrables.actions.annotations.MDAction
import com.samares_engineering.omf.omf_core_framework.model_comparators.comparison.helpers.ComparatorUtils
import com.samares_engineering.omf.omf_core_framework.utils.OMFUtils
import com.samares_engineering.omf.omf_core_framework.utils.utils.diagrams.DiagramPresenter
import com.samares_engineering.omf.omf_core_framework.utils.utils.diagrams.LayoutManager
import java.awt.Color
import java.io.File
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.util.LinkedHashMap
import java.util.Locale

/** Discovers and invokes OMF capabilities for [MCPFeature] without static tool registration. */
internal class MCPToolInvoker(private val feature: MCPFeature) {

    fun list(category: String): List<String> {
        val extra = MCPToolExtensions.names(category)
        val builtin = try {
            builtinList(category)
        } catch (e: IllegalArgumentException) {
            if (extra.isEmpty()) throw e else emptyList()
        }
        return (builtin + extra).distinct()
    }

    private fun builtinList(category: String): List<String> =
        when (normalizeCategory(category)) {
            MCPFeature.CATEGORY_FACTORY -> listFactoryMethods()
            MCPFeature.CATEGORY_LAYOUT -> listPublicInstanceMethodsOnHierarchy(LayoutManager::class.java)
            MCPFeature.CATEGORY_ACTION -> listPluginActions()
            MCPFeature.CATEGORY_UNDO -> listOf("undo")
            MCPFeature.CATEGORY_REDO -> listOf("redo")
            MCPFeature.CATEGORY_SIMULATION -> listOf("run")
            MCPFeature.CATEGORY_COLOR -> listOf("setFillColor", "setLineColor")
            MCPFeature.CATEGORY_PROJECT -> listOf(
                "get",
                "getCurrent",
                "getAsyncStatus",
                "getAll",
                "create",
                "createSysML",
                "open",
                "close"
            )
            MCPFeature.CATEGORY_MODEL -> listOf(
                "getRoot",
                "getElementByID",
                "getElementsByName",
                "getByQualifiedName",
                "set",
                "remove",
                "assignStereotypeIcon",
                "assignElementImage",
                "vertical",
                "transverse",
                "portContext",
            )
            MCPFeature.CATEGORY_DIAGRAM -> listOf("list", "create", "open", "present", "presentAll", "getSelection")
            MCPFeature.CATEGORY_BROWSER -> listOf("select", "selectByName", "getSelection")
            MCPFeature.CATEGORY_CREATE -> CreateElementTools.listCatalogToolNames()
            else -> throw IllegalArgumentException("Unknown MCP category: $category")
        }

    fun call(category: String, name: String, args: Array<out Any?>): Any? {
        MCPToolExtensions.find(category, name)?.let { return it.invoke(args) }
        return builtinCall(category, name, args)
    }

    private fun builtinCall(category: String, name: String, args: Array<out Any?>): Any? =
        when (normalizeCategory(category)) {
            MCPFeature.CATEGORY_FACTORY -> invokeFactory(name, args)
            MCPFeature.CATEGORY_LAYOUT -> invokeLayout(name, args)
            MCPFeature.CATEGORY_ACTION -> invokeAction(name, args)
            MCPFeature.CATEGORY_UNDO -> invokeUndo(name)
            MCPFeature.CATEGORY_REDO -> invokeRedo(name)
            MCPFeature.CATEGORY_SIMULATION -> invokeSimulation(name, args)
            MCPFeature.CATEGORY_COLOR -> invokeColor(name, args)
            MCPFeature.CATEGORY_PROJECT -> invokeProject(name, args)
            MCPFeature.CATEGORY_MODEL -> invokeModel(name, args)
            MCPFeature.CATEGORY_CREATE -> invokeCreate(name, args)
            MCPFeature.CATEGORY_DIAGRAM -> invokeDiagram(name, args)
            MCPFeature.CATEGORY_BROWSER -> invokeBrowser(name, args)
            else -> throw IllegalArgumentException("Unknown MCP category: $category")
        }

    private fun normalizeCategory(category: String): String =
        category.trim().lowercase(Locale.ROOT)

    private fun listFactoryMethods(): List<String> =
        linkedSetOf<String>().apply {
            for (factory in FactoryManager.factories) {
                val prefix = factory.javaClass.simpleName
                listPublicInstanceMethodsOnHierarchy(factory.javaClass)
                    .filter { isFactoryMethodExposed(it) }
                    .forEach { add("$prefix.$it") }
            }
        }.toList()

    private fun listPublicInstanceMethodsOnHierarchy(type: Class<*>): List<String> =
        linkedSetOf<String>().apply {
            var current: Class<*>? = type
            while (current != null && current != Any::class.java) {
                for (method in current.declaredMethods) {
                    if (!Modifier.isPublic(method.modifiers) || Modifier.isStatic(method.modifiers)) continue
                    if (method.name == "setProject") continue
                    add(method.name)
                }
                current = current.superclass
            }
        }.toList()

    private fun listPluginActions(): List<String> {
        val plugin = feature.plugin ?: return emptyList()
        return linkedSetOf<String>().apply {
            for (omfFeature in plugin.features) {
                collectActionNames(omfFeature.getUIActions(), this)
                collectActionNames(omfFeature.getProjectOnlyUIActions(), this)
            }
        }.toList()
    }

    private fun collectActionNames(actions: List<UIAction>?, names: MutableSet<String>) {
        actions?.forEach { action ->
            if (action is AUIAction && action.javaClass.getAnnotation(MDAction::class.java) != null) {
                names.add(action.name)
            }
        }
    }

    private fun invokeFactory(name: String, args: Array<out Any?>): Any? {
        val target = resolveFactoryMethod(name, args)
        return if (requiresModelSession(target.method.name)) {
            McpSessionExecutor.execute("MCP:$name") {
                invokeMethod(target.instance, target.method, args)
            }
        } else {
            invokeMethod(target.instance, target.method, args)
        }
    }

    private fun invokeLayout(name: String, args: Array<out Any?>): Any? {
        val diagramPe = resolveLayoutDiagramPe(args)
        val layoutManager = LayoutManager(diagramPe)
        val method = resolveMethod(LayoutManager::class.java, name, args, layoutManager)
        val layoutArgs = stripLeadingDiagramArg(args, method)
        val result = if (requiresModelSession(method.name)) {
            McpSessionExecutor.execute("MCP:layout:$name") {
                invokeMethod(layoutManager, method, layoutArgs)
            }
        } else {
            invokeMethod(layoutManager, method, layoutArgs)
        }
        return layoutInvocationResult(result, method.name, diagramPe.diagram)
    }

    private fun resolveLayoutDiagramPe(args: Array<out Any?>): DiagramPresentationElement {
        if (args.isNotEmpty() && args[0] is DiagramPresentationElement) {
            return args[0] as DiagramPresentationElement
        }
        return OMFUtils.getActiveDiagram()
            ?: throw IllegalStateException("No active diagram for layout MCP call")
    }

    private fun layoutInvocationResult(result: Any?, methodName: String, diagram: Diagram): Any? {
        if (result != null) return result
        if (requiresModelSession(methodName)) {
            return linkedMapOf(
                "diagramId" to diagram.getID(),
                "diagramName" to diagram.humanName,
                "applied" to true
            )
        }
        return null
    }

    private fun stripLeadingDiagramArg(args: Array<out Any?>, method: Method): Array<out Any?> {
        if (args.isEmpty()) return emptyArray()
        if (args[0] is DiagramPresentationElement) {
            val stripped = args.copyOfRange(1, args.size)
            return if (stripped.size == method.parameterCount) stripped else args
        }
        return args
    }

    private fun invokeAction(actionName: String, args: Array<out Any?>): Any? {
        val action = findAction(actionName)
        val selected = extractElements(args)
        action.init()
        when {
            action.isDiagramAction -> action.executeDiagramAction(selected)
            action.isBrowserAction -> action.executeBrowserAction(selected)
            action.isMenuAction -> action.executeMenuAction(selected)
            else -> throw IllegalStateException(
                "Action $actionName has no browser, diagram or menu binding"
            )
        }
        return null
    }

    private fun findAction(actionName: String): AUIAction {
        val plugin = feature.plugin
            ?: throw IllegalStateException("MCP feature plugin is not initialized")
        for (omfFeature in plugin.features) {
            findInList(omfFeature.getUIActions(), actionName)?.let { return it }
            findInList(omfFeature.getProjectOnlyUIActions(), actionName)?.let { return it }
        }
        throw IllegalArgumentException("Unknown MCP action: $actionName")
    }

    private fun findInList(actions: List<UIAction>?, actionName: String): AUIAction? =
        actions?.firstOrNull { action ->
            action is AUIAction &&
                action.javaClass.getAnnotation(MDAction::class.java) != null &&
                action.name == actionName
        } as AUIAction?

    @Suppress("UNCHECKED_CAST")
    private fun extractElements(args: Array<out Any?>): List<Element> {
        if (args.isEmpty()) return emptyList()
        val resolved = ArrayList<Element>()
        for (arg in args) {
            when (arg) {
                is Element -> resolved.add(arg)
                is List<*> -> arg.forEach { item ->
                    when (item) {
                        is Element -> resolved.add(item)
                        else -> resolveElementArg(item)?.let { resolved.add(it) }
                    }
                }
                else -> resolveElementArg(arg)?.let { resolved.add(it) }
            }
        }
        return resolved
    }

    private fun invokeUndo(name: String): Any? {
        if (name.isNotEmpty() && !name.equals("undo", ignoreCase = true)) {
            throw IllegalArgumentException("Unknown undo operation: $name")
        }
        UndoManager.undo()
        return null
    }

    private fun invokeRedo(name: String): Any? {
        if (name.isNotEmpty() && !name.equals("redo", ignoreCase = true)) {
            throw IllegalArgumentException("Unknown redo operation: $name")
        }
        UndoManager.redo()
        return null
    }

    private fun invokeSimulation(name: String, args: Array<out Any?>): Any? {
        val operation = name.trim()
        when {
            operation.equals("run", ignoreCase = true) -> {
                val context = resolveElementArg(args.firstOrNull())
                    ?: throw IllegalArgumentException(
                        "Simulation requires a state machine or behavior element id as first argument"
                    )
                return runSimulationReflection(context)
            }
            else -> throw IllegalArgumentException("Unknown simulation operation: $name")
        }
    }

    private fun runSimulationReflection(context: Element): Map<String, Any?> {
        try {
            val simulationManagerClass = Class.forName(SIMULATION_MANAGER_CLASS)
            val simulateAsync = simulationManagerClass.methods.firstOrNull { method ->
                Modifier.isStatic(method.modifiers) &&
                    method.name == "simulateAsync" &&
                    method.parameterCount == 4 &&
                    method.parameterTypes[0].isAssignableFrom(context.javaClass) &&
                    method.parameterTypes[2] == Array<String>::class.java
            }
            if (simulateAsync != null) {
                val invokeResult = simulateAsync.invoke(
                    null,
                    context,
                    null,
                    emptyArray<String>(),
                    emptyArray<Any?>()
                )
                return simulationResult("simulateAsync", invokeResult)
            }
            val execute = simulationManagerClass.methods.firstOrNull { method ->
                Modifier.isStatic(method.modifiers) &&
                    method.name == "execute" &&
                    method.parameterCount == 2 &&
                    method.parameterTypes[0].isAssignableFrom(context.javaClass) &&
                    (method.parameterTypes[1] == java.lang.Boolean.TYPE ||
                        method.parameterTypes[1] == java.lang.Boolean::class.java)
            }
            if (execute != null) {
                val invokeResult = execute.invoke(null, context, false)
                return simulationResult("execute", invokeResult)
            }
            throw IllegalStateException(
                "Magic Model Analyst simulation API not found (expected static simulateAsync or execute on $SIMULATION_MANAGER_CLASS)"
            )
        } catch (e: ClassNotFoundException) {
            throw IllegalStateException(
                "Magic Model Analyst is not loaded (missing $SIMULATION_MANAGER_CLASS)",
                e
            )
        } catch (e: ReflectiveOperationException) {
            val cause = e.cause ?: e
            throw IllegalStateException("Failed to run MagicDraw simulation: ${cause.message}", cause)
        }
    }

    private fun simulationResult(invoked: String, invokeResult: Any?): Map<String, Any?> =
        linkedMapOf(
            "invoked" to invoked,
            "result" to invokeResult?.javaClass?.name
        )

    private fun invokeColor(name: String, args: Array<out Any?>): Any? {
        if (args.size < 2) {
            throw IllegalArgumentException("Color calls require PresentationElement and Color (or RGB int)")
        }
        val presentationElement = args[0] as? PresentationElement
            ?: throw IllegalArgumentException("First color argument must be a PresentationElement")
        val color = toColor(args[1])
        val methodName = name
        return McpSessionExecutor.execute("MCP:color:$methodName") {
            invokePresentationColor(presentationElement, methodName, color)
        }
    }

    private fun invokeProject(name: String, args: Array<out Any?>): Any? =
        when (name.trim().lowercase(Locale.ROOT)) {
            "get" -> describeProject(requireOpenProject())
            "getcurrent" -> getCurrentContext()
            "getasyncstatus" -> getAsyncStatus()
            "getall" -> {
                val projectsManager = Application.getInstance().projectsManager
                projectsManager.projects.map { describeProject(it) }
            }
            "create" -> createProject(args)
            "createsysml" -> createSysMLProject(args)
            "open" -> openProject(args)
            "close" -> closeProject(args)
            else -> throw IllegalArgumentException("Unknown project MCP operation: $name")
        }

    private fun createSysMLProject(args: Array<out Any?>): Map<String, Any?> {
        val options = projectOptions(args)
        val name = options["name"] as? String ?: "SysML Project"
        val path = options["path"] as? String ?: options["filePath"] as? String ?: ""
        val file = sysmlProjectFile(name, path)
        file.parentFile?.mkdirs()
        findOpenProject(name)?.let { return projectReadyEnvelope(describeProject(it)) }
        findOpenProject(file.absolutePath)?.let { return projectReadyEnvelope(describeProject(it)) }
        if (projectAsyncRequested(options, defaultAsync = true)) {
            return McpAsyncProjectWork.start("createSysML", name, file.absolutePath) {
                projectReadyEnvelope(createSysMLProjectBody(name, file))
            }
        }
        return projectReadyEnvelope(createSysMLProjectBody(name, file))
    }

    private fun createSysMLProjectBody(name: String, file: File): Map<String, Any?> {
        val directory = file.parentFile?.absolutePath
            ?: throw IllegalStateException("No directory for ${file.absolutePath}")
        val project = SysMLProjectBootstrap.create(directory, file.nameWithoutExtension)
        if (name.isNotBlank()) {
            project.title = name
        }
        McpAsyncProjectWork.publish(describeProject(project))
        val saved = project.fileName?.takeIf { it.isNotBlank() }?.let { File(it) }
        if (saved == null || saved.absolutePath != file.absolutePath) {
            val projectsManager = Application.getInstance().projectsManager
            val descriptor = ProjectDescriptorsFactory.createLocalProjectDescriptor(project, file)
            projectsManager.saveProject(descriptor, true)
            project.fileName = file.absolutePath
        }
        Application.getInstance().recentFilesManager.addRecentFileForced(
            project.fileName?.takeIf { it.isNotBlank() } ?: file.absolutePath
        )
        return describeProject(project)
    }

    /** Name only: last Save dialog directory. Explicit path may be a file or folder. */
    private fun sysmlProjectFile(name: String, path: String): File {
        val safeName = name.replace(Regex("""[\\/:*?"<>|]"""), "_").ifBlank { "SysML Project" }
        if (path.isNotBlank()) {
            val candidate = File(path)
            return when {
                candidate.isDirectory -> File(candidate, "$safeName.mdzip")
                path.endsWith(".mdzip", ignoreCase = true) ||
                    path.endsWith(".zip", ignoreCase = true) -> candidate
                else -> File(candidate, "$safeName.mdzip")
            }
        }
        return File(sysmlProjectDefaultDirectory(), "$safeName.mdzip")
    }

    private fun sysmlProjectDefaultDirectory(): File {
        val recent = saveDialogDirectory()
        if (recent != null) {
            return recent
        }
        val mdUserHome = magicDrawUserHomeDirectory()
        if (mdUserHome != null) {
            return File(mdUserHome)
        }
        return File(System.getProperty("user.home"), "MagicDraw")
    }

    /** Directory opened by File > Save (`GeneralOptionsGroup.getRecentDirectory`). */
    private fun saveDialogDirectory(): File? {
        val group = Application.getInstance().environmentOptions.getGroup(GeneralOptionsGroup.ID)
            as? GeneralOptionsGroup
            ?: return null
        val recent = group.recentDirectory?.takeIf { it.isNotBlank() } ?: return null
        val candidate = File(recent)
        return when {
            candidate.isDirectory -> candidate
            candidate.parentFile != null -> candidate.parentFile
            else -> null
        }
    }

    /** Compile stubs may omit [Application.environment]; resolve at runtime when present. */
    private fun magicDrawUserHomeDirectory(): String? =
        runCatching {
            val environment = Application::class.java.getMethod("environment").invoke(null)
                ?: return null
            environment.javaClass.getMethod("getUserHomeDirectory").invoke(environment) as? String
        }.getOrNull()?.takeIf { home -> home.isNotBlank() }

    private fun createProject(args: Array<out Any?>): Map<String, Any?> {
        val options = projectOptions(args)
        val name = options["name"] as? String
        val path = options["path"] as? String ?: options["filePath"] as? String
        if (projectAsyncRequested(options, defaultAsync = true)) {
            return McpAsyncProjectWork.start("create", name, path) {
                projectReadyEnvelope(createProjectBody(name, path))
            }
        }
        return projectReadyEnvelope(createProjectBody(name, path))
    }

    private fun createProjectBody(name: String?, path: String?): Map<String, Any?> {
        val projectsManager = Application.getInstance().projectsManager
        val project = projectsManager.createProject()
        if (!name.isNullOrBlank()) {
            project.title = name
        }
        McpAsyncProjectWork.publish(describeProject(project))
        if (!path.isNullOrBlank()) {
            val file = File(path)
            val descriptor = ProjectDescriptorsFactory.createLocalProjectDescriptor(project, file)
            projectsManager.saveProject(descriptor, true)
        }
        return describeProject(project)
    }

    private fun openProject(args: Array<out Any?>): Map<String, Any?> {
        val options = projectOptions(args)
        val path = firstStringArg(args)
            ?: (options["path"] as? String)
            ?: (options["filePath"] as? String)
            ?: throw IllegalArgumentException("open requires a project file path string")
        val file = File(path)
        if (!file.exists()) {
            throw IllegalArgumentException("Project file not found: $path")
        }
        if (projectAsyncRequested(options, defaultAsync = true)) {
            return McpAsyncProjectWork.start("open", file.nameWithoutExtension, file.absolutePath) {
                projectReadyEnvelope(openProjectBody(file))
            }
        }
        return projectReadyEnvelope(openProjectBody(file))
    }

    private fun openProjectBody(file: File): Map<String, Any?> {
        val projectsManager = Application.getInstance().projectsManager
        val descriptor = ProjectDescriptorsFactory.createProjectDescriptor(file.toURI())
        projectsManager.loadProject(descriptor, false)
        return describeProject(requireOpenProject())
    }

    private fun closeProject(args: Array<out Any?>): Map<String, Any?> {
        val options = projectOptions(args)
        val save = when (val saveArg = options["save"] ?: args.getOrNull(1)) {
            is Boolean -> saveArg
            is String -> saveArg.equals("true", ignoreCase = true)
            else -> false
        }
        val identifier = firstStringArg(args)
            ?: options["path"] as? String
            ?: options["filePath"] as? String
            ?: options["name"] as? String
        val projectsManager = Application.getInstance().projectsManager
        val project = if (identifier.isNullOrBlank()) {
            projectsManager.activeProject
                ?: throw IllegalStateException("No project is open")
        } else {
            findOpenProject(identifier)
                ?: throw IllegalArgumentException("No open project matching: $identifier")
        }
        val summary = describeProject(project)
        if (save) {
            val descriptor = ProjectDescriptorsFactory.getDescriptorForProject(project)
                ?: ProjectDescriptorsFactory.createLocalProjectDescriptor(project)
            projectsManager.saveProject(descriptor, true)
        }
        projectsManager.closeProjectNoSave(project)
        return summary
    }

    private fun findOpenProject(identifier: String): Project? {
        val projectsManager = Application.getInstance().projectsManager
        return projectsManager.getProjectByFileName(identifier)
            ?: projectsManager.getProjectByName(identifier)
            ?: projectsManager.getProject(identifier)
            ?: projectsManager.projects.firstOrNull { candidate ->
                candidate.name == identifier ||
                    candidate.title == identifier ||
                    candidate.fileName == identifier ||
                    candidate.file?.absolutePath == identifier ||
                    candidate.locationUri?.toString() == identifier
            }
    }

    private fun projectOptions(args: Array<out Any?>): Map<String, Any?> {
        val first = args.firstOrNull()
        if (first is Map<*, *>) {
            return first.entries.associate { (key, value) -> key.toString() to value }
        }
        val result = linkedMapOf<String, Any?>()
        val firstString = args.getOrNull(0) as? String
        val secondString = args.getOrNull(1) as? String
        when {
            firstString != null && secondString != null -> {
                result["name"] = firstString
                result["path"] = secondString
            }
            firstString != null && (firstString.contains('\\') || firstString.contains('/') ||
                firstString.endsWith(".mdzip", ignoreCase = true) ||
                firstString.endsWith(".zip", ignoreCase = true)) -> {
                result["path"] = firstString
            }
            firstString != null -> result["name"] = firstString
        }
        args.getOrNull(2)?.let { if (it is Boolean) result["save"] = it }
        return result
    }

    private fun firstStringArg(args: Array<out Any?>): String? =
        args.firstOrNull { it is String && it.isNotBlank() } as? String

    private fun requireOpenProject(): Project =
        OMFUtils.getProject()
            ?: throw IllegalStateException("No project is open")

    private fun getAsyncStatus(): Map<String, Any?> {
        noteOpenProjectIfRunning()
        return McpAsyncProjectWork.snapshot()
            ?: linkedMapOf(
                "phase" to "IDLE",
                "ready" to true,
                "running" to false,
                "hint" to "No background project operation; use project/getCurrent when a project is open."
            )
    }

    /**
     * Create/save can stay on a MagicDraw progress dialog after the project is already open.
     * Report that project as ready so clients stop polling.
     */
    private fun noteOpenProjectIfRunning() {
        val async = McpAsyncProjectWork.snapshot() ?: return
        if (async["running"] != true || async["ready"] == true) return
        val title = async["expectedTitle"] as? String
        val path = async["expectedFilePath"] as? String
        val project = listOfNotNull(title, path).firstNotNullOfOrNull { candidate ->
            runCatching { findOpenProject(candidate) }.getOrNull()
        } ?: return
        val summary = runCatching { describeProject(project) }.getOrElse {
            linkedMapOf(
                "name" to project.name,
                "title" to project.title,
                "filePath" to path
            )
        }
        McpAsyncProjectWork.publish(summary)
    }

    private fun getCurrentContext(): Map<String, Any?> {
        noteOpenProjectIfRunning()
        McpAsyncProjectWork.snapshot()?.let { async ->
            if (async["running"] == true) {
                @Suppress("UNCHECKED_CAST")
                val opened = async["project"] as? Map<String, Any?>
                if (opened != null && async["ready"] == true) {
                    val summary = opened.toMutableMap()
                    summary["ready"] = true
                    summary["status"] = "complete"
                    summary["async"] = async
                    return summary
                }
                return linkedMapOf(
                    "ready" to false,
                    "status" to "pending",
                    "async" to async
                )
            }
            if (async["phase"] == "FAILED") {
                return linkedMapOf(
                    "ready" to false,
                    "status" to "failed",
                    "async" to async
                )
            }
            @Suppress("UNCHECKED_CAST")
            val fromAsync = async["project"] as? Map<String, Any?>
            if (fromAsync != null) {
                val summary = fromAsync.toMutableMap()
                summary["ready"] = true
                summary["status"] = "complete"
                summary["async"] = async
                val activeDiagram = runCatching { OMFUtils.getActiveDiagram() }.getOrNull()
                summary["diagram"] = activeDiagram?.let { describeDiagram(it) }
                return summary
            }
        }
        val summary = projectReadyEnvelope(describeProject(requireOpenProject())).toMutableMap()
        McpAsyncProjectWork.snapshot()?.let { summary["async"] = it }
        val activeDiagram = runCatching { OMFUtils.getActiveDiagram() }.getOrNull()
        summary["diagram"] = activeDiagram?.let { describeDiagram(it) }
        return summary
    }

    private fun projectReadyEnvelope(summary: Map<String, Any?>): Map<String, Any?> {
        val envelope = LinkedHashMap(summary)
        envelope["ready"] = true
        envelope["status"] = "complete"
        return envelope
    }

    private fun projectAsyncRequested(options: Map<String, Any?>, defaultAsync: Boolean): Boolean =
        when (val async = options["async"]) {
            is Boolean -> async
            is String -> async.equals("true", ignoreCase = true) ||
                async.equals("yes", ignoreCase = true)
            null -> defaultAsync
            else -> defaultAsync
        }

    private fun describeDiagram(diagramPe: DiagramPresentationElement): Map<String, Any?> {
        val diagram = diagramPe.diagram
        return linkedMapOf(
            "id" to diagram.getID(),
            "humanName" to diagram.humanName,
            "name" to (diagram as? NamedElement)?.name,
            "diagramType" to diagramPe.diagramType?.type
        )
    }

    private fun describeProject(project: Project): Map<String, Any?> {
        val filePath = project.fileName?.takeIf { it.isNotBlank() }
            ?: project.file?.absolutePath
            ?: project.locationUri?.toString()
        val id = project.remoteID?.takeIf { it.isNotBlank() }
            ?: runCatching { project.getID() }.getOrNull()?.takeIf { it.isNotBlank() }
        val summary = linkedMapOf<String, Any?>(
            "name" to project.name,
            "title" to project.title,
            "filePath" to filePath,
            "id" to id,
            "dirty" to project.isDirty,
            "remote" to project.isRemote
        )
        val root = project.primaryModel as? Element
        if (root != null) {
            summary["root"] = elementInfo(root)
        }
        return summary
    }

    private fun invokeCreate(name: String, args: Array<out Any?>): Any? {
        val operation = name.trim()
        return when (operation.lowercase(Locale.ROOT)) {
            CreateElementTools.OPERATION_LIST -> {
                val owner = resolveCreateOwner(args, 0)
                CreateElementTools.listTypeNames(owner)
            }
            CreateElementTools.OPERATION_CREATE -> {
                val typeName = args.firstOrNull() as? String
                    ?: throw IllegalArgumentException("create requires type name as first argument")
                val owner = resolveCreateOwner(args, 1)
                val explicitName = args.getOrNull(2) as? String
                CreateElementTools.create(feature, typeName, owner, explicitName)
            }
            else -> {
                val owner = resolveCreateOwner(args, 0)
                val explicitName = args.getOrNull(1) as? String
                CreateElementTools.create(feature, operation, owner, explicitName)
            }
        }
    }

    private fun resolveCreateOwner(args: Array<out Any?>, startIndex: Int): Element {
        val project = requireOpenProject()
        val defaultOwner = CreateElementTools.defaultOwner(project)
            ?: throw IllegalStateException("Project has no primary model")
        if (startIndex >= args.size) return defaultOwner
        return resolveElementArg(args[startIndex]) ?: defaultOwner
    }

    private fun invokeModel(name: String, args: Array<out Any?>): Any? =
        when (name.trim().lowercase(Locale.ROOT)) {
            "getroot" -> getModelRoot()
            "getelementbyid" -> getElementByID(args)
            "getelementsbyname" -> getElementsByName(args)
            "getbyqualifiedname" -> getByQualifiedName(args)
            "set" -> modelSet(args)
            "remove" -> modelRemove(args)
            "assignstereotypeicon" -> assignStereotypeIcon(args)
            "assignelementimage" -> assignElementImage(args)
            "vertical" -> vertical(args)
            "transverse" -> transverse(args)
            "portcontext" -> portContext(args)
            else -> throw IllegalArgumentException("Unknown model MCP operation: $name")
        }

    private fun getModelRoot(): Map<String, Any?> {
        val project = requireOpenProject()
        val root = project.primaryModel as? Element
            ?: throw IllegalStateException("Project has no primary model")
        return elementInfo(root)
    }


    private fun assignStereotypeIcon(args: Array<out Any?>): Map<String, Any?> {
        val element = resolveElementArg(args.getOrNull(0))
            ?: throw IllegalArgumentException("assignStereotypeIcon requires stereotype element id as first argument")
        val stereotype = element as? Stereotype
            ?: throw IllegalArgumentException("Element is not a Stereotype: ${element.humanName}")
        val path = coerceStringValue(args.getOrNull(1))
        if (path.isBlank()) {
            throw IllegalArgumentException("assignStereotypeIcon requires icon file path as second argument")
        }
        val file = File(path)
        if (!file.isFile) {
            throw IllegalArgumentException("Icon file not found: ${file.absolutePath}")
        }
        return McpSessionExecutor.execute("MCP:model:assignStereotypeIcon") {
            StereotypesHelper.assignImageFilesToStereotype(stereotype, listOf(file))
            stereotypeIconSummary(stereotype)
        }
    }

    private fun stereotypeIconSummary(stereotype: Stereotype): Map<String, Any?> {
        val info = elementInfo(stereotype).toMutableMap()
        info["hasIcon"] = stereotype.hasIcon()
        val image = stereotype.icon.firstOrNull()
        if (image != null) {
            info["iconLocation"] = image.location
            info["iconFormat"] = image.format
        }
        return info
    }

    private fun assignElementImage(args: Array<out Any?>): Map<String, Any?> {
        val element = resolveElementArg(args.getOrNull(0))
            ?: throw IllegalArgumentException("assignElementImage requires element id as first argument")
        val path = coerceStringValue(args.getOrNull(1))
        if (path.isBlank()) {
            throw IllegalArgumentException("assignElementImage requires image file path as second argument")
        }
        val file = File(path)
        if (!file.isFile) {
            throw IllegalArgumentException("Image file not found: ${file.absolutePath}")
        }
        return McpSessionExecutor.execute("MCP:model:assignElementImage") {
            val project = requireOpenProject()
            val image = ModelHelperInternal.createImage(project.elementsFactory, listOf(file))
            ElementImageHelper.setCustomImageInformation(element, image)
            elementCustomImageSummary(element)
        }
    }

    private fun elementCustomImageSummary(element: Element): Map<String, Any?> {
        val info = elementInfo(element).toMutableMap()
        val imageInfo = ElementImageHelper.getCustomImageInformation(element)
        if (imageInfo != null) {
            info["customImageContent"] = imageInfo.content?.take(80)
            info["customImageLocation"] = imageInfo.location
            info["customImageFormat"] = imageInfo.format
        }
        return info
    }

    private fun modelRemove(args: Array<out Any?>): Map<String, Any?> {
        val element = resolveElementArg(args.firstOrNull())
            ?: throw IllegalArgumentException("remove requires element id as first argument")
        val info = elementInfo(element)
        McpSessionExecutor.execute("MCP:model:remove") {
            ModelElementsManager.getInstance().removeElement(element)
        }
        return linkedMapOf("removed" to true, "element" to info)
    }

    private fun modelSet(args: Array<out Any?>): Map<String, Any?> {
        val element = resolveElementArg(args.getOrNull(0))
            ?: throw IllegalArgumentException("set requires element id as first argument")
        val propertyName = args.getOrNull(1) as? String
            ?: throw IllegalArgumentException("set requires property name as second argument")
        val valueArg = args.getOrNull(2)
        return McpSessionExecutor.execute("MCP:model:set") {
            applyModelProperty(element, propertyName, valueArg)
            elementInfo(element)
        }
    }

    private fun applyModelProperty(element: Element, propertyName: String, valueArg: Any?) {
        if (propertyName.equals("name", ignoreCase = true)) {
            val named = element as? NamedElement
                ?: throw IllegalArgumentException("Element is not a NamedElement")
            named.name = coerceStringValue(valueArg)
            return
        }
        val setterName = "set" + propertyName.replaceFirstChar {
            if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString()
        }
        val setter = findSingleArgumentSetter(element.javaClass, setterName)
            ?: throw IllegalArgumentException("No setter $setterName on ${element.javaClass.simpleName}")
        val paramType = setter.parameterTypes[0]
        val value = coercePropertyValue(valueArg, paramType)
        try {
            setter.isAccessible = true
            setter.invoke(element, value)
        } catch (e: ReflectiveOperationException) {
            throw IllegalStateException("Failed to invoke ${setter.name}", e)
        }
    }

    private fun findSingleArgumentSetter(type: Class<*>, setterName: String): Method? {
        var current: Class<*>? = type
        while (current != null && current != Any::class.java) {
            for (method in current.declaredMethods) {
                if (method.name == setterName &&
                    method.parameterCount == 1 &&
                    Modifier.isPublic(method.modifiers)
                ) {
                    return method
                }
            }
            current = current.superclass
        }
        return null
    }

    private fun coerceStringValue(valueArg: Any?): String =
        when (valueArg) {
            null -> ""
            is String -> valueArg
            else -> valueArg.toString()
        }

    private fun coercePropertyValue(valueArg: Any?, paramType: Class<*>): Any? {
        if (valueArg == null) return null
        if (paramType.isAssignableFrom(valueArg.javaClass)) return valueArg
        if (Element::class.java.isAssignableFrom(paramType)) {
            val resolved = when (valueArg) {
                is Element -> valueArg
                else -> resolveElementArg(valueArg)
            }
            if (resolved != null && paramType.isAssignableFrom(resolved.javaClass)) {
                return resolved
            }
            throw IllegalArgumentException(
                "Expected element reference for property of type ${paramType.simpleName}"
            )
        }
        if (paramType == String::class.java) return coerceStringValue(valueArg)
        if (paramType == Boolean::class.java || paramType == java.lang.Boolean.TYPE) {
            return when (valueArg) {
                is Boolean -> valueArg
                is String -> valueArg.equals("true", ignoreCase = true)
                else -> throw IllegalArgumentException("Expected boolean for ${paramType.simpleName}")
            }
        }
        if (paramType == Int::class.java || paramType == Integer.TYPE) {
            return when (valueArg) {
                is Number -> valueArg.toInt()
                is String -> valueArg.toInt()
                else -> throw IllegalArgumentException("Expected int for ${paramType.simpleName}")
            }
        }
        throw IllegalArgumentException(
            "Unsupported property value type ${paramType.simpleName} from ${valueArg.javaClass.simpleName}"
        )
    }

    private fun presentAllDiagrams(): List<Map<String, Any?>> {
        val project = requireOpenProject()
        val root = project.primaryModel as? Element
            ?: throw IllegalStateException("Project has no primary model")
        val diagrams = collectOwnedRecursive(root).filterIsInstance<Diagram>()
        return diagrams.map { diagram ->
            try {
                presentDiagram(diagram)
            } catch (error: Exception) {
                val root = error.cause ?: error
                linkedMapOf(
                    "diagramId" to diagram.getID(),
                    "diagramName" to diagram.humanName,
                    "error" to (root.message ?: root.javaClass.simpleName)
                )
            }
        }
    }

    /**
     * Symbols and paths are created inside a session. Quick layout runs after that session
     * closes, otherwise MagicDraw lays out shapes before relationship symbols exist.
     */
    private fun presentDiagram(diagram: Diagram): Map<String, Any?> {
        SysMLDiagramFactory.open(diagram)
        val summary = McpSessionExecutor.execute("MCP:diagram:present") {
            DiagramPresenter.display(diagram)
        }.toMutableMap()
        val displayed = summary["displayed"] as? Int ?: 0
        val laidOut = displayed > 0 && DiagramPresenter.layout(diagram)
        summary["layout"] = laidOut
        return summary
    }

    private fun invokeDiagram(name: String, args: Array<out Any?>): Any? =
        when (name.trim().lowercase(Locale.ROOT)) {
            "list" -> SysMLDiagramFactory.list()
            "create" -> {
                val diagramType = args.getOrNull(0) as? String
                    ?: throw IllegalArgumentException("diagram create requires diagram type as first argument")
                val owner = resolveElementArg(args.getOrNull(1))
                    ?: throw IllegalArgumentException("diagram create requires owner element id as second argument")
                val diagramName = args.getOrNull(2) as? String
                val diagram = McpSessionExecutor.execute("MCP:diagram:create") {
                    SysMLDiagramFactory.create(diagramType, owner, diagramName)
                }
                elementInfo(diagram)
            }
            "open" -> {
                val diagram = resolveElementArg(args.firstOrNull()) as? Diagram
                    ?: throw IllegalArgumentException("diagram open requires a diagram element id")
                SysMLDiagramFactory.open(diagram)
                elementInfo(diagram)
            }
            "present" -> {
                val diagram = resolveElementArg(args.firstOrNull()) as? Diagram
                    ?: throw IllegalArgumentException("diagram present requires a diagram element id")
                presentDiagram(diagram)
            }
            "presentall" -> presentAllDiagrams()
            "getselection" -> diagramGetSelection()
            else -> throw IllegalArgumentException("Unknown diagram MCP operation: $name")
        }

    private fun getElementByID(args: Array<out Any?>): Map<String, Any?> {
        val element = resolveElementArg(args.firstOrNull())
            ?: throw IllegalArgumentException("getElementByID requires an element id string or {\"elementId\":\"...\"}")
        return elementInfo(element)
    }

    private fun invokeBrowser(name: String, args: Array<out Any?>): Any? =
        when (name.trim().lowercase(Locale.ROOT)) {
            "select" -> browserSelect(args)
            "selectbyname" -> browserSelectByName(args)
            "getselection" -> browserGetSelection()
            else -> throw IllegalArgumentException("Unknown browser MCP operation: $name")
        }

    private fun browserGetSelection(): Map<String, Any?> {
        requireOpenProject()
        val elements = OMFUtils.getSelectedBrowserElements()
        return linkedMapOf(
            "source" to "browser",
            "elements" to elements.map { elementInfo(it) }
        )
    }

    private fun diagramGetSelection(): Map<String, Any?> {
        requireOpenProject()
        val diagramPe = OMFUtils.getActiveDiagram()
        val presentations = OMFUtils.getSelectedDiagramPresentationElements()
        val elementsById = linkedMapOf<String, Element>()
        presentations.forEach { pe ->
            pe.element?.let { el -> elementsById.putIfAbsent(el.getID(), el) }
        }
        return linkedMapOf(
            "source" to "diagram",
            "diagram" to diagramPe?.let { describeDiagram(it) },
            "presentations" to presentations.map { presentationInfo(it) },
            "elements" to elementsById.values.map { elementInfo(it) }
        )
    }

    private fun presentationInfo(presentation: PresentationElement): Map<String, Any?> {
        val element = presentation.element
        return linkedMapOf(
            "id" to presentation.getID(),
            "humanName" to presentation.humanName,
            "elementId" to element?.getID(),
            "element" to element?.let { elementInfo(it) }
        )
    }

    private fun browserSelect(args: Array<out Any?>): Map<String, Any?> {
        val element = resolveElementArg(args.firstOrNull())
            ?: throw IllegalArgumentException("browser select requires element id")
        OMFUtils.selectElementInContainmentTree(element.getID())
        return elementInfo(element)
    }

    private fun browserSelectByName(args: Array<out Any?>): Map<String, Any?> {
        val specMap = args.firstOrNull() as? Map<*, *>
            ?: throw IllegalArgumentException("selectByName requires a single argument object")
        val request = SelectByName.parseRequest(specMap)
        val candidates = findElementsByNameAndType(request.name, request.typeKey)
        if (candidates.isEmpty()) {
            throw IllegalArgumentException("not-found")
        }
        if (candidates.size == 1) {
            val element = candidates.single()
            OMFUtils.selectElementInContainmentTree(element.getID())
            return elementInfo(element)
        }
        val chains = candidates.map { nameChainFromElement(it) }
        val winnerIndexes = SelectByName.winnersByPathScore(chains, request.path)
        val winners = winnerIndexes.map { candidates[it] }
        if (winners.size == 1) {
            val element = winners.single()
            OMFUtils.selectElementInContainmentTree(element.getID())
            return elementInfo(element)
        }
        OMFUtils.selectElementsInContainmentTree(winners)
        throw IllegalArgumentException("ambiguous")
    }

    /**
     * Named elements called [name]. Finder first (fast); only when it finds no exact match do we walk the
     * ownership tree, in case Finder skips some nested elements.
     */
    private fun collectByName(name: String): LinkedHashMap<String, Element> {
        val project = requireOpenProject()
        val byId = linkedMapOf<String, Element>()
        for (model in project.models) {
            val batch: Collection<Element> = Finder.byNameAllRecursively().find(
                model,
                arrayOf(NamedElement::class.java),
                name
            )
            for (element in batch) {
                if ((element as? NamedElement)?.name == name) byId[element.getID()] = element
            }
        }
        if (byId.isEmpty()) {
            for (model in project.models) {
                val root = model as? Element ?: continue
                for (element in collectOwnedRecursive(root)) {
                    if ((element as? NamedElement)?.name == name) byId[element.getID()] = element
                }
            }
        }
        return LinkedHashMap(byId)
    }

    private fun findElementsByNameAndType(name: String, typeKey: String): List<Element> {
        val byId = collectByName(name)
        return byId.values.filter { element ->
            (element as? NamedElement)?.name == name &&
                SelectByName.humanTypeMatches(typeKey, element.humanType)
        }
    }

    private fun nameChainFromElement(element: Element): List<String> {
        val leafFirst = mutableListOf<String>()
        var current: Element? = element
        while (current != null) {
            (current as? NamedElement)?.name?.let { leafFirst.add(it) }
            val owner = current.owner
            if (owner == null || owner is Model) break
            current = owner
        }
        return leafFirst.asReversed()
    }

    private fun qualifiedNameOf(element: Element): String {
        val sb = StringBuilder()
        ComparatorUtils.toQualifiedName(element, sb)
        return sb.toString()
    }

    private fun findByPathSegments(root: Element, segments: List<String>): Element? {
        if (segments.isEmpty()) return root
        var current: Element = root
        for (segment in segments) {
            if (segment == "Model" && (current as? NamedElement)?.name == "Model") continue
            val next = current.ownedElement.firstOrNull { owned ->
                (owned as? NamedElement)?.name == segment
            } ?: return null
            current = next
        }
        return current
    }

    private fun getByQualifiedName(args: Array<out Any?>): Map<String, Any?> {
        val qname = firstStringArg(args)?.trim()
            ?: throw IllegalArgumentException("getByQualifiedName requires qualified name string")
        val project = requireOpenProject()
        val segments = qname.split("::").filter { it.isNotEmpty() }
        for (model in project.models) {
            val root = model as? Element ?: continue
            val exact = collectOwnedRecursive(root).firstOrNull { qualifiedNameOf(it) == qname }
            if (exact != null) return elementInfo(exact)
            if (qualifiedNameOf(root) == qname) return elementInfo(root)
            findByPathSegments(root, segments)?.let { return elementInfo(it) }
        }
        throw IllegalArgumentException("No element for qualified name: $qname")
    }

    private fun getElementsByName(args: Array<out Any?>): List<Map<String, Any?>> {
        val name = firstStringArg(args)
            ?: (args.firstOrNull() as? Map<*, *>)?.get("name") as? String
            ?: throw IllegalArgumentException("getElementsByName requires a name string")
        val byId = collectByName(name)
        return byId.values.map { elementInfo(it) }
    }

    private fun vertical(args: Array<out Any?>): Any {
        val element = resolveElementArg(args.firstOrNull())
            ?: throw IllegalArgumentException("vertical requires an element id")
        val options = verticalOptions(args)
        val direction = (
            options["direction"] as? String
                ?: "children"
            ).trim().lowercase(Locale.ROOT)
        val recursive = when (val value = options["recursive"]) {
            is Boolean -> value
            is String -> value.equals("true", ignoreCase = true)
            else -> false
        }
        val includeProfiles = when (val value = options["includeProfiles"]) {
            is Boolean -> value
            is String -> value.equals("true", ignoreCase = true)
            else -> false
        }
        return when (direction) {
            "owner" -> {
                val owner = element.owner
                    ?: return emptyMap<String, Any?>()
                elementInfo(owner)
            }
            "ancestors" -> {
                val ancestors = mutableListOf<Map<String, Any?>>()
                var current = element.owner
                while (current != null) {
                    ancestors.add(elementInfo(current))
                    current = current.owner
                }
                ancestors
            }
            "children", "child", "owned" -> {
                val children = if (recursive) {
                    collectOwnedRecursive(element)
                } else {
                    element.ownedElement
                }
                children
                    .filter { shouldIncludeInVerticalChild(it, includeProfiles) }
                    .map { elementInfo(it) }
            }
            else -> throw IllegalArgumentException(
                "Unknown vertical direction '$direction' (use children, owner, or ancestors)"
            )
        }
    }

    private fun collectOwnedRecursive(root: Element): List<Element> {
        val result = mutableListOf<Element>()
        val queue = ArrayDeque<Element>()
        queue.addAll(root.ownedElement)
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            result.add(current)
            queue.addAll(current.ownedElement)
        }
        return result
    }

    private fun transverse(args: Array<out Any?>): List<Map<String, Any?>> {
        val element = resolveElementArg(args.firstOrNull())
            ?: throw IllegalArgumentException("transverse requires an element id")
        val related = linkedMapOf<String, Map<String, Any?>>()
        for (relationship in element.get_relationshipOfRelatedElement()) {
            val relationshipMetaclass = relationship.classType?.simpleName
                ?: relationship.humanType
                ?: relationship.javaClass.simpleName
            for (relatedElement in relationship.relatedElement) {
                if (relatedElement === element) continue
                val info = elementInfo(relatedElement).toMutableMap()
                info["relationship"] = relationshipMetaclass
                info["relationshipId"] = relationship.getID()
                related[relatedElement.getID()] = info
            }
        }
        return related.values.toList()
    }

    private fun resolveElementArg(value: Any?): Element? =
        when (value) {
            is Element -> value
            is String -> {
                requireOpenProject().getElementByID(value) as? Element
                    ?: throw IllegalArgumentException("No element for id $value")
            }
            is Map<*, *> -> {
                val elementId = value["elementId"] as? String
                    ?: value["id"] as? String
                if (elementId != null) {
                    requireOpenProject().getElementByID(elementId) as? Element
                        ?: throw IllegalArgumentException("No element for id $elementId")
                } else {
                    null
                }
            }
            else -> null
        }

    private fun verticalOptions(args: Array<out Any?>): Map<String, Any?> {
        val fromSecond = namedOptions(args.getOrNull(1))
        if (fromSecond.isNotEmpty()) return fromSecond
        val fromThird = namedOptions(args.getOrNull(2))
        if (fromThird.isNotEmpty()) return fromThird
        val direction = args.getOrNull(1) as? String
        val recursive = args.getOrNull(2)
        return buildMap {
            if (direction != null) put("direction", direction)
            if (recursive is Boolean) put("recursive", recursive)
        }
    }

    private fun shouldIncludeInVerticalChild(element: Element, includeProfiles: Boolean): Boolean {
        if (!includeProfiles && (element is Profile || element is ProfileApplication)) {
            return false
        }
        return runCatching { element.isEditable }.getOrDefault(true)
    }

    private fun isFactoryMethodExposed(methodName: String): Boolean {
        if (methodName == "reInitFactory") return false
        if (methodName.startsWith("get")) return false
        return true
    }

    private fun namedOptions(value: Any?): Map<String, Any?> =
        if (value is Map<*, *>) {
            value.entries.associate { (key, entryValue) -> key.toString() to entryValue }
        } else {
            emptyMap()
        }

    private fun elementInfo(element: Element): Map<String, Any?> {
        val metaclass = element.classType?.simpleName
            ?: element.humanType
            ?: element.javaClass.simpleName
        val info = linkedMapOf<String, Any?>(
            "id" to element.getID(),
            "humanName" to element.humanName,
            "metaclass" to metaclass,
            "ownerId" to element.owner?.getID(),
            "name" to ((element as? NamedElement)?.name)
        )
        if (element is TypedElement) {
            val type = element.type
            if (type != null) {
                info["typeId"] = type.getID()
                info["typeName"] = (type as? NamedElement)?.name
            }
        }
        return info
    }

    private fun portContext(args: Array<out Any?>): Map<String, Any?> {
        val port = resolveElementArg(args.firstOrNull()) as? Port
            ?: throw IllegalArgumentException("portContext requires a ProxyPort element id")
        val interfaceBlock =
            port.type as? com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Class
        val flows = ArrayList<Map<String, Any?>>()
        if (interfaceBlock != null) {
            val sysml = com.samares_engineering.omf.omf_core_framework.utils.profile.Profile._getSysml()
            interfaceBlock.ownedElement.filterIsInstance<Property>()
                .filter { sysml.flowProperty().`is`(it) }
                .forEach { flow ->
                    val direction = sysml.flowProperty().getDirection(flow)
                    val directionLabel = when (direction) {
                        SysMLProfile.FlowDirectionKindEnum.IN -> "in"
                        SysMLProfile.FlowDirectionKindEnum.OUT -> "out"
                        SysMLProfile.FlowDirectionKindEnum.INOUT -> "inout"
                        else -> null
                    }
                    val signal = flow.type as? Signal
                    flows.add(
                        linkedMapOf(
                            "flowPropertyId" to flow.getID(),
                            "flowPropertyName" to flow.name,
                            "direction" to directionLabel,
                            "signalId" to signal?.getID(),
                            "signalName" to signal?.name,
                        )
                    )
                }
        }
        return linkedMapOf(
            "port" to elementInfo(port),
            "interfaceBlock" to interfaceBlock?.let { elementInfo(it) },
            "flowProperties" to flows,
        )
    }

    private fun toColor(value: Any?): Color =
        when (value) {
            is Color -> value
            is Int -> Color(value)
            else -> throw IllegalArgumentException("Color argument must be java.awt.Color or RGB int")
        }

    private fun invokePresentationColor(
        presentationElement: PresentationElement,
        methodName: String,
        color: Color
    ) {
        try {
            val method = presentationElement.javaClass.getMethod(methodName, Color::class.java)
            method.invoke(presentationElement, color)
        } catch (e: NoSuchMethodException) {
            throw IllegalArgumentException(
                "Presentation element does not support $methodName(Color)",
                e
            )
        } catch (e: ReflectiveOperationException) {
            throw IllegalStateException("Failed to apply color $methodName", e)
        }
    }

    private fun resolveFactoryMethod(name: String, args: Array<out Any?>): FactoryMethodTarget {
        val qualified = name.trim()
        val (factorySimpleName, methodName) = if (qualified.contains('.')) {
            val dot = qualified.lastIndexOf('.')
            qualified.substring(0, dot) to qualified.substring(dot + 1)
        } else {
            null to qualified
        }
        val callArgs = args
        val matches = mutableListOf<FactoryMethodTarget>()
        for (factory in FactoryManager.factories) {
            if (factorySimpleName != null && factory.javaClass.simpleName != factorySimpleName) continue
            for (method in findMethodsOnHierarchy(factory.javaClass, methodName)) {
                if (method.parameterCount == callArgs.size) {
                    matches.add(FactoryMethodTarget(factory, method))
                }
            }
        }
        if (matches.isEmpty()) {
            val available = factoryMethodParameterCounts(factorySimpleName, methodName)
            if (available.isNotEmpty()) {
                throw IllegalArgumentException(
                    "Factory method $qualified has no overload with ${callArgs.size} argument(s). " +
                        "Available argument counts: ${available.joinToString()}"
                )
            }
            throw IllegalArgumentException("Unknown factory MCP method: $qualified")
        }
        if (matches.size > 1 && factorySimpleName == null) {
            throw IllegalArgumentException(
                "Ambiguous factory method $methodName; use FactorySimpleName.$methodName"
            )
        }
        return matches.firstOrNull { parametersMatch(it.method, callArgs) } ?: matches.first()
    }

    private fun findMethodsOnHierarchy(type: Class<*>, methodName: String): List<Method> {
        val methods = mutableListOf<Method>()
        var current: Class<*>? = type
        while (current != null && current != Any::class.java) {
            for (method in current.declaredMethods) {
                if (Modifier.isPublic(method.modifiers) &&
                    !Modifier.isStatic(method.modifiers) &&
                    method.name == methodName
                ) {
                    methods.add(method)
                }
            }
            current = current.superclass
        }
        return methods
    }

    private fun factoryMethodParameterCounts(factorySimpleName: String?, methodName: String): List<Int> {
        val counts = linkedSetOf<Int>()
        for (factory in FactoryManager.factories) {
            if (factorySimpleName != null && factory.javaClass.simpleName != factorySimpleName) continue
            for (method in findMethodsOnHierarchy(factory.javaClass, methodName)) {
                counts.add(method.parameterCount)
            }
        }
        return counts.toList()
    }

    private fun resolveMethod(
        type: Class<*>,
        name: String,
        args: Array<out Any?>,
        @Suppress("UNUSED_PARAMETER") instance: Any
    ): Method {
        val methodName = name.trim()
        val candidates = mutableListOf<Method>()
        var current: Class<*>? = type
        while (current != null && current != Any::class.java) {
            for (method in current.declaredMethods) {
                if (Modifier.isPublic(method.modifiers) &&
                    !Modifier.isStatic(method.modifiers) &&
                    method.name == methodName
                ) {
                    candidates.add(method)
                }
            }
            current = current.superclass
        }
        if (candidates.isEmpty()) {
            throw IllegalArgumentException("Unknown method $methodName on ${type.simpleName}")
        }
        var callArgs = args
        if (callArgs.isNotEmpty() && callArgs[0] is DiagramPresentationElement) {
            callArgs = callArgs.copyOfRange(1, callArgs.size)
        }
        candidates.firstOrNull { it.parameterCount == callArgs.size && parametersMatch(it, callArgs) }
            ?.let { return it }
        return candidates.firstOrNull { it.parameterCount == callArgs.size }
            ?: throw IllegalArgumentException(
                "No overload of $methodName matches ${callArgs.size} argument(s)"
            )
    }

    private fun parametersMatch(method: Method, args: Array<out Any?>): Boolean {
        val types = method.parameterTypes
        for (i in types.indices) {
            val arg = args.getOrNull(i) ?: continue
            if (!types[i].isAssignableFrom(arg.javaClass)) return false
        }
        return true
    }

    private fun invokeMethod(target: Any, method: Method, args: Array<out Any?>): Any? {
        try {
            method.isAccessible = true
            return method.invoke(target, *args)
        } catch (e: ReflectiveOperationException) {
            val cause = e.cause ?: e
            throw IllegalStateException("MCP invoke failed for ${method.name}: ${cause.message}", cause)
        }
    }

    private fun requiresModelSession(methodName: String): Boolean {
        val lower = methodName.lowercase(Locale.ROOT)
        return lower.startsWith("create") ||
            lower.startsWith("add") ||
            lower.startsWith("set") ||
            lower.startsWith("delete") ||
            lower.startsWith("refresh") ||
            lower.startsWith("display") ||
            lower.startsWith("apply")
    }

    private data class FactoryMethodTarget(
        val instance: AMagicDrawFactory,
        val method: Method
    )

    companion object {
        private const val SIMULATION_MANAGER_CLASS = "com.nomagic.magicdraw.simulation.SimulationManager"
    }
}
