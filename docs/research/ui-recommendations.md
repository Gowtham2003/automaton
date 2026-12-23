# UI recommendations from a ChatGPT review

Checked on 2026-12-29 against the code on `dev`, without running the app. Source of the recommendations: <https://chatgpt.com/share/6b3350c4-6850-83e8-9653-b47147a0be3d>. The mockups are part of the page and show in a full-page screenshot, along with the two app screenshots that were sent to ChatGPT.

## Worth adapting

| Change | Why, in the code |
|---|---|
| Two-column tiles in Explore, with a short `summary` | `PluginCard` in `ui/ExploreScreen.kt` is a large card with the whole description, and there are 15 official plugins. |
| Permissions collapsed to one row on a routine's page, with warnings still shown | The list is long on a routine such as Morning briefing. The plugin page before installing keeps the full list. |
| Import at the top of Explore, backup at the end of the routines | Both are list items after the last plugin card. |
| "Open routine" on an expanded run in Activity | `RunRow` only expands, so a failed run leads nowhere. |
| Settings higher on a routine's page, each opening the editor | In `ui/AutomationScreen.kt` they come after the Quick Settings section and can't be tapped. |
| Line numbers and highlighting in the script fields | `ui/PlaygroundScreen.kt` and `ui/EditAutomationScreen.kt` use a plain monospace text field. |

## Already there

- When and then: "Runs when" and "Then" on a routine's page.
- Activity: runs grouped by day, a "Failed only" filter, a summary line, and output, start and duration for each run.
- Script hidden behind "Show script", an Add floating button, backup and restore, dark theme.
- Widget picker previews: the three `res/xml/*_widget_info.xml` files set `android:previewLayout`.

## Not adapting

- Category colours: a colour already means a trigger type.
- Dynamic colour: the palette is fixed on purpose.
- Search and category filters: 15 plugins don't need them.
- Overview, Activity and Script tabs: the page already shows state, next run and Run now first.
- A visual summary of a script: it can't be derived reliably from arbitrary JavaScript.

## Possible later

Generated widget previews on Android 15 and higher, through `GlanceAppWidget.providePreview` and `GlanceAppWidgetManager.setWidgetPreviews`, limited to about two calls an hour ([Android docs](https://developer.android.com/develop/ui/compose/glance/generated-previews)). Whether the project's Glance version has these was not checked.
