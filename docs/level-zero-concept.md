# Konzept: Level-0-Sicht (Architektur-Diagramm)

## Ziel

Level-0-Sicht zeigt die **Systemgrenze** und alle externen Systeme, mit denen das aktuelle System interagiert. Zusätzlich zeigt sie die **Schnittstellen**, die das "System under Development" (SuD) anbietet. Es ist die abstrakteste Darstellung — eine "Blackbox"-Ansicht ohne interne Details.

**Erweiterung:** Der Nutzer kann zwischen verschiedenen **Flughöhen** (Abstraktionsebenen) wechseln:
- **Level 0:** System-Grenze (externe Systeme + angebotene Schnittstellen)
- **Level 1:** Projektstruktur (Maven/Gradle-Module)
- **Level 2:** Package-Übersicht (Package-zu-Package-Abhängigkeiten)
- **Level 3:** Klassendiagramm (aktuelle Implementierung)

## Use Cases

1. **System-Landschaft verstehen:** Welche externen Systeme hängen vom aktuellen System ab?
2. **Onboarding:** Neue Entwickler:innen sollen schnell sehen, welche Schnittstellen existieren.
3. **Architektur-Reviews:** Ist die Systemgrenze sauber definiert? Gibt es unerwartete Abhängigkeiten?
4. **Dokumentation:** Level-0-Diagramm als Referenz für die System-Landschaft.
5. **Kontext wechseln:** Von grob nach fein navigieren — von der System-Landschaft bis zur Klassenebene.
6. **Schnittstellen-Katalog:** Welche APIs/Services bietet das SuD an? (z.B. REST-API, Message-Queue, Plugin-API)

## Datenquellen

### Flughöhen-Übersicht

| Ebene | Quelle | Extraktion | Anzeige |
|-------|--------|------------|---------|
| **Level 0** | Build-Dateien + Bytecode | Externe Dependencies, Imports | System-Grenze + externe Systeme |
| **Level 1** | Build-Dateien | Maven/Gradle-Module, Sub-Projekte | Projektstruktur (Modul-Diagramm) |
| **Level 2** | Bytecode (ASM) | Package-Struktur, Package-zu-Package-Abhängigkeiten | Package-Diagramm |
| **Level 3** | Bytecode (ASM) | Klassen, Vererbung, Interfaces | Klassendiagramm (implementiert) |

### 1. Build-Dateien (build.gradle.kts, pom.xml)

**Was wir extrahieren können:**
- **Dependencies:** Alle externen Libraries und Frameworks
- **Plugins:** IntelliJ-Plugin-Abhängigkeiten
- **Repositories:** Woher die Dependencies kommen
- **Angebotene Schnittstellen:** 
  - REST-APIs (z.B. Spring Boot `@RestController`)
  - Message-Queues (z.B. RabbitMQ, Kafka Producers)
  - Plugin-APIs (z.B. IntelliJ Extension Points)
  - Exportierte Services (z.B. `@Service`, `@Component`)

**Beispiel aus build.gradle.kts:**
```kotlin
dependencies {
  implementation("org.ow2.asm:asm:9.10.1")
  implementation("net.sourceforge.plantuml:plantuml:1.2026.10")
  intellijPlatform {
    bundledPlugins(providers.gradleProperty("platformBundledPlugins").map { it.split(',') })
  }
}
```

**Extraktion:**
- `implementation(...)` → externe Libraries
- `intellijPlatform { ... }` → IntelliJ-Plattform-Abhängigkeiten
- `bundledPlugins(...)` → IntelliJ-Bundled-Plugins

### 2. Bytecode-Analyse (ASM)

**Was wir extrahieren können:**
- **Imported classes:** Alle Klassen, die das System importiert
- **Package-Struktur:** Welche Pakete werden verwendet?
- **Externe JARs:** Welche JAR-Dateien sind im Classpath?
- **Angebotene Schnittstellen:**
  - Öffentliche Klassen/Interfaces (`public class`, `public interface`)
  - REST-Controller (`@RestController`, `@Controller`)
  - Service-Klassen (`@Service`, `@Component`)
  - Message-Queue-Producers (`@RabbitListener`, `@KafkaListener`)
  - Plugin-Extension-Points (IntelliJ: `com.intellij.extensions.*`)

**Beispiel:**
```java
import com.intellij.openapi.actionSystem.AnAction;
import org.ow2.asm.ClassReader;
```

