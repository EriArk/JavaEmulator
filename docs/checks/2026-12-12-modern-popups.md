# Modern menus and prompts

2026-12-12 • Unreleased Android source and local combined tester. No distribution, update feed or website changes.

## Scope

- The Modern Library menu and shared in-game dialog follow the home accent. The popup uses the user accent where it is legible. Close, back and exit have different outline symbols. A focused control has a full outline. A selected list item retains a check when focus moves elsewhere.
- The common popup styling covers menu actions, picture choices, presets, toggles, sliders, trial decisions, profile prompts and the buttons and headings of shared AppCompat alerts. Custom dialog bodies, full-screen editors and game-owned interfaces remain independent.
- The main process supplies the selected interface layout alongside the palette to engine processes. Classic keeps the previous dialog surfaces. No change to menu actions, placement rules, artwork sizing or game controls.

## Checks

![TileTwins pause menu before and after, picture settings and exit confirmation](../../screenshots/development/2026-12-12-modern-popups/tiletwins.webp)

The installed DoJa / i-mode game TileTwins was opened on Retroid Pocket Classic. The native game toolbar opened the menu. D-pad and A opened picture settings, B returned to the selected row and Resume returned control to the board. No saved game options were changed. The game was reopened on the final tester. This was a menu smoke test with Android-injected touch and controller events, not full game or physical button acceptance.

![Shared menu test fixture in Lavender, Midnight, Porcelain and Classic](../../screenshots/development/2026-12-12-modern-popups/menus.webp)

The comparison panel uses the real shared menu on a Settings test host with a sample title. It does not show a running CloudSort session. The opt-in ModernPopupTest (argument `popupProof`) checks menu focus, display navigation, the confirmation page and appearance transfer. The first portrait run opened a dialog before Android recreated the Settings host. After waiting for a stable host and checking window focus before input, the test captured eight views at each of 1240×1080, 800×1600, 960×960 and 1600×900. Display overrides were on the same handheld. The other checks covered controller return focus, trial buttons, large text, touch back, error recovery and slider input. The captures use Russian. Other languages and individual engine menus were not exhaustively checked.

Local evidence on Data

- Build, signature and sampled saves — `build/test-runs/20261212-233941-b2z7bp_l/evidence`
- Instrumentation and captures — `build/test-runs/20261212-234157-e671wzsm/evidence`
- Handheld captures, relaunch record and preference comparison — `build/checks/popup12/evidence`
