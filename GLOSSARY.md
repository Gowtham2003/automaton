# Automaton

Automaton runs routines in the background on an Android phone. These are the words for its parts, in the app, the docs and the code.

## Language

**Routine**:
Something the user has set up to happen: **Triggers**, optional **Conditions**, and either **Actions** or a **Script**.
_Avoid_: Automation (except in the code, where the class is `Automation`), rule, macro, workflow

**Trigger**:
An event that starts a **Routine**, such as a time of day or the charger being connected.
_Avoid_: Event, when

**Condition**:
Something that must be true at the moment a **Trigger** fires, or the **Routine** doesn't run.
_Avoid_: Filter, constraint

**Action**:
One step chosen from a list, such as showing a notification, in a **Routine** made without code. Actions run in order.
_Avoid_: Block, command, task

**Script**:
The JavaScript that a **Run** executes. The user writes it, a **Plugin** brings it, or Automaton writes it from **Actions**.
_Avoid_: Code (except in the app, where "Write code" is the alternative to choosing **Actions**)

**Placeholder**:
A name in braces inside an **Action**'s text, such as `{battery}`, that each **Run** replaces with a value from the phone or the **Trigger**.
_Avoid_: Variable, magic text, template

**Idea**:
A ready-made combination of a **Trigger** and **Actions** that a new **Routine** can start from. Unlike a **Plugin**, it is only a start: nothing connects the result to it.
_Avoid_: Template, preset, example

**Run**:
One time a **Routine** was carried out, with its result.
_Avoid_: Execution, job

**Trace**:
The line that shows a day's **Runs**, with a spike for each one.
_Avoid_: Graph, chart, timeline

**Plugin**:
A **Routine** someone packaged for others to install, limited to the permissions it asks for.
_Avoid_: Extension, template

**Summary**:
The few words that say what a **Plugin** does where there is no room for its description.
_Avoid_: Subtitle, tagline
