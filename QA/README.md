# QA

How to check OMF in a real MagicDraw, beyond the automated tests: the example plugin runs in a Linux
desktop container (the agent desktop), driven by screenshots and clicks, by a person in a browser or by
a coding agent.

| File | What it holds |
|---|---|
| `README.md` | Set-up, quick start, the framework scenarios, rules and traps |
| `scripts/qa` | Shell helper over `docker compose` + `mdctl` + `xdotool` (`QA/scripts/qa` with no argument lists its commands) |
| `../compose.yaml`, `../docker/` | The container: MagicDraw from `omf-example-plugin/build/install`, `mdctl` inside it |
| `../sandbox/` | Test projects, mounted read-only at `/wt/sandbox`: MagicDraw can never save them |

The MagicDraw-wide know-how (the container, `mdctl`, licences, hot reload, how to prove what an action did,
MagicDraw's own coordinates and UI traps) is in the `magicdraw-agent-desktop` skill of the
`omf-secret-skills` Claude Code plugin. This folder only holds what is specific to OMF.

## Set-up, once per machine

- Docker with Compose v2, and the Dassault licence files (`.LIC`, `DSLicSrv.txt`).
- A licence seed folder outside the repository, holding only the `FLOATING` options:
  `python3 docker/make-licence-seed.py <MagicDraw 2026x user folder> <seed folder>`.
- `.env` beside `compose.yaml` (copy `.env.example`): `MD_LICENSES`, `MD_SEED`, optionally `MD_JAVA_OPTS`.

## Quick start

```bash
./gradlew installTestPlugin          # MagicDraw + example plugin + test plugin in omf-example-plugin/build/install
mkdir -p build/md-session            # screenshots and md-run.log land here
QA/scripts/qa up                     # desktop + MagicDraw, first-start dialogs answered; prints the desktop URL
QA/scripts/qa open                   # sandbox/Sandbox project.mdzip, through File > Open
QA/scripts/qa shot <name>            # -> build/md-session/<name>.png
QA/scripts/qa down                   # stop MagicDraw, saving nothing; the licence is returned
```

`QA/scripts/qa down` before `./gradlew runTests` (the tests start their own MagicDraw and licence seat) and
when done. After a code change: `./gradlew installTestPlugin` with MagicDraw stopped, then `qa up` again
(`./gradlew classes` + `docker compose exec -u abc desktop mdctl reload` for a method body change).

## Framework scenarios

Each one checks, in the real UI, what an automated test in `FrameworkFixesBatch`
(`./gradlew runTestsNoLog -PtestBatches=FrameworkFixesBatch`) can only simulate. Last run: 2026-12-16, all
passed.

| Scenario | How | Expected |
|---|---|---|
| Notification raised before the main window exists | `.env`: `MD_JAVA_OPTS=-Domf.example.warnAtStartup=true`, `docker compose up -d --wait` to apply, then `qa up` | MagicDraw starts. `md-run.log` has `[OMF] (notification raised before the MagicDraw window exists…)`; the Notification Window (status bar icon, bottom right) lists the plugin's warning "Example plugin: warning raised during start-up…" |
| Project option listener registered at start-up | `qa up` (the options example registers a listener on *Example boolean (project)* before any project is open) | The plugin loads: OMF and OMFShowcase menus, no `Could not register Project option` in `md-run.log` |
| …hears its option in every project, and only it | Options > Project > Options Example - Project: tick *Example boolean*, change *Example integer*, OK. Repeat in a second project (File > New Project) | One `Example boolean (project) is now true in project <name>` per project (notification and `md-run.log`), naming the right project; nothing for the integer |
| `@MDAction(keyStroke = ["ctrl", "shift", "F11"])` | Select an element in the containment tree, press Ctrl+Shift+F11 | "Shortcut Action triggered" notification; the OMFShowcase menu shows Ctrl+Shift+F11 beside *Showcase: Keyboard Shortcut* |
| `StateAction` checkbox follows the selection | Create packages A and B under Model (Create Element > Package). Right-click A > OMFShowcase > *Showcase: Stateful Checkbox* to tick it. Right-click B > OMFShowcase, then A > OMFShowcase | B shows no tick, A shows its tick (each element's own state, not the last run's) |

## Rules

- Never save a sandbox project (they are mounted read-only; MagicDraw's save would fail). A project created
  with File > New Project lands in the container's `/config`, outside the repository.
- A refused licence stops the work: report it, never retry in a loop. Seats are shared with the team.

## Traps met with the example plugin

| Trap | What to do |
|---|---|
| First start: "The following plugins are incompatible: Development Tools 2024x Refresh2" | The devtools zip the example plugin installs is a 2024x build; `qa up` answers OK |
| Ctrl+N opens Create Diagram, not a new project | File > New Project (Ctrl+Shift+N) |
| The containment tree's context menu is taller than the room below a row near the top, so MagicDraw pushes it up | Its entries stay put whichever of those rows was right-clicked (OMFShowcase at y 741) |
| Right-clicking a row while another is selected | Selects the right-clicked row first: no need to left-click (which renames an already-selected row) |
