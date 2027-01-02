# Konzept: AI-Bewertung für PlantArch-Diagramme

## Idee

Ein Menupunkt im Kontextmenü des Diagramms, der das aktuelle Diagramm (als PlantUML-Text oder SVG) an die AI der IDE schickt und um eine architektonische Bewertung bittet.

## Use Cases

1. **Architektur-Review**: "Ist diese Architektur sinnvoll? Gibt es Zyklen, God Classes, zu enge Kopplung?"
2. **Anti-Pattern-Erkennung**: "Welche Anti-Pattern siehst du in diesem Diagramm?"
3. **Verbesserungsvorschläge**: "Wie könnte man diese Struktur refactoren?"
4. **Dokumentation**: "Erkläre mir diese Architektur für ein Onboarding-Dokument"

## Implementierungsoptionen

### Option 1: IntelliJ AI Assistant (falls verfügbar)

IntelliJ IDEA hat einen integrierten AI Assistant (zumindest in neueren Versionen). Falls die API verfügbar ist:

```kotlin
// Pseudocode
class SendToAiAction : AnAction() {
    override fun actionPerformed(e: AnActionEvent) {
        val puml = getCurrentPlantUmlSource()
        val prompt = buildPrompt(puml)
        
        // AI Assistant API aufrufen (falls verfügbar)
        AiAssistantService.sendPrompt(prompt) { response ->
            showResponseInEditor(response)
        }
    }
}
```

**Vorteile:**
- Nahtlose Integration
- Keine externen Abhängigkeiten
- Funktioniert offline (falls lokale AI)

**Nachteile:**
- Nicht in allen IntelliJ-Versionen verfügbar
- API könnte sich ändern
- Eventuell nur in Ultimate Edition

### Option 2: Externe AI-API (OpenAI, Anthropic, etc.)

Eigene Integration mit einer externen AI-API:

```kotlin
class SendToAiAction : AnAction() {
    override fun actionPerformed(e: AnActionEvent) {
        val puml = getCurrentPlantUmlSource()
        val prompt = buildPrompt(puml)
        
        // API-Call (asynchron)
        application.executeOnPooledThread<Unit> {
            try {
                val response = callAiApi(prompt)
                invokeLater { showResponseInEditor(response) }
            } catch (ex: Exception) {
                showErrorNotification(ex)
            }
        }
    }
    
    private fun buildPrompt(puml: String): String = """
        Analysiere dieses UML-Klassendiagramm und gib eine architektonische Bewertung:
        
        $puml
        
        Bitte bewerte:
        1. Gibt es Zyklen oder Zirkelabhängigkeiten?
        2. Welche Klassen sind "God Classes" (zu viele Responsibilities)?
        3. Wie ist die Kopplung (loose vs. tight coupling)?
        4. Gibt es Anti-Patterns?
        5. Verbesserungsvorschläge für Refactoring?
    """.trimIndent()
}
```

**Vorteile:**
- Funktioniert überall
- Volle Kontrolle über Prompt
- Kann verschiedene AI-Provider unterstützen

**Nachteile:**
- Externe Abhängigkeit (API-Key, Netzwerk)
- Kosten (falls kommerzielle API)
- Datenschutzbedenken (Code wird an externen Server gesendet)

### Option 3: Lokale AI (z.B. Ollama)

Integration mit lokaler AI (z.B. Ollama mit Llama 3 oder CodeLlama):

```kotlin
class SendToAiAction : AnAction() {
    override fun actionPerformed(e: AnActionEvent) {
        val puml = getCurrentPlantUmlSource()
        val prompt = buildPrompt(puml)
        
        // Lokale API (z.B. http://localhost:11434/api/generate)
        application.executeOnPooledThread<Unit> {
            try {
                val response = callLocalAi(prompt)
                invokeLater { showResponseInEditor(response) }
            } catch (ex: Exception) {
                showErrorNotification(ex)
            }
        }
    }
}
```

**Vorteile:**
- Kein externer Datenverkehr
- Keine Kosten
- Datenschutzkonform

**Nachteile:**
- Nutzer muss lokale AI installiert haben
- Eventuell langsamer als Cloud-APIs
- Modell-Qualität hängt von lokaler Installation ab

## UI-Design

### Menupunkt im Kontextmenü

```
┌─────────────────────────────────┐
│ Focus Class                     │
│ Jump to Source                  │
│ Make to Marker                  │
│ Hide Class                      │
├─────────────────────────────────┤
│ 📋 Copy PNG Image               │
│ 📋 Copy PlantUML Source         │
│ 📋 Copy SVG Image               │
│ 📋 Copy SVG XML                 │
├─────────────────────────────────┤
│ 🤖 Send to AI for Review        │  ← Neu
├─────────────────────────────────┤
│ Show Packages ▸                 │
│ Show Methods ▸                  │
│ ...                             │
└─────────────────────────────────┘
```

### Response-UI

Nach dem AI-Call erscheint ein neuer Editor-Tab oder ein Popup mit der Bewertung:

**Option A: Neuer Editor-Tab**
```
┌────────────────────────────────────────────────────────────┐
│ AI Review — MainApp.java                          [X]      │
├────────────────────────────────────────────────────────────┤
│ # Architektur-Bewertung                                    │
│                                                             │
│ ## Zusammenfassung                                         │
│ Die Architektur zeigt eine klare Schichtung...             │
│                                                             │
│ ## Stärken                                                 │
│ - Lose Kopplung durch Interfaces                          │
│ - Klare Vererbungshierarchie                              │
│                                                             │
│ ## Schwächen                                               │
│ - MainApp ist eine "God Class" (zu viele Responsibilities) │
│ - Zyklus zwischen DemoService und DemoApp                 │
│                                                             │
│ ## Verbesserungsvorschläge                                │
│ 1. MainApp in mehrere Klassen aufteilen                   │
│ 2. Dependency Injection statt direkter Instantiierung     │
│ ...                                                         │
└────────────────────────────────────────────────────────────┘
```

**Option B: Popup/Dialog**
```
┌────────────────────────────────────────────────────────────┐
│ AI Review — MainApp.java                          [X]      │
├────────────────────────────────────────────────────────────┤
│ # Architektur-Bewertung                                    │
│                                                             │
│ Die Architektur zeigt eine klare Schichtung...             │
│                                                             │
│ [Schließen]  [In Editor öffnen]  [Kopieren]               │
└────────────────────────────────────────────────────────────┘
```

**Option C: In bestehendem Diagramm-Editor**
Die Bewertung wird als neuer Tab im selben Editor-Fenster geöffnet:
```
┌────────────────────────────────────────────────────────────┐
│ [Diagramm] [AI Review]                              [X]    │
├────────────────────────────────────────────────────────────┤
│ (Diagramm oder AI-Review-Inhalt)                           │
└────────────────────────────────────────────────────────────┘
```

## Prompt-Design

Der Prompt sollte strukturiert sein, damit die AI konsistente Antworten liefert:

```
Du bist ein Software-Architektur-Experte. Analysiere das folgende UML-Klassendiagramm und gib eine strukturierte Bewertung.

\`\`\`plantuml
$puml
\`\`\`

Bitte bewerte:

1. **Zusammenfassung**: Kurze Übersicht der Architektur (2-3 Sätze)

2. **Stärken**: 
   - Welche architectural Patterns sind erkennbar?
   - Was ist gut gelöst?

3. **Schwächen**:
   - Gibt es Zyklen oder Zirkelabhängigkeiten?
   - Welche Klassen sind "God Classes"?
   - Wie ist die Kopplung (loose vs. tight)?
   - Gibt es Anti-Patterns?

4. **Verbesserungsvorschläge**:
   - Konkrete Refactoring-Ideen
   - Priorisiert nach Impact

5. **Notizen**:
   - Besondere Beobachtungen
   - Offene Fragen

Formatiere die Antwort in Markdown.
```

## Konfiguration

In den Plugin-Einstellungen (`ConfigurationPanel`) könnte man hinzufügen:

- **AI-Provider**: Dropdown (IntelliJ AI Assistant / OpenAI / Anthropic / Ollama / Custom)
- **API-Key**: Textfeld (falls extern)
- **Endpoint**: Textfeld (falls custom/Ollama)
- **Prompt-Vorlage**: Textarea (anpassbar)
- **Modell**: Dropdown (falls mehrere Modelle verfügbar)

## Datenschutz & Sicherheit

**Wichtig:** Vor der Implementierung muss geklärt werden:

1. **Welche Daten werden gesendet?**
   - Nur PlantUML-Text (Klassennamen, Abhängigkeiten)?
   - Auch Quellcode?
   - Projektpfad/Name?

2. **Wohin werden die Daten gesendet?**
   - Lokale AI (kein externer Traffic)?
   - Cloud-API (welcher Provider?)?

3. **Nutzer-Consent**
   - Explizite Opt-in beim ersten Aufruf?
   - Hinweis: "Dieser Code wird an [Provider] gesendet"?

4. **API-Key-Management**
   - In IntelliJ Settings speichern (sicher)?
   - Oder bei jedem Aufruf nachfragen?

## Implementierungsaufwand

### Phase 1: MVP (IntelliJ AI Assistant)
- Menupunkt hinzufügen
- Prompt bauen
- AI Assistant API aufrufen (falls verfügbar)
- Response in neuem Tab anzeigen
- **Aufwand**: ~2-3 Tage

### Phase 2: Externe API
- Konfiguration UI (Provider, API-Key, Endpoint)
- HTTP-Client für API-Calls
- Error-Handling
- Response-Parsing
- **Aufwand**: ~1 Woche

### Phase 3: Lokale AI
- Ollama-Integration
- Modell-Auswahl
- Fallback auf Cloud-API
- **Aufwand**: ~3-4 Tage

### Phase 4: Polish
- Prompt-Vorlagen anpassbar machen
- Historie von Reviews speichern
- Export der Reviews (Markdown)
- **Aufwand**: ~1 Woche

## Fazit

Das Feature ist technisch machbar und würde PlantArch von einem reinen Explorations-Tool zu einem **Architektur-Bewertungs-Tool** erweitern. Der größte Aufwand liegt nicht in der Implementierung, sondern in der Entscheidung:

1. **Welchen AI-Provider unterstützen?** (IntelliJ AI Assistant vs. extern vs. lokal)
2. **Wie mit Datenschutz umgehen?** (Consent, API-Key-Management)
3. **Welche UI-Präferenz?** (Neuer Tab vs. Popup vs. In-Editor)

**Empfehlung:** Mit Phase 1 (IntelliJ AI Assistant) starten, da es nahtlos ist und keine externen Abhängigkeiten hat. Falls die API nicht verfügbar ist, auf Phase 2 (externe API) ausweichen.