# MCP Server for MagicDraw — design and exploration notes

Status: **spike** (branch `feature/mcp-server`). The code lives in
`omf-public-features/src/main/java/com/samares_engineering/omf/omf_public_features/mcp_hugo/` and is registered in
`OMFExamplePlugin` as `McpServerFeature`. This document records what was explored, the decisions taken, and the
catalogue of tools planned for later iterations.

## 1. Goals and non-goals

Goal: let an external LLM agent (Claude Code, Claude Desktop, Cursor, any MCP client) read, search, edit and configure
the MagicDraw/Cameo instance that a modeller has open, through OMF. The agent sees MagicDraw as a set of typed,
documented tools; OMF provides the session, threading, option and feature plumbing.

Non-goals (for now): multi-user or remote access, replacing OMF features with agent-driven scripts, running without a
MagicDraw UI, SysML v2 API (the 2026x SysML v2 REST API is a separate surface).

## 2. Architecture

```
 Agent (Claude Code, Claude Desktop, ...)
   │  MCP over Streamable HTTP  —  http://127.0.0.1:9852/mcp  (+ optional "Authorization: Bearer <token>")
   ▼
 Ktor CIO embedded server (inside the MagicDraw JVM, OMF plugin classloader)     McpServerRunner
   │  io.modelcontextprotocol kotlin-sdk-server: sessions, JSON-RPC, tools/resources registry
   ▼
 McpServerBuilder  →  tool groups (ProjectTools, ElementReadTools, ElementEditTools, OptionTools) + omf://guide resource
   │  Server.modelTool(...)                                                       McpToolSupport
   ▼
 ModelThread  (SwingUtilities.invokeAndWait: every tool body runs on the EDT; writes serialized by a lock)
   ▼
 McpSessionExecutor  (one MagicDraw SessionManager session per write tool, cancel + rethrow on any failure)
   ▼
 MagicDraw OpenAPI + OMF utilities (SysMLFactory, Finder, StereotypesHelper, CoreHelper, LockerManager, OptionsHelper...)
```

| Component | File | Role |
|---|---|---|
| Feature | `McpServerFeature.kt` | `SimpleFeature("MCP Server Feature")`: options, 2 menu actions, startup hook, start/stop wiring |
| Options | `McpOptionsHelper.kt` | enabled (Boolean, default true), port (Number, default 9852), bearer token (Password, empty = none) |
| Server lifecycle | `McpServerRunner.kt` | Ktor `embeddedServer(CIO, host = "127.0.0.1")`, bearer check, `applyOptions()`, JVM shutdown hook |
| MCP server | `McpServerBuilder.kt` | SDK `Server` (capabilities, instructions), registers tools and the `omf://guide` resource |
| Tool DSL | `McpToolSupport.kt` | `Server.modelTool(name, description, schema, write) { args -> JsonElement }`, schema builder, argument accessors, `McpModel` |
| Threading | `ModelThread.kt` | EDT dispatch and write serialization |
| Transactions | `McpSessionExecutor.kt` | session wrapper that reports errors to the caller |
| Serialization | `ElementJson.kt` | element → JSON (`summary`, `detail`, `page`) |
| Tools | `tools/*.kt` | spike tool set (section 6) |
| Actions | `actions/*.kt` | "Restart MCP Server" and "Stop MCP Server" in the `OMF ADVANCED` menu |

### Start trigger

`FeatureRegisterer.registerFeature()` calls `onRegistering()` **before** the feature's options are registered, so a
feature cannot read its own env options there on first registration. The server is therefore started from an
`OnMagicDrawStartHook` (fires once, after all features and options exist). The same `McpServerRunner.applyOptions()`
is called by the option listener (user pressed OK in the Options dialog), by the Restart action, and by
`onRegistering()` when the feature is re-enabled after startup. `onUnregistering()` stops the server. Because
`AOMFPlugin.close()` never unregisters features, a JVM shutdown hook also stops it on MagicDraw exit.

## 3. Stack decision record

