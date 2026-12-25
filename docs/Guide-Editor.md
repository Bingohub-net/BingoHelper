# In-game guide editor

Open the editor with `/bhedit`. Drafts are stored separately from the active guide in
`config/bingohelper/guides/drafts/`; creating, editing, or saving a draft does not change guide
progress. Use **Apply Guide** to replace the active guide. The confirmation explains that applying
resets active progress and navigation.

Minecraft 26.3 and Java 25 are required. Install Hypixel Mod API 1.0.3 or newer; it is a required
separate Fabric mod dependency.

Create a guide, add steps from the step-type browser, select a step, and use **Edit** to configure
its instruction and type-specific properties. The editor supports the runtime step types:
`message`, `cake`, `sell`, `buy`, `has`, `area`, `subArea`, `enchant`, `reforge`, `guiItem`,
`clickSlot`, `skill`, `collection`, `store`, `retrieve`, `experience`, `upgradeMinion`, `mobTypes`,
and `supercraft`. Steps can be inserted after the selected step, edited, duplicated, deleted, and
reordered. Existing unrecognized JSON properties are retained when a draft is opened and saved.

**World waypoints:** Select a step and open **Waypoints**. **Capture Current Location** adds the
player's current position. Use the capture-mode button and **Capture Target** for an integer block
position, exact block raycast hit, or targeted entity position. **Capture in world** closes the
editor temporarily; travel or aim, then press the configurable **Guide Editor Capture** key to add a
waypoint and return to the editor. Names, coordinates, radius, and beam visibility can be edited.
The existing waypoint format has no dimension field, so captures use the active client world and
display its dimension while capturing without adding a non-runtime JSON property.

**GUI recording:** Choose **Record GUI**, open a menu, hover a slot, and press the configurable
capture key. Recording reads the live menu title, the runtime container slot index, item ID/name/lore,
and player-inventory membership. It uses a dedicated key rather than clicks, so it never submits a
recording click to the server. You can capture more slots from the same menu. GUI Item and GUI Click
steps use the existing `guiItem` and `clickSlot` runtime types. The runtime has no distinct GUI-open
step; the editor represents a title-only GUI Open as a `guiItem` step with no slot or item filters,
which matches the existing title-and-container-slot listener behavior.

Use **Advanced** for async effective indices and requirements, bingo ranks, entity outlines,
highlighted-slot predicates, and nested prerequisite steps. `effectiveIn` is relative to the step;
`effectiveAt` is an absolute guide index. If a guide contains both, the runtime gives `effectiveIn`
precedence; the editor preserves both. Async requirements are combined and include entity, Dwarven
event, SkyBlock level, and wait time.

**Save** persists a local draft, including incomplete work. Incomplete drafts are clearly reported
and cannot be exported or applied. **Export** copies a valid guide to the clipboard. **Import Guide
from Clipboard** opens clipboard content as a separate draft. Applying a guide always uses strict
schema validation, regardless of the optional runtime `validateGuides` setting.
