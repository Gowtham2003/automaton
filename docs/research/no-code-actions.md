# Building actions without code: how other tools do it

Researched 26 December 2026, from official help pages and source code. The one use of forum posts is marked. These are documented behaviours; none of the apps was run. Source code links point to development branches, which change.

## 1. Choosing, configuring, ordering and removing actions

| | Choose | Configure | Order | Remove |
|---|---|---|---|---|
| Apple Shortcuts | Add Action, then a category, then an action; there is also a search field [A1] | Parameters inside the action; each can be replaced by a variable [A2] | Drag from the list to the position you want [A1] | A button on the action, plus undo and redo [A1] |
| MacroDroid | "+" in the Actions section, then expand a category [M1] | A settings screen with defaults, then OK [M1] | Runs top to bottom [M2]. How to reorder: not found | Delete is mentioned [M3], but not where it is |
| Home Assistant | Add action under "Then do", then browse by target or search [H1] | In the row or its sidebar [H5, H6] | Drag the row by its handle [H2] | Row menu > Delete, with Undo in a message [H2] |
| Samsung Routines | Tap the sentence under "Then", then a category, then an action [S1] | "Many actions will have additional options and settings" [S1] | Not documented | Not documented |

- MacroDroid's first guide sets only two of the many options of Display Notification and leaves the rest at their defaults [M1].
- MacroDroid can test one action (long press) or the whole list without waiting for the trigger [M2]. Tests have no trigger, so branches that check which trigger fired do nothing [M3].
- Home Assistant can also disable, duplicate, rename or replace a row. Replace keeps the settings that still fit [H2].
- By default a Home Assistant automation stops when an action fails; "Continue on error" is set per action [H2].
- Automate (LlamaLab) is not a list: a flow is made of blocks joined by paths between connector dots [L1].

## 2. Switching between the visual and code forms

**Home Assistant: one stored form, two editors.**
- The editor's result is stored as YAML [H3]. The whole automation, or just one trigger, condition or action, can be switched to YAML and back from a menu [H2].
- When one action can't be shown visually, only that action falls back to a YAML editor, under the warning "No visual editor support for this action" [H4, H5]. The row switches to YAML by itself [H6].
- A template outside an action's `data` or `target` also triggers the fallback, with "Templates not supported in visual editor" [H4, H7].

**MakeCode: a real round trip, with limits.**
- Code with no matching block becomes a grey block. It can be moved, copied and deleted but not edited, and turns back into the original JavaScript [K1].
- Code must match a block's exact structure. A `for` loop starting at 2 doesn't convert [K1].
- If conversion fails: "We are unable to convert your JavaScript code back to blocks. You can keep working in JavaScript or discard your changes and go back to the previous Blocks version." The buttons are "Discard and go to Blocks" and "Stay in JavaScript" [K2].
- If the code is unchanged apart from formatting, MakeCode reloads the saved blocks instead of converting [K2].

**Blockly: the library goes one way.**
- It generates code from blocks [B1] and saves the blocks themselves as JSON or the older XML [B2]. Neither page describes turning code back into blocks; MakeCode has its own decompiler for that [K2].

Scratch was not researched, because Blockly and MakeCode answer the JavaScript question more directly.

## 3. Using data from the trigger or an earlier action

- **Shortcuts:** tapping Select Variable in a text field shows every action's output as a blue token to tap; it is inserted inline [A2]. Tapping a token lets you pick one property (an image's width or date), and there is a default property [A3]. Set Variable, for naming one yourself, is a separate manual route [A2].
- **MacroDroid:** text fields have a "..." button listing the tokens available. Trigger tokens are listed only if the macro has a relevant trigger. The wiki recommends the button over typing, to avoid mistakes [M4].
  - A token that can't be resolved is generally left exactly as typed [M4].
- **Home Assistant:** templates such as `{{ trigger.payload }}` are typed by hand. The documented way to find the properties is to inspect a real run [H8].
  - "Run actions" has no trigger data, so templates that use most trigger properties fail; a simulated trigger is needed [H8].
- **Automate:** output variables, named by the user, become inputs of later blocks [L1].

For beginners, Shortcuts and MacroDroid both offer picking from a list. Neither requires knowing the syntax.

## 4. Undoing a change when the trigger ends

- **MacroDroid: the user builds it.** The guides use a second macro in the morning [M5], or a second "Event ends" trigger with an If / Else If [M3].
  - Its guide warns that Allow All "always switches Do Not Disturb off when a meeting ends, whatever the state was before", including when you turned it on yourself [M3].
  - Overlapping meetings need an extra condition, or the first to end unmutes the second [M3].
  - The current volume can be read with tokens such as `{vol_ring}` [M6], so it could be saved and put back. I found no built-in "restore" option.