**Extraktion:**
- Alle `import`-Anweisungen → externe Packages
- Klassifizierung: IntelliJ-Platform, Third-Party, JDK
- **Schnittstellen-Erkennung:** Annotations-basierte Analyse (`@RestController`, `@Service`, etc.)

### 3. Manuelle Konfiguration (optional)

**Was der Nutzer hinzufügen kann:**
- Externe Systeme (Datenbanken, APIs, Microservices)
- Systemgrenzen (z.B. "intern", "extern", "cloud")
- Beschreibungen für komplexe Abhängigkeiten
- **Angebotene Schnittstellen:** 
  - REST-APIs mit Endpunkten
  - Message-Queues mit Topics/Queues
  - Plugin-APIs mit Extension Points
  - Öffentliche Services

**Format:** YAML oder Properties-Datei
```yaml
externalSystems:
  - name: PostgreSQL
    type: database
    description: Hauptdatenbank
  - name: GitHub API
    type: external-api
    description: Versionskontrolle

providedInterfaces:
  - name: REST API
    type: rest-api
    endpoints:
      - /api/users
      - /api/projects
    description: HTTP-Schnittstelle für externe Clients
  - name: Message Queue
    type: message-queue
    topics:
      - user-events
      - project-updates
    description: Event-Bus für asynchrone Kommunikation
```

## Diagramm-Struktur

### Level 0: System-Grenze (Blackbox)

**PlantUML-Syntax:**

```plantuml
@startuml
!theme plain

' System-Grenze
rectangle "PlantArch Live Analyzer" as system #LightBlue {
}

' Externe Systeme (Abhängigkeiten)
database "PostgreSQL" as db #LightGreen
cloud "GitHub API" as github #LightYellow
package "IntelliJ Platform" as intellij #LightCoral
package "ASM Library" as asm #LightGray

' Angebotene Schnittstellen
interface "REST API" as restApi #LightPink
queue "Message Queue" as mq #LightSteelBlue
interface "Plugin API" as pluginApi #Wheat

' Abhängigkeiten (System → Externe Systeme)
system --> db : SQL
system --> github : REST API
system --> intellij : Plugin API
system --> asm : Bytecode-Analyse

' Schnittstellen (Externe Systeme → System)
restApi --> system : provides
mq --> system : provides
pluginApi --> system : provides

@enduml
```

**Element-Typen:**
1. **System (Blackbox):** Das aktuelle System als Rectangle
2. **Externe Systeme (Abhängigkeiten):**
   - `database` → Datenbanken
   - `cloud` → Cloud-Services
   - `package` → Libraries/Frameworks
   - `queue` → Message Queues
   - `actor` → Benutzer/Externe Akteure
3. **Angebotene Schnittstellen:**
   - `interface` → REST-APIs, Plugin-APIs
   - `queue` → Message-Queue-Producers
   - Pfeile zeigen vom Interface zum System ("provides")

### Level 1: Projektstruktur (Module)

**PlantUML-Syntax:**

```plantuml
@startuml
!theme plain

' Parent-Projekt
rectangle "my-project" as parent #LightBlue {
  
  ' Module
  rectangle "module-a" as modA #LightGreen {
  }
  
  rectangle "module-b" as modB #LightYellow {
  }
  
  rectangle "module-c" as modC #LightCoral {
  }
}

' Abhängigkeiten zwischen Modulen
modA --> modB : uses
modB --> modC : depends on
parent --> modA : contains
parent --> modB : contains
parent --> modC : contains

@enduml
```

**Element-Typen:**
1. **Parent-Projekt:** Root-Verzeichnis mit `pom.xml` oder `build.gradle.kts`
2. **Module:** Sub-Projekte/Module (Maven: `<modules>`, Gradle: `include(...)`)
3. **Abhängigkeiten:** Modul-zu-Modul-Beziehungen

### Level 2: Package-Übersicht

**PlantUML-Syntax:**

```plantuml
@startuml
!theme plain

' Packages als Container
package "com.example.api" as api #LightBlue {
}

package "com.example.service" as service #LightGreen {
}

package "com.example.repository" as repo #LightYellow {
}

' Abhängigkeiten
api --> service : uses
service --> repo : depends on

@enduml
```

**Element-Typen:**
1. **Package:** Als `package`-Container dargestellt
2. **Abhängigkeiten:** Package-zu-Package-Beziehungen (aus Imports abgeleitet)

### Level 3: Klassendiagramm (implementiert)

**PlantUML-Syntax:**