| Decision | Chosen | Alternatives and why not |
|---|---|---|
| MCP SDK | **Kotlin MCP SDK** `io.modelcontextprotocol:kotlin-sdk-server:0.15.0` (built on kotlin-stdlib 2.4.0, Ktor 3.5.1) | **MCP Java SDK**: its servlet transport targets `jakarta.servlet`, while OMF bundles Jetty 9.4 (`javax.servlet`) for the legacy API server and the test framework; mixing would force a Jetty 11+ migration or a custom transport. **External stdio bridge** (Python/Node process calling the plugin over HTTP, the model of the community `cameo-mcp-bridge`): two codebases to keep in sync, and modern clients speak Streamable HTTP directly. |
| HTTP engine | **Ktor CIO** (pure Kotlin) | **Netty**: MagicDraw 2026x already ships Netty 4.1.123 in `lib/`; even with the plugin's `LocalFirst` classloader, avoiding a second Netty removes a whole class of conflicts. **Jetty 9.4**: no MCP transport for it. |
| Transport | **Streamable HTTP** (`mcpStreamableHttp(path = "/mcp")`, JSON responses, SSE for streams) | **SSE transport**: deprecated by the spec. **stdio**: would require launching MagicDraw per agent session. |
| Location | `omf-public-features` (Kotlin plugin added to the module) | A new `omf-mcp-server` module was considered to isolate Ktor from consumers of public-features; the user preferred keeping it next to the other public features. |
| JSON | `kotlinx.serialization.json` tree API (`buildJsonObject`), no compiler plugin | Jackson/Gson are on MagicDraw's classpath but the SDK already requires kotlinx; no `@Serializable` classes keeps the build simple. |

Build notes:
- Versions are centralised in `gradle.properties` (`mcpKotlinSdkVersion`, `ktorVersion`), used by
  `omf-public-features/build.gradle` (`implementation`) and `omf-example-plugin/build.gradle` (`pluginLibrary`).
- `omf-example-plugin/build.gradle` needed `evaluationDependsOn(':omf-public-features')`: the OMF gradle plugin
  resolves `pluginLibrary` while the example plugin is configured, which evaluated public-features *nested* inside that
  configuration and made the Kotlin plugin fail with "Gradle#projectsEvaluated(Action) cannot be executed in the
  current context".
- `kotlin-reflect` in the example plugin was bumped from 2.0.20 to `$kotlinVersion` (2.4.0) to match the stdlib.
- Two abandoned remote branches (`origin/feature/API-Through-OMF`, `origin/feature/API-OMF`) contain Javalin and Ktor
  2.3.8 REST proofs of concept for an "LLM API". They predate MCP, probably never compiled, and were not reused.

## 4. Security model

- The server binds to **127.0.0.1 only**. The SDK's DNS-rebinding protection stays enabled: `Host` and `Origin` must
  be localhost.
- An optional **bearer token** (Password env option, stored by MagicDraw) is checked on every request to `/mcp`.
  Empty token = local-development mode; the UI console says so at startup.
- No CORS headers are sent; browsers cannot call the server from a page.
- Every write is one MagicDraw session, so the user can undo agent edits with Edit > Undo.
- Password options are never returned by `get_env_options` and refused by `set_env_option`.

### Deferred: script-execution tool

A `run_script` tool (Groovy/Kotlin script/JShell executed inside the MagicDraw JVM) would cover the long tail of the
OpenAPI immediately, which is how `cameo-mcp-bridge` reaches 150+ capabilities. It is **deferred**: it is an unbounded
capability (filesystem, network, classloaders) and should ship only with (a) an explicit opt-in env option that is off
by default, (b) a mandatory bearer token, (c) a per-call confirmation dialog on the EDT showing the script, (d) an
audit log of executed scripts, and (e) ideally an allow-list of packages. Typed, schema-validated tools remain the
default way to add capabilities.

## 5. Threading and transaction model

- **EDT-everything (spike rule).** `ModelThread` runs every tool body on the Swing EDT with `invokeAndWait`, reads
  included. This is the simplest way to respect MagicDraw's threading expectations and it makes writes serial by
  construction (plus a `ReentrantLock` so two agents cannot interleave). Trade-off: a long `find_elements` on a large
  model freezes the UI for its duration, and a call cannot be cancelled when the client disconnects. Mitigations in
  the spike: result limits (50 default, 200 max), scoped searches, no recursive tree tool.
- **One session per write tool.** `McpSessionExecutor.inSession("MCP: <tool>")` creates the session, runs the body,
  closes it; on *any* throwable it cancels the session (rollback) and rethrows so the agent receives the error text.
  It refuses to start if another session is open.
