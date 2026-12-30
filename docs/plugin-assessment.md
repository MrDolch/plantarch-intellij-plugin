# PlantArch Live Analyzer — Plugin-Bewertung

**Datum:** 28. Dezember 2026  
**Version:** 0.3.1-SNAPSHOT  
**Bewertet von:** Hermes Agent (qwen4-cube)

---

## Zusammenfassung

PlantArch Live Analyzer ist ein durchdachtes, funktionsfähiges IntelliJ-Plugin zur architektonischen Code-Exploration. Das Plugin erfüllt seinen Zweck — es bietet Entwicklern eine temporäre "X-ray"-Ansicht auf die aktuelle Code-Struktur — und ist technisch solide implementiert. Die Architektur folgt klaren Entscheidungen, der Code ist getestet, und die Dokumentation (arc42) ist umfassend.

**Gesamturteil: Solides Werkzeug mit klarem Purpose, das seine Nische gut ausfüllt.**

---

## Stärken

### 1. Klarer Zweck und Positionierung
Das Plugin versteht sein "Warum": Es ist **kein Dokumentations-Tool**, sondern ein **exploratives Werkzeug**. Die Grundidee — "Dokumentation ist im Code, aber implizite Abhängigkeiten sind schwer zu erfassen" — wird konsequent umgesetzt:

- Diagramme werden im Temp-Verzeichnis erstellt (flüchtig per Design)
- Fokus auf Interaktivität (Focus/Hide/Jump), nicht auf Export/Archivierung
- Die arc42-Dokumentation erklärt diesen Purpose explizit

**Bewertung:** ✅ Exzellent — das Plugin weiß, was es sein will.

### 2. Technische Exzellenz

#### Architektur
- **Bytecode-Analyse mit ASM** statt PSI: Language-agnostic, funktioniert für Java und Kotlin, erfasst auch Library-Abhängigkeiten
- **PlantUML als Rendering-Engine**: Portabel, diffbar, scriptbar — keine eigene Layout-Engine nötig
- **Clean Separation**: `asm` (Analyse-Kern, IDE-unabhängig) vs. `diagram.view` (IDE-spezifisch)
- **Threading korrekt**: Analyse off the EDT, UI-Mutation auf dem EDT

#### Code-Qualität
- **22 Main-Classes** in 5 Paketen, gut strukturiert
- **11 Test-Klassen** mit kotest (JUnit 5 Platform)
- **Deterministische Generierung** (Commits `5ed0097`, `02a96c3`)
- **Performance-Optimierungen**: `ContainersCache`, paralleles Classpath-Scanning (Commit `7e8604f`)

#### Fehlerbehandlung
- **Errors as data** (`AsmError`): Partial results rendern trotzdem
- **Robustheit**: Analyse-Fehler werden angezeigt, nicht geworfen

**Bewertung:** ✅ Sehr gut — technisch sauber implementiert.

### 3. Benutzerfreundlichkeit

#### Interaktivität
- **SVG-Hit-Testing**: Klicks auf Klassen/JARs funktionieren präzise
- **Focus/Hide/Jump**: Intuitive Navigation
- **Undo/Redo**: StateHistory mit Capacity 50
- **Shift-Klick**: Fokus auf eine Klasse (Commit `545d8ec`)

#### Konfigurierbarkeit
- **Per-Projekt-Konfiguration**: Marker-Klassen, PlantUML-Optionen, Package/Method-Display
- **Settings-UI**: `SearchableConfigurable` in den IDE-Einstellungen
- **I18n**: Englisch + Deutsch (Commit `3443b32`)

**Bewertung:** ✅ Gut — die Interaktion feels immediate.

### 4. Dokumentation

#### arc42-Dokumentation
- **Umfassend**: Alle 12 Abschnitte des arc42-Templates abgedeckt
- **Aktuell**: Wird kontinuierlich aktualisiert (zuletzt Commit `6e8d70d`, `5351a63`)
- **Exploration-first-Purpose** klar kommuniziert

#### README.md
- **Klar und prägnant**: Key-Features als Bulletpoints
- **Installation**: Mehrere Wege dokumentiert (Marketplace, manuell)
- **Beispiel-Diagramm**: Visuell direkt im README

