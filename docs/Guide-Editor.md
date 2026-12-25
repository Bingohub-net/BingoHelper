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
Open **Folders** from Quick Actions or press `Ctrl+Shift+F` to build
unlimited nested, collapsible folders. Create, rename, remove, duplicate, and reorder folders; move
selected steps into a destination folder. Removing a folder keeps its contents by moving them to its
parent. Duplicating a folder also creates independent copies of its steps. Folder structure and
stable step identities are stored in a versioned sidecar under
`config/bingohelper/guides/projects/`; exported guide JSON remains the ordinary runtime format.
Folder metadata is staged with the draft and persisted by **Save**. Dragging steps between rows or
using Alt+Up/Down also updates the guide's runtime step order. In the folder view, use
`Ctrl+Shift+N` to create a folder, `Ctrl+D` to duplicate it, `Delete` to remove it, and Left/Right
to collapse/expand the selected folder.
Use **Undo**/**Redo** or `Ctrl+Z`, `Ctrl+Y` (`Ctrl+Shift+Z`), `Ctrl+S`, `Ctrl+D`, and `Delete`;
`Alt+Up/Down` moves selected steps. `Ctrl+Shift+F` opens folders, `Ctrl+Shift+I` opens Quick Actions,
and `Ctrl+Enter` inserts the selected action. The bounded edit history is local to the open draft and
includes folder/project metadata changes.
Use `Ctrl+F` to search steps across their full saved data, including item IDs, commands, and advanced fields.
Use `Ctrl+click` to toggle multiple steps, `Shift+click` to select a range, and `Ctrl+A` to select
all. Duplicate, delete, reorder, and copy/paste operate on the selected steps.

**Quick Actions:** Use **Quick Actions** in an open draft to create, edit, duplicate, delete, import,
and export reusable ordered sequences. Each action contains ordinary BingoHelper step objects and is
stored separately under `config/bingohelper/guides/quick-actions/`; it does not add properties to
guide JSON. Insert an action at the selected step (or at the end when nothing is selected). Insertion
copies every action step, preserving the existing guide and allowing the inserted copy to be edited
independently. Text fields support `${name}` placeholders; insertion prompts for each unique value.
Use **Save Selected as Action** to store one or more selected steps as a categorized, tagged reusable
sequence. Use the step editor to configure action steps, including command and `navTo` fields where
supported.

**Library:** Open **Library** from Quick Actions to save selected steps, edit item metadata, duplicate,
delete, search, export, import, and insert reusable templates. From **Folders**, use **Save Folder to
Library** to capture an entire nested folder tree, including its step data. Insertion creates new step
identities and independent editable copies; folder organization remains editor-only in the project sidecar.
Library metadata and templates are stored under `config/bingohelper/guides/library/`.

**Places:** Open **Places** from the guide menu or Quick Actions screen. The catalog supports manual
places and cached imports from SkyHanni-REPO island graphs and `HoppityEggLocations.json`, plus
NEU-REPO `constants/abiphone.json`.
**Update Data** downloads current source records; later editor use can search cached entries offline.
SkyHanni named nodes use their `Position`, `Name`, and `Tags` fields; NEU contacts without coordinates
remain searchable but cannot create waypoints. Imported entries are source-labelled and read-only;
editing one saves a new manual copy, so imported updates do not overwrite custom coordinates. Applying
a place resolves its navigation target and/or coordinates into existing `navTo` and `waypoint` fields
and keeps a stable place-ID reference in the editor project sidecar. Updating a referenced manual or
imported place refreshes those resolved fields without adding editor-only data to guide JSON.
Manual places can capture a targeted entity's runtime type and exact position; for player entities,
the editor also captures the runtime's skin texture property. Applying those fields creates the
existing `outlineEntities` predicate rather than a name-only NPC check.
The catalog is stored in `config/bingohelper/guides/places.json` and does not affect BingoHelper's
runtime item, NPC, or entity detection.

**Do Together:** Select a contiguous range and use **Do Together** (or `Ctrl+G`). This assigns the
runtime-supported `async.effectiveAt` to the step immediately after the selected range (or the final
selected step when the range reaches the end of the guide), so those steps can become active together.
They become due at that boundary; the runtime's blocking-step
model keeps the guide from advancing while any due group member remains incomplete. The editor marks
that boundary **DUE HERE**. Use **Ungroup** (or toggle **Do Together** again) to restore synchronous
timing while retaining other async requirements.

**World waypoints:** Select a step and open **Waypoints**. **Capture Current Location** adds the
player's current position. Use the capture-mode button and **Capture Target** for an integer block
position, exact block raycast hit, or targeted entity position. **Capture in world** closes the
editor temporarily; travel or aim, then press the configurable **Guide Editor Capture** key to add a
waypoint and return to the editor. Names, coordinates, radius, and beam visibility can be edited.
The existing waypoint format has no dimension field, so captures use the active client world and
display its dimension while capturing without adding a non-runtime JSON property.

**Enchant/reforge requirements:** Their step editor includes **Item requirements…**. Search the
player's current inventory or cached NEU item index by item name or exact ID; select results (which
store the exact SkyBlock ID), or enter an ID manually. **Import NEU Items** scans the local
`config/notenoughupdates/repo/items/` data and caches names offline under the BingoHelper guides
configuration. **Choose from NEU Lore** offers cached lore phrases, including enchantment levels,
while leaving the runtime's lore-matching rules unchanged. Then enter required lore text for enchant
steps or accepted reforge names for reforge steps. The saved shape remains the runtime's
`items: { "SKYBLOCK_ITEM_ID": ["requirement"] }`; item display names are never used as identifiers.
Use **Save Set** and **Apply Set** to reuse complete item-ID requirement maps across steps. Sets are
stored separately under `config/bingohelper/guides/item-sets/`; applying merges the set by exact ID,
replacing matching IDs while keeping unrelated requirements. Delete saved sets from the apply screen.

**Preview:** The toolbar's **Preview** opens a read-only player-facing test view using BingoHelper's
guide parser and step formatting. Step navigation and reset only change the temporary preview index;
they never activate steps or alter the draft. **Full Guide** displays the complete parsed sequence,
and the selected-step view includes commands, navigation, waypoint, and highlighting configuration.

**Validation:** **Validate** and **Export** show schema-blocking errors separately from advisory
warnings. Warnings include item IDs and enchant/reforge values that cannot be checked against a
local item catalog, navigation targets absent from the cached place catalog, suspicious coordinates,
and exact duplicate steps. Informational notes report unused custom places and the age of cached
external place data when available. Warnings and information do not block copying a schema-valid
guide; export always validates the current draft first.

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