- **Why not `OMFBarrierExecutor`.** `executeInSessionWithinBarrier` routes exceptions to `OMFErrorHandler` (a UI
  notification) and returns `null`; the remote caller would never see the failure. The executor above is a candidate
  for upstreaming into core as `OMFBarrierExecutor.executeInSessionOrThrow(...)`.
- **Listeners stay active** during agent edits (unlike the barrier's default), so `LockSafeFeature` and live actions
  react to agent changes exactly as to user changes.
- **Undo.** `undo` calls `UndoManager.undo(project)` outside any session; its description warns that the last session
  may be a user edit.

Future options: run reads off the EDT behind a read-only guard; report progress with MCP progress notifications for
long operations; per-call timeouts; MCP `tasks` for long-running work.

## 6. Implemented tools

Tool groups live in `tools/`: `ProjectTools`, `ElementReadTools`, `ElementEditTools`, `StereotypeTools`,
`RelationshipTools`, `DiagramTools`, `WorkbenchTools`, `OptionTools`. "Write" tools run in one undoable session.

| Tool | Write | Input | Notes |
|---|---|---|---|
| `get_status` | no | — | OpenAPI version, project open, name, `rootId`, open projects, server url |
| `open_project` | no (EDT) | `path` | local `.mdzip`/`.mdxml` via `ProjectDescriptorsFactory` + `ProjectsManager.loadProject`; returns `rootId` |
| `close_project` | no (EDT) | — | `ProjectsManager.closeProjectNoSave()`; description tells the agent to confirm with the user |
| `get_root` | no | — | summary of `project.primaryModel` |
| `get_element` | no | `id`, `includeAttributes?` | `ElementJson.detail`: summary + documentation (truncated 2000) + raw EMF attributes on demand |
| `get_children` | no | `id`, `offset?`, `limit?`, `metaclass?` | paged `ownedElement`, never recursive |
| `find_elements` | no | `name?`, `metaclass?`, `stereotype?`, `scopeId?`, `limit?` | `Finder.byTypeRecursively` / `Finder.byScope`; `ClassTypes.getClassTypeForShortNames` resolves the metaclass; `truncated` flag |
| `create_element` | yes | `type`, `ownerId`, `name?`, `stereotype?` | `SysMLFactory` for Block/InterfaceBlock/ConstraintBlock/Package/Class/PartProperty/ValueProperty/ProxyPort/Activity/Signal, otherwise `ElementsFactory.create<Type>Instance()` by reflection; `LockerManager.canEdit` on the owner |
| `update_element` | yes | `id`, `name?`, `documentation?` | `NamedElement.name`, `CoreHelper.setComment` |
| `move_element` | yes | `id`, `newOwnerId` | `Element.setOwner`, refuses cycles and reports when MagicDraw rejects the move |
| `clone_element` | yes | `id`, `ownerId?` | `CopyPasting.copyPasteElements` (MagicDraw copy/paste, references redirected among copies) |
| `delete_element` | yes | `id` | `SysMLFactory.removeElement` |
| `undo` / `redo` | no | — | `UndoManager.undo/redo(project)`; `redo` fails when the command history has nothing to redo |
| `list_profiles` | no | — | `StereotypesHelper.getAllProfiles` with stereotype counts |
| `list_stereotypes` | no | `profile?`, `name?`, `limit?` | `getAllStereotypes` → name, profile, abstract, base metaclasses (`getBaseClasses`), tag definitions (own + inherited `ownedAttribute`, `base_*` excluded) |
| `apply_stereotype` | yes | `id`, `stereotype`, `profile?` | `canApplyStereotype` check, then `addStereotype`; name clashes resolved by `profile`, SysML preferred |
| `remove_stereotype` | yes | `id`, `stereotype` | `removeStereotype` of an applied stereotype |
| `get_tag_values` | no | `id`, `stereotype?` | `TagsHelper.getStereotypePropertyValue` per tag; elements as `{id, name}`, literals as names |
| `set_tag_value` | yes | `id`, `stereotype`, `tag`, `value` | value coerced from the tag type (Boolean/Integer/Real/String, enumeration literal by name, element by id; array for multi-valued; `null` clears); `TagsHelper.setStereotypePropertyValue` |
| `get_relationships` | no | `id`, `direction?`, `limit?` | `get_directedRelationshipOfSource/Target`, `get_relationshipOfRelatedElement`; each item = summary + `source[]` + `target[]` |
| `create_relationship` | yes | `type`, `sourceId`, `targetId`, `ownerId?`, `name?`, `stereotype?` | Dependency/Abstraction/Realization/Usage via `ElementsFactory` (client/supplier), Generalization (specific/general, owned by the specific), SysML Satisfy/Verify/Refine/Trace/DeriveReqt/Copy/Allocate = Abstraction + stereotype |
| `list_diagrams` | no | `scopeId?`, `type?`, `limit?` | `project.diagrams` filtered by owner chain and diagram type substring |
| `get_diagram` | no | `id`, `limit?` | `ensureLoaded`, recursive walk of `presentationElements` → `{elementId, kind: shape/path, parentElementId}` |
| `open_diagram` | no | `id` | `DiagramPresentationElement.open()` |
| `create_diagram` | yes | `type`, `ownerId`, `name?` | `ModelElementsManager.createDiagram(type, namespace)`; type validated with `Application.getDiagramDescriptor` |
| `add_to_diagram` | yes | `diagramId`, `elementIds[]`, `layout?` | `PresentationElementsManager.createShapeElement` (skips already displayed), `createPathElement` for relationships whose ends are displayed, optional `LayoutManager.applyQuickLayout` |
| `export_diagram_image` | no | `id`, `maxWidth?` | `ImageExporter.export(diagram, PNG, tempFile)`, downscaled with Java2D, returned as MCP `ImageContent` + a JSON text block with the dimensions |
| `save_project` | no (EDT) | — | `ProjectsManager.saveProject(ProjectDescriptorsFactory.getDescriptorForProject(project), true)`; refuses TWC projects and never-saved projects |
| `switch_active_project` | no (EDT) | `name` | `ProjectsManager.setActiveProject` |
| `get_selection` | no | — | containment tree `selectedNodes` → `userObject`, active diagram `selected` symbols |
| `select_in_tree` / `open_specification` | no | `id` | `OMFUtils.selectElementInContainmentTree` / `openSpecification` |
| `get_env_options` | no | `group?` | plugin env option group → name, group, type, value (passwords masked) |
| `set_env_option` | no | `name`, `value` | coerced by property type; passwords refused; MCP server options apply on restart |
| `list_omf_features` | no | — | features with registration state and item counts |

Server `instructions` and the `omf://guide` resource explain ids, paging, the Block = Class + «Block» convention and
the undo caveat. Tool descriptions are the agent's instructions: keep them precise when adding tools.

## 7. Element identity and serialization

- `id` = `Element.getID()`; resolved with `project.getElementByID(id)`. It is the only handle an agent should keep.
- `summary`: `id`, `name`, `metaclass` (`classType.simpleName`), `humanType`, `qualifiedName`, `ownerId`,
  `stereotypes` (names), `editable`, `ownedCount`.
- `detail`: summary + `documentation` (+ `documentationTruncated`) + optional `attributes` (EMF `eAllStructuralFeatures`,
  non-derived attributes and single-valued references as `{id, name}`; multi-valued references are left to dedicated
  tools so payloads stay bounded).
- Paging envelope: `{items, total, offset, limit, nextOffset|null}`.

## 8. Pagination and token budget

Defaults 50, hard maximum 200 items per call. Documentation truncated at 2000 characters (a `full` flag can be added
later). No recursive containment tool: agents walk the tree page by page, which also bounds EDT time. Any future image
tool (diagram export) must downscale and cap size: large base64 images blow client token limits (lesson from
`cameo-mcp-bridge`).

## 9. Tool catalogue for later iterations

Grouped by area; "W" marks write tools. Key OMF/MagicDraw APIs are given to speed up implementation.

**Project and session**
- `open_twc_project` — TWC opening exists in `apiserver/OMFProjectManager`.

**Elements**
- `create_elements_batch(json)` (W) — package/blocks/parts/values from one JSON document, precedent `sysml_gpt_explo/actions/ImportFromGPT.java`.
- `get_element_full(id)` — all references including multi-valued ones, paged.
- `clone_element` currently uses plain copy/paste; `CloneManager` (`omf_core_framework/utils/clone`) could provide the
  part/port-aware deep clone (connectors, nested ports) as an option.

**Relationships**
- `create_relationship` for Association (two member ends) and Connector (`SysMLFactory.createConnectorBetweenPorts`,
  needs nested-end property paths); InformationFlow.

**Diagrams**
- `layout_diagram(id)` (W) on an existing diagram, `remove_from_diagram`, symbol positions in `get_diagram`
  (`PresentationElement.getBounds`), `export_diagram_image` as SVG text for agents that cannot read images.

**Options, features, actions**
- `get_project_options` / `set_project_option` — `OptionsHelper.getProjectOptionByCategoryName`.
- `set_feature_enabled(name, enabled)` — `FeatureActivationFromOptionFeature.setFeatureActivation`.
- `list_actions`, `run_action(category, name, elementIds)` (W) — `plugin.getUiActionFeatureItemRegisterer().getRegisteredFeatureItems()`, `UIAction.checkAvailability` / `executeBrowserAction` (already wrapped in a session barrier; errors would need the same rethrow treatment as `McpSessionExecutor`).

**Validation and change reporting**
- `run_validation(suite)`, `list_validation_results` — MagicDraw validation API.
- `get_changes_since(marker)` — `EventAnalyzer.analyzeSessionBatch` on `TransactionCommitListener` events (created/updated/deleted maps); `OMFModelComparator.compareElements` for element-to-element diffs.

**Teamwork Cloud**
- `lock_elements` / `unlock_elements` (W), `commit(message)` (W), `get_lock_status(id)` — `LockerManager`, `ILockProjectService`.

**Script execution** — deferred, see section 4.

## 10. Testing strategy

Spike verification done on 2026-10-22 against MCSE 2026x with `Sandbox project.mdzip` (curl JSON-RPC, no project
and then with the project open): `initialize` / `tools/list` / `resources/read`, every tool above including the
reflection path of `create_element` (`Comment`), stereotype application (`Requirement`), `includeAttributes`,
`delete_element` followed by `undo` restoring the element, and the error paths (unknown id, unknown type, unknown
stereotype which rolls the created element back, bad option value, missing filters). Not yet verified: option change
through the Options dialog, restart on a busy port, Teamwork Cloud projects.

- Compile: `./gradlew :omf-public-features:compileKotlin`.
- Manual: `./gradlew runPlugin`, check the UI console for `[MCP] server listening on http://127.0.0.1:9852/mcp`,
  then the JSON-RPC sequence below or `claude mcp add --transport http magicdraw http://127.0.0.1:9852/mcp`.
- Functional: `LocalMcpBatch` (`omf-example-plugin/src/test/.../suites/batches/LocalMcpBatch.kt`, first batch in
  `OMFExampleTestPlugin.TEST_BATCHES`) runs three cases from `suites/testcases/mcp/` over HTTP with a JDK
  `HttpClient` (`McpTestClient`), headless via `./gradlew runTestsNoLog`:
  - `T1_McpHandshakeAndRead`: initialize, tools/list, get_status/get_root/get_children/find_elements, error on bad id;
  - `T2_McpEditModel`: create package/block/stereotyped class, update, get_element with attributes, rollback of a
    failed creation, delete; each step checked against the live model;
  - `T3_McpBearerToken`: server restarted with a token; anonymous and wrong-token requests get 401, the right token
    passes, a session obtained with the token is still rejected without it; token removed afterwards;
  - `T4_McpStereotypesRelationshipsDiagrams`: profiles/stereotypes listing, Requirement `Id` tag set and read back,
    apply/remove stereotype (and refusal of Block on a Package), Satisfy and Generalization creation with
    `get_relationships` in both directions, diagram creation, `add_to_diagram` (shapes + path, skip on second add),
    `get_diagram`, PNG export (signature and width checked), move (with cycle refusal), clone, undo/redo of the clone.
  The tests extend `AMcpTestCase`, which overrides `test()` to run outside the framework's automatic session (a write
  tool refuses to run when a session is already open) and starts the server itself if the MagicDraw startup hook did
  not fire in command-line mode.

