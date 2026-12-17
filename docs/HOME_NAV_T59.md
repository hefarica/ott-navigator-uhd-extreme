# t59 — Home DPAD/BACK/focus on frozen ECA34

Date: 2026-12-12 00:10–00:22 America/Bogota · device `emulator-5568` (AVD `ott33`,
SDK 33, 1280x900) · frozen APK **ECA34** already installed · **no install, no provider,
no stream** was opened.

## Frozen-APK verification

```
adb -s emulator-5568 shell pm path com.hfrc.ottnavigator.uhdextreme
package:/data/app/~~oczfJytpTiSN00V7e1f6ww==/com.hfrc.ottnavigator.uhdextreme-m350J9ZrZxkhxQtQhlvmSQ==/base.apk
adb -s emulator-5568 shell sha256sum <that path>
eca34b2f3723f9e3cd9553e73a6b97b22d0055ff3b80aa1a61762b7cfbb69895
```

Matches the required `ECA34B2F3723F9E3CD9553E73A6B97B22D0055FF3B80AA1A61762B7CF69895`.
Evidence: `hash-verification.txt`. Nothing was installed or rebuilt.

## Method / evidence

- DPAD via `adb shell input keyevent` (`19/20/21/22`, OK `23`, BACK `4`).
- Before/after each edge: `uiautomator dump` XML + `screencap` PNG, timestamped in
  `docs/devices/emulator-ott33/t59-home-nav-20261212T001039/`; consolidated rows in
  `edges.csv`, `edges2.csv`, `edges3_rail.csv`, `edges4_okback.csv`.
- 13 focusable nodes were found: `uhd_home_rail_slot_1..7`, `uhd_home_live/guide/library`,
  `uhd_home_search/radio/settings`. All 13 resource-ids were observed.
- Opening Search/Guide/Library only showed their sections (Guide: “Selecciona un canal para
  cargar su guía”); Live/streams were not activated, no provider was opened.

## Edge table (from → key → expected → observed → focus_id)

| # | from_focus | key | expected (spatial) | observed | focus_id after |
|---|---|---|---|---|---|
| 1 | `uhd_home_library` | LEFT | main_Guide | Guide focused | `uhd_home_guide` |
| 2 | `uhd_home_guide` | LEFT | main_Live | Live focused | `uhd_home_live` |
| 3 | `uhd_home_live` | DOWN | secondary under Live | Search focused | `uhd_home_search` |
| 4 | `uhd_home_search` | LEFT | secondary rail/edge | **main_Live** (skips secondary row) | `uhd_home_live` |
| 5 | `uhd_home_live` | LEFT | rail | rail Home focused | `uhd_home_rail_slot_7` |
| 6 | `uhd_home_rail_slot_7` | UP | rail slot 6 | Settings focused | `uhd_home_rail_slot_6` |
| 7 | `uhd_home_rail_slot_6` | DOWN | rail slot 7 | Home focused | `uhd_home_rail_slot_7` |
| 8 | `uhd_home_rail_slot_7` | RIGHT | main group | Live focused | `uhd_home_live` |
| 9 | `uhd_home_live` | RIGHT | main_Guide | Guide focused | `uhd_home_guide` |
| 10 | `uhd_home_guide` | OK | open Guide (settings was expected from a mis-labelled prior state) | Guide section opened (“Selecciona un canal…”) | `NO_FOCUS` |
| 11 | `NO_FOCUS` (Guide screen) | BACK | return Home + restore focus | Home shown, accessibility focus empty | `NO_FOCUS` |
| 12 | `uhd_home_settings` (secondary) | UP | rail/above | **main_Library** | `uhd_home_library` |
| 13 | `uhd_home_library` | UP | rail | rail Home | `uhd_home_rail_slot_7` |
| 14 | `uhd_home_rail_slot_7` | DOWN | rail slot 6 | **main_Live** (rail jumped to main group) | `uhd_home_live` |
| 15 | `uhd_home_live` | DOWN | secondary under Live | Search | `uhd_home_search` |
| 16 | `uhd_home_search` | RIGHT | secondary Radio | Radio | `uhd_home_radio` |
| 17 | `uhd_home_radio` | DOWN | no lower row | **no-op** (Radio stays) | `uhd_home_radio` |
| 18 | `uhd_home_radio` | RIGHT | secondary Settings | Settings | `uhd_home_settings` |
| 19 | `uhd_home_settings` | RIGHT | edge/no-op | **main_Library** (cross-group jump) | `uhd_home_library` |
| 20 | `uhd_home_library` | OK | open Library | Library section opened | `NO_FOCUS` |
| 21 | `NO_FOCUS` (Library screen) | BACK | return Home + restore focus | Home shown, focus empty | `NO_FOCUS` |
| 22 | `uhd_home_rail_slot_7` | UP | rail slot 6 | Settings | `uhd_home_rail_slot_6` |
| 23 | `uhd_home_rail_slot_6` | UP | rail slot 5 | Radio | `uhd_home_rail_slot_5` |
| 24 | `uhd_home_rail_slot_5` | UP | rail slot 4 | Library | `uhd_home_rail_slot_4` |
| 25 | `uhd_home_rail_slot_4` | UP | rail slot 3 | Guide | `uhd_home_rail_slot_3` |
| 26 | `uhd_home_rail_slot_3` | UP | rail slot 2 | Live | `uhd_home_rail_slot_2` |
| 27 | `uhd_home_rail_slot_2` | UP | rail slot 1 | Search | `uhd_home_rail_slot_1` |
| 28 | `uhd_home_rail_slot_1` | OK | open Search | Search panel opened | `uhd_home_rail_slot_1` |
| 29 | `uhd_home_rail_slot_1` | BACK | close Search, restore Search focus | Home + **Search focus restored** | `uhd_home_rail_slot_1` |
| 30 | `uhd_home_rail_slot_1` | BACK (at Home) | no-op or exit prompt | **exited to `studio.scillarium.ottnavigator`** | `NO_FOCUS` |

