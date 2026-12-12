# Appearance choices on Retroid Pocket Classic

2026-12-12 • Unreleased Android source and a local combined tester. No new public package, private download or announcement.

## What changes

Settings → Appearance → Color palette keeps the existing palette keys and adds Lavender, Midnight and Porcelain. Brightness remains independent. The original concepts correspond to dark Lavender, dark Midnight and light Porcelain. Each also has a complementary brightness variant. A custom accent still overrides the palette accent.

Modern uses a thumbnail grid. Palette samples use the saved background and strength. Background samples use the current palette and a fixed preview intensity so the patterns can be compared even when intensity is zero. The check marks the saved choice, while the border tracks controller focus. Changing a palette does not write a layout, brightness or background preference. Classic retains its existing navigation, layout and radio list. Its Classic palette remains a separate choice.

The Modern Library and Archive share the new card treatment. The Archive uses fine-line icons, joined rows for Midnight and pastel icon backgrounds for Porcelain. Museum pages receive the palette colors through the existing bridge. No changes to tour copy, guest artwork or game controls.

## Evidence

![Lavender, Midnight, Porcelain and the Modern picker](../../screenshots/development/2026-12-12-visual-themes/themes.webp)
![Background choices and the Classic Archive](../../screenshots/development/2026-12-12-visual-themes/backgrounds-classic.webp)

The pictures show the Russian UI on the handheld at its normal resolution. The other sizes used Android display overrides on the same device. No second device or physical gamepad was involved.

- The first pass switched from AMOLED to Lavender by injected touch, then used D-pad and A events to select Midnight. The saved check and cursor were distinct. Rain was visible in Library and Museum. Switching to Classic kept the palette and rain settings but left stale Modern rows on the current page. The follow-up refreshes the page after the layout preference is saved. Injected taps on the updated tester switched to Classic and back. Both headers and the background controls changed immediately. Original appearance preferences were restored and compared.
- The opt-in Android test `ThemePreviewTest` (argument `themeProof`) captures the Archive in all three palettes, Classic and both grids. It checks B dismissal and switches to Classic and back while verifying background visibility and palette retention. Screens were inspected at 1240×1080, 800×1600, 960×960 and 1600×900.
- `VisualPolishTest` checked text contrast and drawable states in both brightness modes. `MenuBackdropTest` checked the seven backgrounds at different strengths, including zero. `SettingsResourcesTest` checked resource references, localized arrays and fallback. Individual translations were not all visually reviewed.
- An in-place combined tester update retained the library and the eleven sampled save hashes. No guest gameplay or public APK verification was performed.

Local Data runs (ignored, no APKs in Git)

- Build and save comparison — `build/test-runs/20261212-231103-ngy8vum_/evidence`
- Instrumentation and captures — `build/test-runs/20261212-231301-phvvrkjc/evidence`
- Additional UI captures — `build/checks/visual12/evidence`
