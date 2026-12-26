# plantarch-intellij-plugin

![Build](https://github.com/MrDolch/plantarch-intellij-plugin/workflows/Build/badge.svg)
[![Version](https://img.shields.io/jetbrains/plugin/v/27601.svg)](https://plugins.jetbrains.com/plugin/27601)
[![Downloads](https://img.shields.io/jetbrains/plugin/d/27601.svg)](https://plugins.jetbrains.com/plugin/27601)

![Example PlantArch diagram](docs/images/action-start-new-diagram-libraries.svg)

<!-- Plugin description -->
PlantArch brings clear, interactive PlantUML architecture diagrams to IntelliJ IDEA.

It analyzes the compiled bytecode of your Java project with ASM — no source parsing, no external tools — and renders a live class-dependency diagram right inside the IDE.

Key features:
<ul>
  <li>Instant architecture overview: focus any class and see how it connects to the rest of the project</li>
  <li>Interactive diagrams: focus, hide, and reveal classes and libraries via context menus</li>
  <li>Filter dependency types (inheritance, calls, fields, annotations) and toggle package/method detail</li>
  <li>Marker patterns (`Prefix*`, `*Suffix`) auto-stereotype DTOs, repositories, and other convention-based classes</li>
  <li>Optionally include libraries and JARs in the diagram with a single toggle</li>
</ul>
<!-- Plugin description end -->

## Getting started

See the [Getting Started guide](docs/getting-started.md) for a walkthrough of creating and working with diagrams.

## Installation

- Using the IDE built-in plugin system:

  <kbd>Settings/Preferences</kbd> > <kbd>Plugins</kbd> > <kbd>Marketplace</kbd> > <kbd>Search for "
  plantarch-live-analyzer"</kbd> >
  <kbd>Install</kbd>

- Using JetBrains Marketplace:

  Go to [JetBrains Marketplace](https://plugins.jetbrains.com/plugin/27601) and install it by clicking the <kbd>Install
  to ...</kbd> button in case your IDE is running.

  You can also download the [latest release](https://plugins.jetbrains.com/plugin/27601/versions) from JetBrains
  Marketplace and install it manually using
  <kbd>Settings/Preferences</kbd> > <kbd>Plugins</kbd> > <kbd>⚙️</kbd> > <kbd>Install plugin from disk...</kbd>

- Manually:

  Download the [latest release](https://github.com/MrDolch/plantarch-intellij-plugin/releases/latest) and install it
  manually using
  <kbd>Settings/Preferences</kbd> > <kbd>Plugins</kbd> > <kbd>⚙️</kbd> > <kbd>Install plugin from disk...</kbd>

---
Plugin based on the [IntelliJ Platform Plugin Template][template].

[template]: https://github.com/JetBrains/intellij-platform-plugin-template

[docs:plugin-description]: https://plugins.jetbrains.com/docs/intellij/plugin-user-experience.html#plugin-description-and-presentation
