# Actions generate the script, and never the other way round

An automation made without code saves its list of actions, and its script is generated from them. Everything that already works with scripts (running, permissions, exporting) therefore needs no second path. The user can continue in code from the generated script, but the actions are then gone: Pulse doesn't try to read them back from JavaScript.

## Considered options

- **Run actions directly in Kotlin, without a script.** Every action would exist twice, and exported plugins, which only contain a script, would need a new format.
- **Convert code back to actions.** This only works for code that looks exactly as Pulse would write it, so it would fail after most edits. MakeCode does this and has to show code it can't convert as blocks that can't be edited.

## Consequences

- The script is generated again each time an automation is loaded, so what runs always matches the actions shown. Changing what an action generates also changes automations that are already saved.
- The generated script is saved as well: if a version of Pulse doesn't know one of the actions, the automation still runs, as code.
- Automations with permissions, such as an edited copy of a plugin, can't use actions, because replacing their script this way would raise the question of whether they stay restricted.