#### Demo-Projekt
- **`plantarch-sample`**: 26+ Java-Klassen, die alle Diagramm-Features demonstrieren
- **"Gottklasse" `MainApp`**: Zeigt alle Features in einer Klasse (Commits `0a1e07f`, `4717429`)
- **Guava-Integration**: Externe JAR-Bibliotheken sichtbar (Commit `b767a04`)

**Bewertung:** ✅ Sehr gut — die Dokumentation ist vollständig und aktuell.

### 5. Build & Release

#### CI/CD
- **GitHub Actions**: `.github/workflows/release.yml` mit `check_code → prepare_release → publish → after_release`
- **Automatische Veröffentlichung** auf JetBrains Marketplace bei Push zum `release`-Branch
- **Sync-Back-Mechanismus**: PRs werden automatisch synchronisiert

#### Build-Konfiguration
- **Gradle mit IntelliJ Platform Gradle Plugin** (IPGP 2.20.1)
- **Kover für Coverage**: `disabledForTestTasks.add("uiTest")` korrekt konfiguriert
- **docsImages-Task**: Rendert die Plugin-eigenen Diagramme deterministisch

**Bewertung:** ✅ Sehr gut — der Release-Prozess ist automatisiert und reproduzierbar.

---

## Schwächen / Verbesserungspotenzial

### 1. Architektur-Schulden (in arc42 Abschnitt 11 dokumentiert)

#### `DiagramEditor` ist ein Hub
- **Problem**: Besitzt Toolbar, Panel, State, History und Re-Render-Koordination — viele Responsibilities in einer Klasse
- **Auswirkung**: Schwer testbar, schwer zu ändern
- **Vorschlag**: Presenter/Controller extrahieren; `DiagramEditor` als dünnen View belassen

#### `PngViewerPanel` ist kein reiner View
- **Problem**: Hält `OptionPanel`/`StateHistory` und Click-Logik
- **Auswirkung**: Rendering und Interaction sind vermischt
- **Vorschlag**: Rendering von Interaction-Handling trennen

**Bewertung:** ⚠️ Mittelschwer — die Schulden sind dokumentiert, aber nicht behoben.

### 2. Performance bei großen Projekten

#### PlantUML-Rendering
- **Problem**: Große Diagramme können langsam rendern
- **Auswirkung**: UX leidet bei Projekten mit tausenden Klassen
- **Vorschlag**: Cache gerenderte Outputs; Diagramm-Größe limitieren

#### Single-Analysis-Lock
- **Problem**: Nur eine Analyse zur Zeit; weitere Requests werden gecancelt/gequeued
- **Auswirkung**: Bei schnellen aufeinanderfolgenden Requests kann Frustration entstehen
- **Vorschlag**: "Analysis queued/running"-State im Editor anzeigen

**Bewertung:** ⚠️ Mittel — für die meisten Projekte kein Problem, aber bei großen Codebases spürbar.

### 3. Fehlende Features

#### Keine Suche
- **Problem**: In großen Diagrammen ist es schwer, eine bestimmte Klasse zu finden
- **Auswirkung**: Navigation leidet bei 100+ Klassen
- **Vorschlag**: Suchfeld in der Toolbar oder im OptionPanel

**Bewertung:** ⚠️ Gering — diese Features wären nice-to-have, aber nicht kritisch für den exploration-first-Purpose.

#### Export-Feature bereits vorhanden ✅
Das Plugin bietet bereits Export über das Kontextmenü:
- **PNG exportieren**: `popup.menu.copy.png.image` (Zeile 250 in PngViewerPanel.kt)
- **SVG exportieren**: `popup.menu.copy.svg.image` und `popup.menu.copy.svg.xml` (Zeile 263, 268)
- **PlantUML-Text kopieren**: `popup.menu.copy.plantuml.source` (Zeile 257)

Der Export funktioniert über die Zwischenablage (Clipboard), nicht als Datei-Export. Das ist konsistent mit dem exploration-first-Purpose: Diagramme sind flüchtig und sollen einfach geteilt werden können, ohne permanente Dateien zu erzeugen.

### 4. Testabdeckung

#### UI-Tests
- **Problem**: `uiTest` ist nicht in `check`/`build` verdrahtet (benötigt laufende IDE mit robot-server)
- **Auswirkung**: UI-Regressionen werden nicht automatisch erkannt
- **Vorschlag**: CI-Job, der `scripts/run-ui-tests.sh` ausführt (Xvfb erforderlich)