- **Samsung: probably automatic, but not confirmed officially.** The support pages I read [S1] don't mention it. Forum users say routines reverse their actions when they end, with an optional different end action; others in the same thread report Do Not Disturb staying on [S2, users' reports].
- **Shortcuts and Home Assistant:** the pages I read describe no automatic undo. That is not proof there is none.

## What this means for Automaton

**This section is inference, not findings.**

1. **Keep the action list as the source, and generate the script from it.** Store both. Blockly saves the blocks, and MakeCode reloads saved blocks when the code hasn't changed. Parsing JavaScript back into actions is the costly part, and even MakeCode's is strict.
2. **Make editing the script a clear one-way step.** Let people view the script freely. On the first edit, say that the actions can no longer be edited as a list, and offer to go back by discarding the changes, as MakeCode does. Compare the script with a fresh generation to tell whether it was edited.
3. **Consider a "Run JavaScript" action** as the equivalent of the grey block or the single YAML row, so one custom step doesn't cost the whole list. This could come later.
4. **Use a list, not a canvas.** Add action > category > action > a short form with working defaults. Show each action as a sentence, as triggers already are. Offer drag handles, a menu with move up and down for accessibility, and delete with Undo.
5. **Insert trigger data from a button**, listing only what the chosen trigger provides, under plain names ("Battery level"). Leave out outputs of earlier actions at first.
6. **Decide what happens when data is missing.** "Run now" has no trigger data, and an automation can have several triggers. Generated text needs a readable fallback, not `undefined`.
7. **Don't promise an automatic undo.** Many Automaton triggers are moments with no end (daily time, NFC tag, notification). Say in the silence action that it stays silent, and offer a "turn sound back on" action. Where a trigger has an opposite (charger, headphones, Wi-Fi), offering to create the second automation is a possible next step.
8. **If undo is added, remember the earlier state** and restore only what Automaton changed. The Quiet nights plugin already stores how it silenced the phone.

## Not confirmed

- Samsung's behaviour when a routine ends, from an official source, and how its actions are reordered or removed.
- How MacroDroid reorders actions.
- Whether any of these designs works well for beginners; these are product documents, not usability studies.

## Sources

- A1 https://support.apple.com/guide/shortcuts/create-a-custom-shortcut-apd84c576f8c/ios
- A2 https://support.apple.com/guide/shortcuts/use-variables-apdd02c2780c/ios
- A3 https://support.apple.com/guide/shortcuts/adjust-variables-apda36b9018b/ios
- M1 https://wiki.macrodroid.com/wiki/index.php/Your_First_Macro
- M2 https://wiki.macrodroid.com/wiki/index.php/Actions
- M3 https://wiki.macrodroid.com/wiki/index.php/Mute_Your_Phone_During_Meetings
- M4 https://wiki.macrodroid.com/wiki/index.php/Magic_text
- M5 https://wiki.macrodroid.com/wiki/index.php/Silence_Your_Phone_at_Night
- M6 https://wiki.macrodroid.com/wiki/index.php/Action:_Volume_Change
- H1 https://www.home-assistant.io/getting-started/automation/
- H2 https://www.home-assistant.io/docs/automation/editor/
- H3 https://www.home-assistant.io/docs/automation/yaml/
- H4 https://github.com/home-assistant/frontend/blob/dev/src/translations/en.json
- H5 https://github.com/home-assistant/frontend/blob/dev/src/panels/config/automation/action/ha-automation-action-editor.ts
- H6 https://github.com/home-assistant/frontend/blob/dev/src/panels/config/automation/action/ha-automation-action-row.ts
- H7 https://github.com/home-assistant/frontend/blob/dev/src/panels/config/automation/action/types/ha-automation-action-service.ts
- H8 https://www.home-assistant.io/docs/automation/trigger-data/
- K1 https://arcade.makecode.com/blocks/javascript-blocks
- K2 https://github.com/microsoft/pxt/blob/master/webapp/src/monaco.tsx
- B1 https://docs.blockly.com/guides/create-custom-blocks/code-generation/overview/
- B2 https://docs.blockly.com/guides/configure/serialization/
- L1 https://llamalab.com/automate/doc/flow.html
- S1 https://www.samsung.com/us/support/answer/ANS10002538/
- S2 https://us.community.samsung.com/t5/Galaxy-Watch/Modes-and-Routines-quot-Revert-to-Original-Setting-when-Mode-is/td-p/3431221 (forum)
