# Review: Quentin's 2026x commits (MCP server and others)

> **Temporary file.** Delete it once every point below is settled. Branch: `quentin-mcp-server-review`.

Reviewed 2026-12-14, after merging GitHub `0-DEV-2026` into the Bitbucket line (merge `840c3707`). Scope: the five
commits by Quentin dated 2026-10-21:

| Commit | Subject |
|---|---|
| `9b05a171` | core: add the simulation signal engine feature |
| `dccd85f4` | core: add the MCP server feature and diagram presentation helpers |
| `7bb4cc49` | core: fix undo/redo, TWC access and listener null-safety for 2026x |
| `7caeae85` | public-features: add merge element, reverse item flows, copy id and display features |
| `d60c128b` | gradle-plugin: detect a complete MagicDraw install and generate Resource Manager descriptors |

**Verified:** the merge conflict in `OmfGradlePlugin.groovy` was resolved by keeping both sides (`mdVersion` token and
lazy `resolvedArtifacts`); `omf-gradle-plugin` compiles. **Not verified:** core and public features were not compiled
or run after the merge (no MagicDraw install in this worktree), and the commits add no tests.

## What the commits bring

1. **MCP server in the core** (`feature/mcp/`, ~3,000 lines): hand-written JSON-RPC (MCP Streamable HTTP) and REST
   server on `127.0.0.1:9851` (JDK `HttpServer`, no new dependency). Tool categories: `factory`, `layout`, `action`,
   `undo`, `redo`, `simulation`, `color`, `project` (open / close / save…), `model` (set / remove…), `create`,
   `diagram` (list / create / open / present), `browser` (select / selection). Plus `DiagramPresenter`,
   `SysMLDiagramFactory` and new `SysMLFactory` methods.
2. **Simulation signal engines**: a new registrable item. Features override `initSimulationSignalEngines()`
   (default: empty) to react to Cameo simulation signals; block state monitoring and activity action traces.
3. **Core fixes for 2026x**: `UndoManager.deactivateFirstRedo` works again (was a no-op TODO); `TwcAccessor`
   open-branch / create-branch / create-project implemented (threw "needs migration"); the transaction listeners
   no longer NPE when no project is open.
4. **Public features**: merge ports / parts / blocks / interface blocks, reverse item flows, copy element ID + save
   locally, enhanced display of inner layers.
5. **Gradle plugin**: skip the MagicDraw install only when it is complete (`bin/vm.options` and
   `data/application.conf`), absolute `vm.options` path, lazy package artifacts, 2026x Refresh1 archives
   (MSOSA / CSM), Resource Manager descriptor helpers.

## Risks

### 1. Every OMF plugin opens an unauthenticated server that any web page can drive — blocker

- `plugin/AOMFPlugin.java:275` adds `DefaultMCPFeature` to **every** OMF plugin, unless it declares one itself. Any
  plugin built on this OMF (Stellantis, the template, client plugins) starts the server at MagicDraw start, with no
  opt-in.
- `feature/mcp/MCPHttpServer.kt`: no authentication, no `Origin` check, no `Content-Type` check, and `applyCors`
  (line 546) sends `Access-Control-Allow-Origin: *` and `Access-Control-Allow-Private-Network: true`.
- Binding to `127.0.0.1` does not protect against the browser: any web page the user opens can `POST` to
  `http://127.0.0.1:9851/mcp/...` (a `text/plain` POST needs no preflight; with `*` it can also read the reply).
  DNS rebinding works too, since the `Host` header is not checked.
- What such a request can do: `model/remove`, `model/set`, `project/open|close|save`, `simulation/run`, and
  `action/<name>`, which runs **any** `@MDAction` of the plugin (`MCPToolInvoker.invokeAction`, line 206). In the
  Stellantis plugin that includes actions calling the client's TRM server with the user's credentials.

**Proposed fix:** opt-in (an environment option, off by default, or only in developer mode), a bearer token
generated per session and shown or written for the client, reject any request carrying an `Origin` header (or allow
an explicit list), check `Host`, and drop the CORS headers. Feature branch `feature/mcp-server` already has a
bearer-token implementation.

### 2. Two competing MCP servers — decide before merging either further

`feature/mcp-server` (Hugo, October 2026) is a separate implementation: Kotlin MCP SDK + Ktor in
`omf-public-features`, bearer token, functional tests (`LocalMcpBatch`). Quentin's is hand-written in
`omf-core-framework`. Both use port **9851** and both have a `McpSessionExecutor`. Shipped together, one fails to bind
(`MCPHttpServer` logs "already listening, skip bind" and carries on). Pick one design (or merge the tool catalogue of
one into the transport of the other) before any further merge.

### 3. Copyright headers changed from Samares-Engineering to an individual

Three existing core files (`AFeature.java`, `OMFFeature.java`, `AOMFPlugin.java`) had `Copyright (c) 2022-2023
Samares-Engineering` replaced with `Copyright (c) 2022-2026 Quentin Cespédès`; about 29 new files carry the
individual name. To settle between the authors and the company before the next public release.

### 4. Behaviour changes for existing plugins

- `UndoManager.deactivateFirstRedo` (line 192) now really empties the redo stack, through
  `com.dassault_systemes.modeler.foundation.editing.MacroCommand` (not a documented Open API class).
- `TwcAccessor.createBranch` deletes an existing branch of the same name before recreating it (line 126).
- `omf-public-features` now applies the Kotlin plugin and exposes `omf-core-framework` and `kotlin-stdlib-jdk8` as
  `api` (was `compileOnly`): check that plugin zips do not end up with a second copy of the core or the stdlib.
- `omf-magicdraw-dependencies` drops its `java { toolchain }` block and adds the SysML plugin jars to `api`.

### 5. Smaller points

- **Tests**: none for the MCP server, the simulation engines or the merge features.
- **Sessions**: model writes go through `SessionManager.callInsideSession` (`McpSessionExecutor`). To verify: that a
  failing tool cancels the session rather than committing partial edits. Exceptions on the EDT are caught by
  `onMagicDrawThread`, so the "uncaught exception commits the session" trap does not apply.
- **Several OMF plugins in one MagicDraw**: only the first one's server binds; the tools of the others are never
  served, silently.
- **Size**: `MCPToolInvoker.kt` is 1,509 lines of reflection-based dispatch (`factory`, `layout` expose every public
  method found): hard to review, and the catalogue changes whenever a factory changes.

## Proposed order

1. Agree with Quentin on risk 2 (which implementation) and risk 3 (headers).
2. Fix risk 1 in whichever implementation is kept, before any plugin ships on this OMF version.
3. Compile and run `runTests` with a MagicDraw install; add functional tests for the kept server.
4. Delete this file.
