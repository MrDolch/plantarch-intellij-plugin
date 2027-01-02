<!-- Keep a Changelog guide -> https://keepachangelog.com -->

# plantarch-intellij-plugin Changelog

## [Unreleased]

### Added

* Dockable *PlantArch* side-menu tool window: offers start actions for Level-0 diagrams and (when a class editor is active) Level-3 diagrams, and hosts the active diagram's options, marker classes, styles, title and caption.
* Global defaults for diagram settings with automatic per-diagram local overrides; reset buttons restore the global value and are enabled only while an override exists.
* Context-menu dropdown in the diagram toolbar, and editor-scoped Undo/Redo shortcuts (`Ctrl+Z` / `Ctrl+Shift+Z` / `Ctrl+Y`, `Cmd` on macOS).
* Left-click drill-down from mapped Level-0 diagram elements to a Level-3 diagram (the context-menu entry remains).
* Hover tooltips and cursor feedback on diagram elements explaining click and Shift-click actions.
* Concept documentation under `docs/`: the Level-0 view (system boundary and abstraction levels), the Level-0 collector pattern with shared cache, and AI-assisted architecture review of diagrams.

### Improved

* Diagram interactions re-render immediately without recompiling; side-menu option changes trigger a full refresh (compile, cache rebuild, analyze and render). The automatic-render checkbox was removed.
* Level-0 and Level-3 option panels no longer show separate "use global" checkboxes: editing a value automatically creates a local override, and only the reset button remains.
* Translations completed for all 22 locale bundles, including the new side-menu and settings strings, and validated across all locales for matching keys, non-blank values and placeholders.
* Architecture documentation (arc42), roadmap and generated architecture diagrams updated for the side menu, global settings, local undo/redo and refresh behavior.

### Fixed

* The PlantArch editor remains available while the IDE is still indexing at startup.

## [0.3.3] - 2027-01-01

### Added

* Level-0 collector *main-method*: classes with a `public static void main(String[])` entry point are shown as provided interfaces. Existing diagrams enable the new collector when re-rendered.
* Level-0 collector *plugin-extensions*: the actions and extension points declared in the project's `plugin.xml` are shown as provided interfaces.
* Right-click drill-down to Level-3: right-clicking an interface in the Level-0 diagram offers a menu item that creates and opens a new Level-3 class diagram for that class.

### Improved

* Level-0 diagrams exclude test-scenario dependencies — Gradle test configurations, compiled test classes, and Spring test profiles — so they show the production system boundary only.
* Level-0 diagrams use a deterministic left-to-right layout.

### Fixed

* DatabaseCollector no longer reports its own JDBC URL pattern as a discovered database.
* When Level-3 compilation fails, focus stays in the diagram editor instead of jumping to the class with the error.

## [0.3.1] - 2026-12-30

### Added

* Level-0 diagram view: *Render Level-0 Diagram* creates a `.plantarch` diagram showing the system boundary and external systems. Extensible collectors detect Gradle/Maven dependencies, REST API clients, databases, message queues, classes and services (e.g. `@Service`); collectors can be configured in the Level-0 options panel or via an optional `plantarch-level0.yml`.
* Full UI localization for 22 languages, including German.
* Shift-click a class to focus only that class; a normal click toggles its focus while ensuring at least one class remains focused.

### Improved

* Faster classpath analysis through a cached container index and parallel scanning.

### Fixed

* Focusing a class without outgoing dependencies no longer produces an empty diagram.
* Inheritance (`extends`) and interface implementation (`implements`) arrows now use the correct UML notation (solid vs. dashed).
* *Jump to Source* now works with IntelliJ 2025.1+ read-action enforcement.
* Compilation failures are reported as a notification without interrupting diagram rendering.

## [0.3.0] - 2026-12-26

### Added

* When the project fails to compile, the diagram shows the compiler errors as a note (between title and caption) instead of an empty diagram.
* Class member lists now use UML notation: visibility markers (`+` public, `-` private, `#` protected, `~` package), `{static}` (rendered underlined) and `{abstract}` (rendered italic); non-public members are included; constructors are displayed as the class name instead of `<init>`.
* Undo/Redo for diagram interactions: the diagram editor keeps a state history (last 50 steps) — the previous or next state can be restored via the toolbar buttons or the diagram's right-click menu.
* Classes are now emitted with stable md5 entity IDs in every display mode (`"SimpleName" as <md5>`), as `ShowPackages.NONE` already did — FLAT and NESTED additionally group them into manual package clusters named after the full package path (FLAT uses `set namespaceSeparator ::`, NESTED uses `!pragma useIntermediatePackages false`). This makes `data-entity` unique in all modes and unifies click handling.

### Fixed