```bash
# 1. initialize (read the Mcp-Session-Id response header)
curl -i -X POST http://127.0.0.1:9852/mcp -H "Content-Type: application/json" \
  -H "Accept: application/json, text/event-stream" \
  -d '{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-06-18","capabilities":{},"clientInfo":{"name":"curl","version":"0.0"}}}'
# 2. initialized notification
curl -i -X POST http://127.0.0.1:9852/mcp -H "Content-Type: application/json" -H "Accept: application/json, text/event-stream" \
  -H "MCP-Protocol-Version: 2025-06-18" -H "Mcp-Session-Id: <id>" -d '{"jsonrpc":"2.0","method":"notifications/initialized"}'
# 3. tools/list and a call
curl -X POST http://127.0.0.1:9852/mcp -H "Content-Type: application/json" -H "Accept: application/json, text/event-stream" \
  -H "MCP-Protocol-Version: 2025-06-18" -H "Mcp-Session-Id: <id>" -d '{"jsonrpc":"2.0","id":2,"method":"tools/list"}'
curl -X POST http://127.0.0.1:9852/mcp -H "Content-Type: application/json" -H "Accept: application/json, text/event-stream" \
  -H "MCP-Protocol-Version: 2025-06-18" -H "Mcp-Session-Id: <id>" -d '{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"get_status","arguments":{}}}'
```
Add `-H "Authorization: Bearer <token>"` when a token is configured.