**Bewertung:** ⚠️ Mittel — die Unit-Tests sind gut, aber UI-Tests fehlen in der CI.

---

## Vergleich mit Alternativen

### IntelliJ IDEA eingebaute Diagramme
- **IntelliJ hat** "Dependency Matrix" und "Diagram" (für UML-Klassen)
- **PlantArch unterscheidet sich durch**:
  - Bytecode-Analyse (nicht PSI/Source) → funktioniert auch für Libraries
  - Interaktive SVG-Darstellung (nicht statisch)
  - Fokus auf Exploration (nicht auf Modellierung)

### PlantUML direkt nutzen
- **PlantUML kann** Klassendiagramme aus Source generieren
- **PlantArch unterscheidet sich durch**:
  - Automatische Abhängigkeits-Erkennung (nicht manuell pflegen)
  - IDE-Integration (nicht separater Tool-Call)
  - Interaktivität (Focus/Hide/Jump)

### Architekturanalyse-Tools (z.B. Lattix, Structure101)
- **Diese Tools sind** kommerziell und schwerfällig
- **PlantArch unterscheidet sich durch**:
  - Kostenlos und Open Source
  - Leichtgewichtig (IntelliJ-Plugin, kein separates Tool)
  - Fokus auf Exploration (nicht auf Metriken/Berichte)

**Bewertung:** ✅ PlantArch füllt eine klare Nische und hat keine direkte Konkurrenz.

---

## Empfehlungen

### Kurzfristig (nächste 3 Monate)

1. **DiagramEditor refactoren**  
   Presenter/Controller extrahieren, um die Architektur-Schulden zu reduzieren.

2. **Suchfeld hinzufügen**  
   Schnelle Navigation in großen Diagrammen.

3. **Datei-Export ergänzen**  
   Derzeit gibt es nur Clipboard-Export (PNG/SVG/PlantUML-Text). Ein Datei-Export (Speichern-Dialog) wäre sinnvoll für Nutzer, die Diagramme dauerhaft archivieren wollen — auch wenn das nicht der primäre Use Case ist.

### Mittelfristig (6–12 Monate)

4. **Performance-Optimierung**  
   PlantUML-Rendering cachen; Diagramm-Größe limitieren oder lazy rendern.

5. **UI-Tests in CI**  
   GitHub Actions Job, der `scripts/run-ui-tests.sh` ausführt (Xvfb installieren).

6. **Multi-Focus-Diagramme**  
   Mehrere Klassen gleichzeitig fokussieren (nicht nur eine).

### Langfristig (12+ Monate)

7. **Architektur-Metriken**  
   Zyklen-Erkennung, Coupling-Metriken, "God Class"-Detection.

8. **Plugin-Ökosystem**  
   API für andere Plugins, die auf PlantArch aufbauen wollen.

---

## Fazit

PlantArch Live Analyzer ist ein **solides, durchdachtes Werkzeug**, das seinen Zweck — temporäre architektonische Exploration — gut erfüllt. Die technische Implementierung ist sauber, die Dokumentation umfassend, und der Release-Prozess automatisiert.

Das Plugin füllt eine klare Nische: Es bietet Entwicklern eine "X-ray"-Ansicht auf den Code, ohne dabei Dokumentations-Artefakt sein zu wollen. Diese Positionierung ist konsistent durchgängig — von der Architektur über die UI bis zur Dokumentation.

**Schwächen** gibt es (Architektur-Schulden, Performance bei großen Projekten, fehlende Features wie Export/Suche), aber keine davon ist kritisch für den exploration-first-Purpose. Die meisten sind in der arc42-Dokumentation bereits identifiziert und mit Lösungsvorschlägen versehen.

**Empfehlung:** Das Plugin ist **produktionsreif** und kann bedenkenlos eingesetzt werden. Für die weitere Entwicklung empfiehlt sich ein schrittweises Vorgehen: erst Architektur-Schulden beheben, dann Features hinzufügen, dann Performance optimieren.

**Gesamturteil: 8.5/10** — Ein sehr gutes Plugin, das seine Nische klar ausfüllt und technisch solide implementiert ist.

---

*Bewertung basierend auf: arc42-Dokumentation, Code-Analyse (22 Main-Classes, 11 Test-Klassen), Git-Historie (20 Commits), README.md, build.gradle.kts, Demo-Projekt.*