* Method calls hidden in lambdas or method references are now recognized under their real name (e.g. `ping`) instead of the SAM method name (`accept`): InvokeDynamic handle edges are named after the handle itself, and noise edges to bootstrap methods (`LambdaMetafactory`) are no longer emitted.
* Clicking a class (or using its context menu) now selects exactly that class even when several classes share the same simple name (e.g. a class and an interface in different packages) — in all display modes via the unique md5 entity ID (the declaration line in the diagram source remains as a fallback for diagrams generated before this change). Previously all classes with the same simple name were toggled, and *Focus Class* never matched (it received the simple name while analysis matches full names).

## [0.2.4] - 2025-09-21

### Added

* You can now toggle which dependency arrows are shown (inheritance, calls, fields, etc.).
* Context menu offers *Unhide Class* and *Visible Arrows* options.

### Improved

* Adding classes is easier with a project-wide class chooser.
* Marker classes can be edited directly in the options panel and update live.
* Package/method display menus now use clear radio-button selections.
* If no class is selected in the editor, you can still start a new diagram by choosing a class from the project.

### Fixed

* Diagrams are cleaner – unnecessary edges from local variables/generic signatures are no longer shown.

## [0.2.3] - 2025-09-20

### Added

* **Marker patterns** (`exact classname`, `Prefix*`, `*Suffix`) with inferred stereotypes in PlantUML.
* **Jar promotion**: auto-include JARs that contain any `classesToAnalyze`.
* **Jump to Project view** for libraries; **Clear Cache** button.
* PlantUML render **error notification**.

### Changed

* **UI rework**: removed ClassTreePanel; interact directly on the diagram (context menus for Show Packages/Methods, Show/Unhide Libraries, Add Class, Focus/Hide/Make Marker).
* **PlantUML generation**: `toPlantUml(deps, params, promotedJarNames)`; smarter container filtering and marker stereotypes from patterns.
* **State/params**: lists → **sets** (`classesToAnalyze`, `classesToHide`, `librariesToHide`, `markerClasses`); new `classesInDiagram`, `librariesDiscovered`. UI labels: *Caption*, *Styles*.

### Removed

* ClassTreePanel and related editor-selection wiring/tests.

### Fixed

* Cleaner edge filtering; safer library handling (no UNKNOWN/unwanted JARs).

### Dev notes

* Update tests to use sets and new `toPlantUml(..., ..., emptySet())`.
* `markerClasses` now `MarkerClasses(setOf(...))`.


## [0.2.2] - 2025-09-18

- Added right-click menus for title, caption, classes, and libraries.
- New toolbar with *Compile*, *Render*, *Auto Render*, and **Show Libraries** option.
- Side menu can now be toggled.
- Improved scrolling and interaction in the diagram view.


## [0.2.1] - 2025-09-15

### Main Changes

- Various bug fixes improving overall stability.
- General code cleanup and refactoring for better maintainability.

### New Features

- Added new context menus for easier and more intuitive usage.
- Introduced "Jump to Source" action, allowing direct navigation from the diagram to the corresponding class in the editor (only for classes inside the source path).
- Enhanced diagram interaction: different context menus depending on whether you click class names or other elements.

## [0.2.0] - 2025-09-14

### Main Changes

- The Class Analyzer has been refactored to improve accuracy and maintainability.
- UML generation has been revised to produce clearer and more consistent diagrams.
- Overall performance has been significantly improved, resulting in faster processing.
- Extensive configuration options have been added to support a wide range of usage scenarios.

### New Features

- Marker classes have been introduced to provide a flexible way of tagging and categorizing elements.
- Stylesheets for markers allow customized visual representations within the generated diagrams.
- A global configuration has been added to centralize and simplify the management of settings across projects.

## [0.1.7] - 2025-07-21

- Render PNGs ourselves
- Remove dependency to PlantUml Plugin

## [0.1.6] - 2025-07-20

- Show Options panel on each diagram
- Remove global Options panel

## [0.1.5] - 2025-06-27

- Fix temp-path-problem on Windows

## [0.1.4] - 2025-06-26

- Switch for show method names
- Switch for show packages
- Show inheritance in context classes too

## [0.1.3] - 2025-06-23

- Fix NPE on analyzing

## [0.1.2] - 2025-06-23

- Enable on Kotlin-Projects
- Enable on Gradle-Projects
- Fix panel init
- Fix too long path
- Fix plugin link

## [0.1.1] - 2025-06-19

- Fix Exceptions on first run
- Add ProgressIndicator
- Replace Lists by Table
- Fix preselection of containers
- Set up workflows

## [0.0.1] - 2025-06-04

- Release of POC

### Added

- Initial scaffold created
  from [IntelliJ Platform Plugin Template](https://github.com/JetBrains/intellij-platform-plugin-template)
