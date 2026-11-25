# Pulse

Pulse runs automations in the background on an Android phone. These are the words for its parts, in the app, the docs and the code.

## Language

**Automation**:
Something the user has set up to happen: **Triggers**, optional **Conditions**, and either **Actions** or a **Script**.
_Avoid_: Rule, routine, macro, workflow

**Trigger**:
An event that starts an **Automation**, such as a time of day or the charger being connected.
_Avoid_: Event, when

**Condition**:
Something that must be true at the moment a **Trigger** fires, or the **Automation** doesn't run.
_Avoid_: Filter, constraint

**Action**:
One step chosen from a list, such as showing a notification, in an **Automation** made without code. Actions run in order.
_Avoid_: Block, command, task

**Script**:
The JavaScript that a **Run** executes. The user writes it, a **Plugin** brings it, or Pulse writes it from **Actions**.
_Avoid_: Code (except in the app, where "Write code" is the alternative to choosing **Actions**)

**Placeholder**:
A name in braces inside an **Action**'s text, such as `{battery}`, that each **Run** replaces with a value from the phone or the **Trigger**.
_Avoid_: Variable, magic text, template

**Idea**:
A ready-made combination of a **Trigger** and **Actions** that a new **Automation** can start from. Unlike a **Plugin**, it is only a start: nothing connects the result to it.
_Avoid_: Template, preset, example

**Run**:
One time an **Automation** was carried out, with its result.
_Avoid_: Execution, job

**Plugin**:
An **Automation** someone packaged for others to install, limited to the permissions it asks for.
_Avoid_: Extension, template
