# FEATURE INVENTORY — REA phase 0 (preliminary, BLOCKED)

Audit date 2026-12-11 America/Bogota. Base commit c201102aeb12dca461905f0478b30a0b0b69f954. This is a comparison of the repository's frozen prototype with its Android settings catalogue, NOT a reconstruction of the target APK. EXISTS/FALTA/ROTO below is scoped to the named static surface, never runtime parity. Runtime evidence: N/D. No claim of 275 settings or 12 reference pages. Preserve existing FeatureInventoryTest unchanged.

Reference APK 1.6.9.4 / 23072804, package studio.scillarium.ottnavigator, minSdk 23 targetSdk 33, 74,121,056 bytes; SHA-256 BD509C0CB24B32DEAAE19C311B5537F60D5EB4C853163829F625A13D997D6854. aapt2 and ZIP inspection on LAPTOP-A80AL617 confirmed 40 .so entries / 10 unique basenames. 1.7.6.1 reference absent from identified Downloads APKs. AVD list empty; no SDK system-image source.properties found. No traversal. 1.7.3.3 / 25110201 also identified; not a substitute.

## Existing frozen prototype vs Android catalogue

| ID | Prototype section | Function | Prototype key | Android catalogue evidence | Static status | Runtime |
|---|---|---|---|---|---|---|
| INV-001 | Player | Buffer size | buffer_seconds | SettingsCatalog.kt:L67 (CHOICE); SETTINGS_TREE.md:L51 | EXISTE (declaration) | N/D |
| INV-002 | Player | Bitrate preference | bitrate_preference | Not mapped to catalog; SETTINGS_TREE.md:L52 | FALTA (catalogue mapping) | N/D |
| INV-003 | Player | Resize mode | resize_mode | SettingsCatalog.kt:L76 (INFO); SETTINGS_TREE.md:L53 | EXISTE (declaration) | N/D |
| INV-004 | Player | Decoder | codec_mode | SettingsCatalog.kt:L84 (INFO); SETTINGS_TREE.md:L54 | EXISTE (declaration) | N/D |
| INV-005 | Player | Match frame rate | auto_frame_rate | SettingsCatalog.kt:L92 (TOGGLE); SETTINGS_TREE.md:L55 | EXISTE (declaration) | N/D |
| INV-006 | Player | Retries before engine switch | retry_times | SettingsCatalog.kt:L100 (INFO); SETTINGS_TREE.md:L56 | EXISTE (declaration) | N/D |
| INV-007 | Player | Quick switch | quick_switch_ms | SettingsCatalog.kt:L108 (INFO); SETTINGS_TREE.md:L57 | EXISTE (declaration) | N/D |
| INV-008 | Player | HUD style | hud_style | SettingsCatalog.kt:L116 (INFO); SETTINGS_TREE.md:L58 | EXISTE (declaration) | N/D |
| INV-009 | Player | Menu hides after | menu_hide_seconds | SettingsCatalog.kt:L124 (INFO); SETTINGS_TREE.md:L59 | EXISTE (declaration) | N/D |
| INV-010 | Player | Audio delay | audio_delay_ms | SettingsCatalog.kt:L132 (INFO); SETTINGS_TREE.md:L60 | EXISTE (declaration) | N/D |
| INV-011 | Player | Picture in picture | pip | SettingsCatalog.kt:L140 (TOGGLE); SETTINGS_TREE.md:L61 | EXISTE (declaration) | N/D |
| INV-012 | Player | Recording | recording | SettingsCatalog.kt:L148 (TOGGLE); SETTINGS_TREE.md:L62 | EXISTE (declaration) | N/D |
| INV-013 | Lists & categories | Channel numbers | show_numbers | SettingsCatalog.kt:L156 (TOGGLE); SETTINGS_TREE.md:L68 | EXISTE (declaration) | N/D |
| INV-014 | Lists & categories | Quality badges | show_quality | SettingsCatalog.kt:L164 (TOGGLE); SETTINGS_TREE.md:L69 | EXISTE (declaration) | N/D |
| INV-015 | Lists & categories | Fold duplicates | fold_duplicates | Not mapped to catalog; SETTINGS_TREE.md:L70 | FALTA (catalogue mapping) | N/D |
| INV-016 | Lists & categories | Hide SD twins | remove_sd | SettingsCatalog.kt:L172 (TOGGLE); SETTINGS_TREE.md:L71 | EXISTE (declaration) | N/D |
| INV-017 | Lists & categories | Favourites first | favorites_first | SettingsCatalog.kt:L180 (TOGGLE); SETTINGS_TREE.md:L72 | EXISTE (declaration) | N/D |
| INV-018 | Lists & categories | Sort order | channel_sort | Not mapped to catalog; SETTINGS_TREE.md:L73 | FALTA (catalogue mapping) | N/D |
| INV-019 | Lists & categories | Merge categories | merge_categories | SettingsCatalog.kt:L188 (TOGGLE); SETTINGS_TREE.md:L74 | EXISTE (declaration) | N/D |
| INV-020 | Guide | Overlay transparency | guide_transparency | Not mapped to catalog; SETTINGS_TREE.md:L80 | FALTA (catalogue mapping) | N/D |
| INV-021 | Guide | Hours visible | guide_hours | Not mapped to catalog; SETTINGS_TREE.md:L81 | FALTA (catalogue mapping) | N/D |
| INV-022 | Guide | Catch-up | guide_catchup | SettingsCatalog.kt:L196 (TOGGLE); SETTINGS_TREE.md:L82 | EXISTE (declaration) | N/D |
| INV-023 | Quality engine (MAXQ) | Device profile | device_profile | Not mapped to catalog; SETTINGS_TREE.md:L88 | FALTA (catalogue mapping) | N/D |
| INV-024 | Quality engine (MAXQ) | Synthetic upscaling | synthetic_chain | Not mapped to catalog; SETTINGS_TREE.md:L89 | FALTA (catalogue mapping) | N/D |
| INV-025 | Quality engine (MAXQ) | Force UHD from HD | force_4k_from_hd | Not mapped to catalog; SETTINGS_TREE.md:L90 | FALTA (catalogue mapping) | N/D |
| INV-026 | Quality engine (MAXQ) | Switch floor | switch_floor | Not mapped to catalog; SETTINGS_TREE.md:L91 | FALTA (catalogue mapping) | N/D |
| INV-027 | Quality engine (MAXQ) | Hysteresis | hysteresis | Not mapped to catalog; SETTINGS_TREE.md:L92 | FALTA (catalogue mapping) | N/D |
| INV-028 | Quality engine (MAXQ) | Switches per minute | max_switches | Not mapped to catalog; SETTINGS_TREE.md:L93 | FALTA (catalogue mapping) | N/D |
| INV-029 | Quality engine (MAXQ) | Canary headroom | canary_factor | Not mapped to catalog; SETTINGS_TREE.md:L94 | FALTA (catalogue mapping) | N/D |
| INV-030 | Quality engine (MAXQ) | Pre-roll cap | preroll_max | Not mapped to catalog; SETTINGS_TREE.md:L95 | FALTA (catalogue mapping) | N/D |
| INV-031 | Quality engine (MAXQ) | Pre-roll segments | preroll_segments | Not mapped to catalog; SETTINGS_TREE.md:L96 | FALTA (catalogue mapping) | N/D |
| INV-032 | Quality director | Mode | director_mode | Not mapped to catalog; SETTINGS_TREE.md:L102 | FALTA (catalogue mapping) | N/D |
| INV-033 | Quality director | Enabled | director_enabled | Not mapped to catalog; SETTINGS_TREE.md:L103 | FALTA (catalogue mapping) | N/D |
| INV-034 | Quality director | Cadence | director_interval_ms | Not mapped to catalog; SETTINGS_TREE.md:L104 | FALTA (catalogue mapping) | N/D |
| INV-035 | Quality director | Prefer premium | always_premium | Not mapped to catalog; SETTINGS_TREE.md:L105 | FALTA (catalogue mapping) | N/D |
| INV-036 | Quality director | Model endpoint | llm_endpoint | Not mapped to catalog; SETTINGS_TREE.md:L106 | FALTA (catalogue mapping) | N/D |
| INV-037 | Quality director | Recovery notes | recovery_clean | Not mapped to catalog; SETTINGS_TREE.md:L107 | FALTA (catalogue mapping) | N/D |
| INV-038 | Device & about | Profile ceiling | - | Not mapped to catalog; SETTINGS_TREE.md:L113 | FALTA (catalogue mapping) | N/D |
| INV-039 | Device & about | HDR and audio ceiling | - | Not mapped to catalog; SETTINGS_TREE.md:L114 | FALTA (catalogue mapping) | N/D |
| INV-040 | Device & about | Thermal limit | - | Not mapped to catalog; SETTINGS_TREE.md:L115 | FALTA (catalogue mapping) | N/D |
| INV-041 | Device & about | Memory | - | Not mapped to catalog; SETTINGS_TREE.md:L116 | FALTA (catalogue mapping) | N/D |
| INV-042 | Device & about | Codecs | - | Not mapped to catalog; SETTINGS_TREE.md:L117 | FALTA (catalogue mapping) | N/D |
| INV-043 | Device & about | Provider | - | Not mapped to catalog; SETTINGS_TREE.md:L118 | FALTA (catalogue mapping) | N/D |
| INV-044 | Device & about | Channels · programmes | - | Not mapped to catalog; SETTINGS_TREE.md:L119 | FALTA (catalogue mapping) | N/D |
| INV-045 | Provider | Source | provider_source | Not mapped to catalog; SETTINGS_TREE.md:L125 | FALTA (catalogue mapping) | N/D |
| INV-046 | Home screen | Start on | start_screen | Not mapped to catalog; SETTINGS_TREE.md:L131 | FALTA (catalogue mapping) | N/D |
| INV-047 | Home screen | Sidebar width | sidebar_width | Not mapped to catalog; SETTINGS_TREE.md:L132 | FALTA (catalogue mapping) | N/D |
| INV-048 | Home screen | Hero rows | hero_rows | Not mapped to catalog; SETTINGS_TREE.md:L133 | FALTA (catalogue mapping) | N/D |
| INV-049 | Home screen | Clock | show_clock | Not mapped to catalog; SETTINGS_TREE.md:L134 | FALTA (catalogue mapping) | N/D |
| INV-050 | Visual style | Accent | accent_choice | Not mapped to catalog; SETTINGS_TREE.md:L140 | FALTA (catalogue mapping) | N/D |
| INV-051 | Visual style | Panel density | panel_density | Not mapped to catalog; SETTINGS_TREE.md:L141 | FALTA (catalogue mapping) | N/D |
| INV-052 | Visual style | Selection bar | selection_bar | Not mapped to catalog; SETTINGS_TREE.md:L142 | FALTA (catalogue mapping) | N/D |
| INV-053 | Visual style | Section counts | show_section_counts | Not mapped to catalog; SETTINGS_TREE.md:L143 | FALTA (catalogue mapping) | N/D |
| INV-054 | Controls | Key hints | key_hints | Not mapped to catalog; SETTINGS_TREE.md:L149 | FALTA (catalogue mapping) | N/D |
| INV-055 | Controls | Guide step | guide_step_min | Not mapped to catalog; SETTINGS_TREE.md:L150 | FALTA (catalogue mapping) | N/D |
| INV-056 | Controls | Number keys | number_jump | Not mapped to catalog; SETTINGS_TREE.md:L151 | FALTA (catalogue mapping) | N/D |
| INV-057 | Controls | Back returns | back_exits | Not mapped to catalog; SETTINGS_TREE.md:L152 | FALTA (catalogue mapping) | N/D |
| INV-058 | Media library | Films strand | show_vod | Not mapped to catalog; SETTINGS_TREE.md:L158 | FALTA (catalogue mapping) | N/D |
| INV-059 | Media library | Films sorted by | library_sort | Not mapped to catalog; SETTINGS_TREE.md:L159 | FALTA (catalogue mapping) | N/D |
| INV-060 | Parental | Lock settings | lock_settings | Not mapped to catalog; SETTINGS_TREE.md:L165 | FALTA (catalogue mapping) | N/D |
| INV-061 | Parental | PIN length | pin_digits | Not mapped to catalog; SETTINGS_TREE.md:L166 | FALTA (catalogue mapping) | N/D |
| INV-062 | Parental | Lock adult categories | lock_adult | Not mapped to catalog; SETTINGS_TREE.md:L167 | FALTA (catalogue mapping) | N/D |
| INV-063 | Parental | Hide unrated | unrated_hidden | Not mapped to catalog; SETTINGS_TREE.md:L168 | FALTA (catalogue mapping) | N/D |
| INV-064 | Provider data | Server | provider_host | Not mapped to catalog; SETTINGS_TREE.md:L174 | FALTA (catalogue mapping) | N/D |
| INV-065 | Provider data | Username | provider_user | Not mapped to catalog; SETTINGS_TREE.md:L175 | FALTA (catalogue mapping) | N/D |
| INV-066 | Provider data | Password | provider_pass | Not mapped to catalog; SETTINGS_TREE.md:L176 | FALTA (catalogue mapping) | N/D |
| INV-067 | Provider data | Scheme | provider_scheme | Not mapped to catalog; SETTINGS_TREE.md:L177 | FALTA (catalogue mapping) | N/D |
| INV-068 | Provider data | Port | provider_port | Not mapped to catalog; SETTINGS_TREE.md:L178 | FALTA (catalogue mapping) | N/D |
| INV-069 | Provider data | Max connections | max_connections | Not mapped to catalog; SETTINGS_TREE.md:L179 | FALTA (catalogue mapping) | N/D |
| INV-070 | Recordings | History kept | record_keep_days | Not mapped to catalog; SETTINGS_TREE.md:L185 | FALTA (catalogue mapping) | N/D |