Focus acquisition note: after a cold launch the dump showed **no focused node**, the first
`DOWN` stayed unfocused, and the first `UP` focused secondary Settings; the app then exposed
`focused=true` normally. This is a focus-initialisation anomaly, not a missing node.

## Navigation verdict (separate from focus)

**PARTIAL / NOT PASS.** All 13 focusable nodes are present and reachable with a specific
sequence (six accesses: Live/Guide/Library + Search/Radio/Settings; rail 1–7). But the spatial
graph is inconsistent: LEFT from secondary Search jumps to main Live, DOWN from secondary
Radio is a no-op, RIGHT from secondary Settings jumps to main Library, and DOWN from rail Home
jumps to main Live. Those are real navigation defects/oddities on ECA34.

## Focus / BACK verdict (separate from navigation)

**PARTIAL / NOT PASS.**

- OK on rail Search → BACK: Home returns with Search focus restored (`uhd_home_rail_slot_1`)
  — **focus recovery works for this path**.
- OK on main Guide/Library → BACK: Home returns but accessibility reports **no focused node**
  (`NO_FOCUS`) — **focus is lost** for these paths (screenshots show the Home wallpaper;
  no focus ring reliably reported).
- BACK at Home exits the app to `studio.scillarium.ottnavigator` instead of staying/asking.

## 13-icon note and Home status

The 13 focusable nodes are all present in the XML (`uhd_home_rail_slot_1..7` +
`uhd_home_live/guide/library` + `uhd_home_search/radio/settings`), and all were reached. The
known 13-icon failure is recorded separately; **this does not make Home a PASS**. Navigation
and focus are reported as above: **Home = NOT PASS (navigation PARTIAL, focus/BACK PARTIAL)**.

## Evidence

`docs/devices/emulator-ott33/t59-home-nav-20261212T001039/`:
`hash-verification.txt`, `start.*`, `seq_*`, `seq2_*`, `rail_up_*`, `okback_*`, `final_home.*`,
and the four CSV edge files. No app build was installed; no provider/stream was opened.