```plantuml
@startuml
!theme plain

' Klassen
class UserService {
  + createUser()
  + deleteUser()
}

interface BaseEntity {
}

' Vererbung/Implementierung
UserService ..|> BaseEntity : implements

@enduml
```

**Element-Typen:**
1. **Klassen:** Als `class` dargestellt
2. **Interfaces:** Als `interface` dargestellt
3. **Vererbung:** `--|>` (extends), `..|>` (implements)

## Implementierung

### Phase 1: Level 0 — Build-Datei-Analyse (MVP)

**Aufwand:** ~2 Tage

1. **Gradle-Parser:** `build.gradle.kts` parsen, Dependencies extrahieren
2. **Maven-Parser:** `pom.xml` parsen, Dependencies extrahieren
3. **Klassifizierung:** Dependencies in Kategorien einteilen (Platform, Library, Plugin)
4. **PlantUML-Generator:** Diagramm aus extrahierten Daten generieren

**Vorteile:**
- Vollautomatisch, keine manuelle Konfiguration
- Funktioniert für alle Gradle/Maven-Projekte

**Nachteile:**
- Keine expliziten Systemgrenzen
- Alle Dependencies werden gleich behandelt

### Phase 2: Level 3 — Klassendiagramm (bereits implementiert)

**Status:** ✅ Implementiert

Die bestehende Implementierung zeigt Klassen, Vererbung und Interfaces auf Basis von Bytecode-Analyse (ASM).

### Phase 3: Level 2 — Package-Übersicht

**Aufwand:** ~3 Tage

1. **Package-Extraktion:** Alle Packages aus Bytecode sammeln
2. **Package-zu-Package-Abhängigkeiten:** Aus Imports ableiten
3. **Filteroptionen:** Test-Packages, Utility-Packages ausblenden
4. **PlantUML-Generator:** Package-Diagramm generieren

**Vorteile:**
- Zeigt die architecturale Struktur auf Package-Ebene
- Weniger Rauschen als Level 3 (Klassen)

**Nachteile:**
- Kann immer noch dicht sein bei großen Projekten

### Phase 4: Level 1 — Projektstruktur (Module)

**Aufwand:** ~2 Tage

1. **Maven-Parser:** `<modules>` aus `pom.xml` extrahieren
2. **Gradle-Parser:** `include(...)` aus `settings.gradle.kts` extrahieren
3. **Modul-Abhängigkeiten:** Aus Build-Dateien ableiten
4. **PlantUML-Generator:** Modul-Diagramm generieren

**Vorteile:**
- Zeigt die Projektstruktur auf Modulebene
- Hilft bei Multi-Modul-Projekten

**Nachteile:**
- Nur für Multi-Modul-Projekte relevant
- Einzelmodul-Projekte haben keine Module

### Phase 5: Manuelle Konfiguration (Optional)

**Aufwand:** ~2 Tage

1. **YAML/Properties-Schema:** Definition für externe Systeme
2. **UI-Dialog:** Formulare zum Hinzufügen/Bearbeiten
3. **Merge-Logik:** Automatische + manuelle Daten kombinieren

**Vorteile:**
- Nutzer kann Systemgrenzen explizit definieren
- Bessere Kontrolle über die Darstellung

**Nachteile:**
- Manueller Aufwand für den Nutzer

## UI-Integration

### Flughöhen-Switch

**Option A: Dropdown im Menupunkt**
```
Diagramm →
  ├─ Level 0: System-Grenze
  ├─ Level 1: Projektstruktur
  ├─ Level 2: Package-Übersicht
  └─ Level 3: Klassendiagramm (aktuell)
```

**Option B: Slider im Editor**
```
Flughöhe: [====|====] Level 2 (Package)
```
- Drag-and-Drag zwischen Ebenen
- Diagramm aktualisiert sich live

**Option C: Keyboard-Shortcuts**
- `Ctrl+1` → Level 0
- `Ctrl+2` → Level 1
- `Ctrl+3` → Level 2
- `Ctrl+4` → Level 3

### Menupunkt (pro Ebene)

**Position:** Hauptmenü → "Diagramm" → "Level X: [Ebename]"

**Ablauf:**
1. Nutzer klickt auf Menupunkt
2. Plugin analysiert relevante Datenquellen für die gewählte Ebene
3. Diagramm wird generiert und im Editor angezeigt
4. Nutzer kann Diagramm exportieren (PNG/SVG/PlantUML)

### Konfigurationsdialog (Phase 5)

**Optionen:**
- Welche Dependency-Kategorien anzeigen? (Platform, Library, Plugin)
- Welche externen Systeme manuell hinzufügen?
- Layout-Optimierungen (horizontal/vertical)
- Filter: Test-Packages, Utility-Packages ausblenden