## Additional Android catalogue rows

| ID | Section | Function | Static evidence | Status | Runtime |
|---|---|---|---|---|---|
| AND-001 | CAPABILITY_SECTION | Tunneled playback | SettingsCatalog.kt:L206, SettingsGate.TUNNELED_PLAYBACK (TOGGLE) | EXISTE (declaration) | N/D |
| AND-002 | CAPABILITY_SECTION | ML upscaling | SettingsCatalog.kt:L215, SettingsGate.ML_UPSCALING (TOGGLE) | EXISTE (declaration) | N/D |
| AND-003 | CAPABILITY_SECTION | Neural x4 chain | SettingsCatalog.kt:L224, SettingsGate.ML_CHAIN_X4 (TOGGLE) | EXISTE (declaration) | N/D |
| AND-004 | CAPABILITY_SECTION | Neural x4 model | SettingsCatalog.kt:L233, SettingsGate.ML_MODEL_REAL_ESRGAN_X4 (TOGGLE) | EXISTE (declaration) | N/D |
| AND-005 | CAPABILITY_SECTION | CAS sharpen | SettingsCatalog.kt:L242, SettingsGate.SHARPEN_CHAIN_CAS (TOGGLE) | EXISTE (declaration) | N/D |
| AND-006 | CAPABILITY_SECTION | RCAS sharpen | SettingsCatalog.kt:L251, SettingsGate.SHARPEN_CHAIN_RCAS (TOGGLE) | EXISTE (declaration) | N/D |
| AND-007 | CAPABILITY_SECTION | HDR10 output | SettingsCatalog.kt:L260, SettingsGate.HDR10_OUTPUT (TOGGLE) | EXISTE (declaration) | N/D |
| AND-008 | CAPABILITY_SECTION | HLG output | SettingsCatalog.kt:L269, SettingsGate.HLG_OUTPUT (TOGGLE) | EXISTE (declaration) | N/D |
| AND-009 | CAPABILITY_SECTION | Dolby Vision output | SettingsCatalog.kt:L278, SettingsGate.DOLBY_VISION_OUTPUT (TOGGLE) | EXISTE (declaration) | N/D |
| AND-010 | CAPABILITY_SECTION | HEVC Main10 | SettingsCatalog.kt:L287, SettingsGate.HEVC_MAIN10 (TOGGLE) | EXISTE (declaration) | N/D |
| AND-011 | CAPABILITY_SECTION | AV1 decode | SettingsCatalog.kt:L296, SettingsGate.AV1_DECODE (TOGGLE) | EXISTE (declaration) | N/D |
| AND-012 | CAPABILITY_SECTION | AC3 passthrough | SettingsCatalog.kt:L305, SettingsGate.AUDIO_PASSTHROUGH_AC3 (TOGGLE) | EXISTE (declaration) | N/D |
| AND-013 | CAPABILITY_SECTION | E-AC3 passthrough | SettingsCatalog.kt:L314, SettingsGate.AUDIO_PASSTHROUGH_EAC3 (TOGGLE) | EXISTE (declaration) | N/D |
| AND-014 | CAPABILITY_SECTION | Atmos passthrough | SettingsCatalog.kt:L323, SettingsGate.AUDIO_PASSTHROUGH_ATMOS (TOGGLE) | EXISTE (declaration) | N/D |
| AND-015 | CAPABILITY_SECTION | Multiview | SettingsCatalog.kt:L332, SettingsGate.MULTIVIEW (TOGGLE) | EXISTE (declaration) | N/D |
| AND-016 | CAPABILITY_SECTION | Picture-in-picture gate | SettingsCatalog.kt:L341, SettingsGate.PICTURE_IN_PICTURE (TOGGLE) | EXISTE (declaration) | N/D |
| AND-017 | CAPABILITY_SECTION | Native 4K | SettingsCatalog.kt:L350, SettingsGate.RESOLUTION_4K (TOGGLE) | EXISTE (declaration) | N/D |
| AND-018 | CAPABILITY_SECTION | SR upscale to 4K | SettingsCatalog.kt:L359, SettingsGate.UPSCALE_TO_4K (TOGGLE) | EXISTE (declaration) | N/D |
| AND-019 | CAPABILITY_SECTION | 6K | SettingsCatalog.kt:L368, SettingsGate.RESOLUTION_6K (TOGGLE) | EXISTE (declaration) | N/D |
| AND-020 | CAPABILITY_SECTION | KEY_OPERATING_RATE | SettingsCatalog.kt:L377, SettingsGate.OPERATING_RATE (TOGGLE) | EXISTE (declaration) | N/D |
| AND-021 | CAPABILITY_SECTION | GMS MediaSession | SettingsCatalog.kt:L386, SettingsGate.CAST_MEDIA_SESSION (TOGGLE) | EXISTE (declaration) | N/D |
| AND-022 | DEVICE_SECTION | Decoder instances | SettingsCatalog.kt:L397, decoder_instances (INFO) | EXISTE (declaration) | N/D |

## Baseline result

Prototype: 5 screens, 14 sections, 70 rows, 63 settings. Android catalogue: 39 declarations in 3 sections; 17 prototype rows mapped by exact key or label. Mapping is lexical, not functional proof. Do not count unmapped rows as missing application functionality without checking other screens and runtime. No runtime rows certified. The existing FeatureInventoryTest is aggregate shape/type checking, not one executable behavioral test per APK feature. A complete runtime inventory requires captures for each page of 1.6.9.4 AND 1.7.6.1 plus per-feature tests and evidence IDs. Phase 0 remains BLOCKED.

## 2026-12-11 source acquisition update — scope corrected
Exact official 1.7.6.1 (26110708) APK now acquired and signature-verified; see REA_SOURCE.md. Earlier missing-APK statement is historical. The 70 prototype rows and 39 Android catalogue declarations above are STATIC mapping, not a 1.7.6.1 feature inventory. INV/AND IDs identify those static observations only, not APK runtime receipts. All target runtime controls/defaults/effects remain UNKNOWN. Resource table has 1,713 string IDs, not 275 preferences or a visible-control count. No runtime page traversal yet. REA-0 remains OPEN.
