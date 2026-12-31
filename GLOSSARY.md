# Automaton

Automaton runs routines in the background on an Android phone. These are the words for its parts, in the app, the docs and the code.

## Language

**Routine**:
Something the user has set up to happen: **Triggers**, optional **Conditions**, and either **Actions** or a **Script**.
_Avoid_: Automation (except in the code, where the class is `Automation`), rule, macro, workflow

**Trigger**:
Something that happens and starts a **Routine**, such as a time of day or the charger being connected.
_Avoid_: Event, when

**Power source**:
What powers the phone while it is plugged in: a wall charger, a USB port, a wireless charger or a dock. A **Trigger** for the charger can ask for one of them, or for any.
_Avoid_: Charger type, plug type (except in the code, where the type is `PlugType`)

**Condition**:
Something that must be true at the moment a **Trigger** fires, or the **Routine** doesn't run.
_Avoid_: Filter, constraint

**Calendar event**:
Something in one of the phone's calendars. A **Trigger** can start a **Routine** when one starts or ends, and a **Condition** can ask whether one is happening.
_Avoid_: Meeting, appointment. Not for **Trigger**

**All-day event**:
A **Calendar event** that covers whole days instead of times.
_Avoid_: Holiday, full-day event

**Free**:
How a **Calendar event** is marked when it doesn't take up the user's time, as opposed to busy.
_Avoid_: Available, transparent

**Action**:
One step chosen from a list, such as showing a notification. Actions run in order.
_Avoid_: Block, command, task

**Run JavaScript**:
The **Action** whose step is the user's own code. That code is only a part of the **Routine**'s **Script**.
_Avoid_: Script action, custom action, snippet

**Script**:
All the JavaScript that a **Run** executes. The user writes it, a **Plugin** brings it, or Automaton writes it from **Actions**.
_Avoid_: Code (except in the app, where "Write code" is the alternative to choosing **Actions**)

**Script function**:
Something a **Script** can call to reach outside itself, such as `atm.notify.show`.
_Avoid_: Method, API call, command

**Permission**:
A kind of thing a **Plugin** says it may do, such as showing notifications. A **Script** the user wrote needs none.
_Avoid_: Capability, scope. Not for **Access**

**Access**:
Something the user allows Automaton to do in Android, such as reading notifications. It is separate from a **Permission**: a **Plugin** can have one without the other.
_Avoid_: Permission, grant

**Placeholder**:
A name in braces inside an **Action**'s text, such as `{battery}`, that each **Run** replaces with a value from the phone or the **Trigger**.
_Avoid_: Variable, magic text, template

**Idea**:
A ready-made combination of a **Trigger** and **Actions** that a new **Routine** can start from. Unlike a **Plugin**, it is only a start: nothing connects the result to it.
_Avoid_: Template, preset, example

**Run**:
One time a **Routine** was carried out, with its result.
_Avoid_: Execution, job

**Skip**:
A time a **Trigger** fired and the **Routine** wasn't run, with the reason. It isn't a **Run**: nothing was carried out and nothing failed.
_Avoid_: Failed run, missed run, blocked

**Needs attention**:
A **Routine** that can't work as set up, or whose last **Run** failed.
_Avoid_: Broken, error

**Plugin**:
A **Routine** someone packaged for others to install, limited to the permissions it asks for.
_Avoid_: Extension, template

**Summary**:
The few words that say what a **Plugin** does where there is no room for its description.
_Avoid_: Subtitle, tagline