## Beispiel: PlantArch Live Analyzer

### Automatisch extrahierte Dependencies

**Aus build.gradle.kts:**
- IntelliJ Platform (bundledPlugins)
- ASM Library (implementation)
- PlantUML (implementation)
- Kotlin Serialization (implementation)

**Aus Bytecode:**
- `com.intellij.*` → IntelliJ Platform
- `org.ow2.asm.*` → ASM Library
- `net.sourceforge.plantuml.*` → PlantUML
- `kotlinx.serialization.*` → Kotlin Serialization

### Automatisch erkannte Schnittstellen

**Aus Bytecode (Annotations):**
- `@Service` → Service-Klassen (z.B. `DiagramEditor`)
- Öffentliche Interfaces → Plugin-APIs
- IntelliJ Extension Points → `com.intellij.extensions.*`

### Level-0-Diagramm (automatisch)

```plantuml
@startuml
!theme plain

rectangle "PlantArch Live Analyzer" as system #LightBlue {
}

' Externe Systeme (Abhängigkeiten)
package "IntelliJ Platform" as intellij #LightCoral
package "ASM Library" as asm #LightGray
package "PlantUML" as plantuml #LightGreen
package "Kotlin Serialization" as serialization #LightYellow

' Angebotene Schnittstellen
interface "Plugin API" as pluginApi #Wheat
interface "Diagram Editor API" as editorApi #LightPink

' Abhängigkeiten (System → Externe Systeme)
system --> intellij : Plugin API
system --> asm : Bytecode-Analyse
system --> plantuml : Diagramm-Rendering
system --> serialization : Daten-Persistenz

' Schnittstellen (Externe Systeme → System)
pluginApi --> system : provides
editorApi --> system : provides

@enduml
```

## Offene Fragen

1. **Sollen Test-Dependencies ausgeblendet werden?** (z.B. `testImplementation`)
2. **Wie granular sollen die Dependencies sein?** (Library-Ebene vs. Package-Ebene)
3. **Sollten interne Pakete auch angezeigt werden?** (z.B. `com.github.mrdolch.plantarchintellijplugin.*`)
4. **Welche Layout-Strategie?** (automatisch vs. manuell platzierbar)
5. **Flughöhen-Switch:** Welche UI-Option ist am besten? (Dropdown, Slider, Shortcuts)
6. **Level 1 (Module):** Wie mit Einzelmodul-Projekten umgehen? (Leere Ansicht oder Hinweis?)
7. **Schnittstellen-Erkennung:** Welche Annotations soll der Scanner erkennen? (`@RestController`, `@Service`, `@Component`, etc.)
8. **Schnittstellen-Darstellung:** Sollen die Pfeile "provides" vom Interface zum System zeigen, oder umgekehrt?

## Nächste Schritte

1. **Entscheidung:** Welche Phase zuerst implementieren?
   - Phase 1 (Level 0): Build-Datei-Analyse für System-Grenze + Schnittstellen
   - Phase 3 (Level 2): Package-Übersicht aus Bytecode
   - Phase 4 (Level 1): Projektstruktur für Multi-Modul-Projekte
2. **Prototyp:** Level-0-Diagramm für PlantArch selbst generieren (inkl. Schnittstellen)
3. **Feedback:** Mit Nutzern testen, ob die Ansicht hilfreich ist
4. **UI-Konzept:** Flughöhen-Switch finalisieren (Dropdown vs. Slider vs. Shortcuts)

## Zusammenfassung: Flughöhen-Modell

| Level | Name | Datenquelle | Aufwand | Status |
|-------|------|-------------|---------|--------|
| **0** | System-Grenze | Build-Dateien + Bytecode | ~2 Tage | Geplant |
| **1** | Projektstruktur | Build-Dateien (Module) | ~2 Tage | Geplant |
| **2** | Package-Übersicht | Bytecode (ASM) | ~3 Tage | Geplant |
| **3** | Klassendiagramm | Bytecode (ASM) | — | ✅ Implementiert |

**Empfehlung:** 
- **Phase 1 (Level 0)** zuerst implementieren — liefert sofortigen Mehrwert für Onboarding und Architektur-Reviews.
- **Phase 3 (Level 2)** als zweite Ebene — ergänzt die bestehende Level-3-Ansicht.
- **Phase 4 (Level 1)** optional — nur für Multi-Modul-Projekte relevant.