## 11. Open questions and risks

- **Kotlin SDK 0.x API churn**: SDK types are confined to `McpServerBuilder.kt` and `McpToolSupport.kt`. Pin the
  version in `gradle.properties` and re-check `Server`, `addTool`, `mcpStreamableHttp` signatures on upgrade.
- **EDT blocking** for long calls; no cancellation on client disconnect (section 5).
- **Classloader**: plugin descriptor is `ownClassloader="true" class-lookup="LocalFirst"`, so plugin jars win. CIO
  avoids Netty. `kotlin-logging` needs `slf4j-api`; without a binding it logs one NOP warning. The runner sets the
  thread context classloader to the plugin classloader around `start()`, but Ktor worker threads created earlier by
  another plugin would inherit a different one; watch for `ServiceLoader` issues in the MagicDraw log.
- **CIO bind failures**: a port already in use may surface asynchronously rather than from `start()`; the UI console
  message is then misleading. Verify and, if needed, probe the port with a `ServerSocket` before starting.
- **Port reuse on restart** (TIME_WAIT): if "Restart MCP Server" fails right after a stop, add a short retry.
- **Streamable HTTP sessions** are kept in memory by the SDK; a client that disappears leaves a session until the
  server restarts. The SDK supports session limits/timeouts in newer versions; revisit on upgrade.
- **Metaclass resolution** relies on `ClassTypes.getClassTypeForShortNames`; `create_element` falls back to
  `ElementsFactory.create<Type>Instance()` reflection. Both need a quick check against 2026x naming (e.g. `Class`
  vs `Classifier`, `Requirement` is a stereotype not a metaclass).
- **Headless tests**: confirm `OnMagicDrawStartHook` and `invokeAndWait` behave in `runTests` TESTER mode.
- **`set_env_option` and listeners**: setting a property value from code does not fire the Options dialog listeners;
  features that react to option changes only through listeners will not notice.
- **`OpenProjectOnStartFeature.kt`** in public-features is now compiled for the first time (the module had no Kotlin
  plugin before). It is not registered anywhere, so runtime behaviour is unchanged.

## 12. References

- MCP specification (Streamable HTTP transport): https://modelcontextprotocol.io/specification/2025-06-18/basic/transports
- Kotlin MCP SDK: https://github.com/modelcontextprotocol/kotlin-sdk — docs https://kotlin.sdk.modelcontextprotocol.io
- Java MCP SDK (for comparison): https://github.com/modelcontextprotocol/java-sdk
- Community prior art: https://github.com/ajhcs/cameo-mcp-bridge (MIT; Java plugin + Python stdio proxy, ~150 tools)
- MagicDraw 2026x OpenAPI documentation: https://docs.nomagic.com/DEVG/2026x
- OMF: [ARCHITECTURE.md](../../../../../../../../../ARCHITECTURE.md) §5–6 (barrier, sessions, rollback), [PLUGIN_DEVELOPER_GUIDE.md](../../../../../../../../../PLUGIN_DEVELOPER_GUIDE.md) (features, hooks, options)
