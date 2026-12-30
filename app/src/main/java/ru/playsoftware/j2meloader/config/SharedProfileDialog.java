/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.config;

import ru.playsoftware.j2meloader.input.TouchDeck;
import ru.playsoftware.j2meloader.input.PlatformControls;
import ru.playsoftware.j2meloader.input.LegacyKeypadEditor;

import android.content.Context;
import android.widget.EditText;
import ru.playsoftware.j2meloader.ui.MenuPrompt;
import java.io.File;
import java.util.*;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.input.GameMenuDialog;

/** Shared profile management and per-game inheritance use the existing controls editor. */
public final class SharedProfileDialog {
    private final SharedProfiles.Store store;
    private final Context context;
    private final File root;
    private final GameMenuDialog menu;
    private final ProfileModel game;
    private Runnable done, editGame;
    private SharedProfiles.Catalog catalog;
    private final Set<String> pending = new HashSet<>();
    private List<File> prepared = new ArrayList<>();
    private final Map<String,Integer> usages = new HashMap<>();
    private boolean busy;
    private int platformChoice;
    private boolean sourceSelected;
    static final String[] ENGINES = {"", "dingoo", "gp32", "piece", "gizmondo", "cybiko", "palm", "palm-classic", "portfolio", "pocketpc", "flash", "webos", "webos-pdk", "firefox", "wipi", "kaios", "iphone", "arduboy", "gamebuino", "pokitto", "epoch", "thumby", "thumby_color", "espboy", "tizen", "makecode", "microvision", "brick", "tamagotchi", "gamewatch", "tigerlcd", "rzone", "brew", "zeebo", "gp2x", "wiz", "caanoo", "gnex", "blackberry", "pmb887x", "nokiageos", "maemo", "meego", "sailfish", "wp7", "bada", "hiptop", "picosystem", "snowfish", "mythroad", "coolbar", "exen", "lavax", "spmp8000", "leapster", "vsmile", "gamecom", "playdate", "pewpew", "picopad", "psion", "newton", "zodiac", "bbk", "wqx", "zaurus", "didj", "explorer", "bb10", "gamebuinometa", "tinyarcade", "adobeflash", "casio", "prizm", "motoezx", "motomagx", "nspire", "zune", "gamewatch-ball", "microvision-sprblock"};
    private String[] buttonSets() {
        return new String[]{menu.text(R.string.edit_phone), "Dingoo", "GP32", menu.text(R.string.edit_two), "Gizmondo",
                "Cybiko", menu.text(R.string.edit_palm_nav), menu.text(R.string.edit_palm_page), "Atari Portfolio", "Pocket PC",
                "Flash", "webOS", "webOS PDK", "Firefox OS", "WIPI / SKVM",
                "KaiOS / MRE", "iPhone OS", "Arduboy / FX", "Gamebuino Classic", "Pokitto",
                "Epoch Game Pocket Computer", "Thumby", "Thumby Color", "ESPboy", "Tizen Mobile",
                "MakeCode Arcade", "Microvision", "Brick Game", "Tamagotchi", "Game & Watch",
                "Tiger LCD", "Tiger R-Zone", "Qualcomm BREW", "Zeebo", "GP2X",
                "GP2X Wiz", "Caanoo", "GVM / GNEX", "BlackBerry OS", "Siemens",
                "Nokia Communicator", "Maemo", "Harmattan", "Sailfish", "Windows Phone",
                "Samsung bada", "Danger Hiptop", "PicoSystem", "SnowFish / STEP", "Mythroad / Sky-Mobi MRP",
                "Coolbar / CBE", "In-Fusio ExEn", "LavaX", "Letcool / SPMP8000", "Leapster",
                "V.Smile Pocket", "Tiger Game.com", "Playdate", "PewPew / Lite", "PicoPad",
                "Psion", "Apple Newton", "Tapwave Zodiac", "BBK A-Series", "Wenquxing NC1020",
                "Sharp Zaurus", "LeapFrog Didj", "Leapster Explorer", "BlackBerry 10", "Gamebuino META",
                "Tiny Arcade", "Adobe Flash", "Casio fx-9860G", "Casio Prizm / fx-CG", "Motorola MotoEZX",
                "Motorola MotoMAGX", "TI-Nspire", "Microsoft Zune HD", "Game & Watch · Ball", "Microvision · Super Block Buster"};
    }
    private SharedProfileDialog(Context context, ProfileModel game, Runnable done, SharedProfiles.Store store) {
        this.store=store;
        this.context=context;this.game=game;this.done=done;root=SharedProfiles.root(game);
        int section = store == SharedProfiles.GRAPHICS ? R.string.profile_video
                : store == SharedProfiles.PHYSICAL ? R.string.profile_pad : R.string.profile_touch;
        menu=new GameMenuDialog(context,context.getString(section));menu.useEdgePanel();
        menu.setOnDismissListener(d->{if(this.done!=null)this.done.run();});
    }
    public static GameMenuDialog show(Context c,ProfileModel game,Runnable done){
        return show(c,game,done,SharedProfiles.CONTROLS);
    }
    public static GameMenuDialog show(Context c,ProfileModel game,Runnable done,SharedProfiles.Store store){
        return show(c, game, done, store, done);
    }
    static GameMenuDialog show(Context c, ProfileModel game, Runnable done, SharedProfiles.Store store, Runnable editGame) {
        SharedProfileDialog ui=new SharedProfileDialog(c,game,done,store);
        ui.editGame = editGame;
        ui.menu.show();
        ui.run(c.getString(R.string.shared_profiles_loading),()->{ui.catalog=store.read(ui.root);if(game==null)ui.refreshGames();},()->{
            if(game!=null)store.capture(game);
            if(game==null)ui.home();else ui.game();
        });
        return ui.menu;
    }
    /** Open the actual setting without applying a preset or creating a profile. */
    public static void search(Context context, SharedProfiles.Store store, int target) {
        SharedProfileDialog ui = new SharedProfileDialog(context, null, null, store);
        ui.menu.show();
        ui.run(context.getString(R.string.shared_profiles_loading), () -> {
            ui.catalog = store.read(ui.root);
            ui.refreshGames();
        }, () -> {
            if (target == R.string.game_phone_resolution || target == R.string.template_import) {
                ui.home();
                if (target == R.string.template_import) {
                    LayoutExchange.open(context, t -> { if (ui.menu.isShowing()) ui.imported(t, ui::home); });
                } else ui.resolution();
                return;
            }
            ui.searchTarget = target;
            ui.edit(null);
        });
    }

    private int searchTarget;

    private interface Work { void run() throws Exception; }
    private void run(String label,Work work,Runnable next){
        if(busy)return;busy=true;menu.page(label);menu.message(context.getString(R.string.shared_profiles_wait));
        new Thread(()->{
            Exception failure=null;try{work.run();}catch(Exception e){failure=e;}
            Exception result=failure;
            new android.os.Handler(android.os.Looper.getMainLooper()).post(()->{
                busy=false;if(!menu.isShowing())return;
                if(result==null)next.run();else {menu.page(context.getString(R.string.settings_profiles));error(result);menu.setBackAction(menu::dismiss);}
            });
        },"shared-profiles").start();
    }
    private void refreshGames(){
        prepared=SharedProfiles.gameConfigs(root);usages.clear();
        for(File dir:prepared){ProfileModel p=ProfilesManager.loadConfig(dir);if(p!=null)usages.put(store.profileId(p),usages.getOrDefault(store.profileId(p),0)+1);}
    }
    private void action(String label,Runnable action){menu.action(label,R.drawable.ic_baseline_tune_24,action);}
    private void error(Exception e){menu.message(menu.text(R.string.manage_save_error) + "\n" + e.getMessage());}
    private boolean save(){try{store.write(root,catalog);return true;}catch(Exception e){error(e);return false;}}
    public static void receive(android.app.Activity c,TouchTemplate t) {
        SharedProfileDialog ui=new SharedProfileDialog(c,null,c::finish,SharedProfiles.CONTROLS);
        ui.menu.show();
        ui.run(c.getString(R.string.shared_profiles_loading),()->ui.catalog=ui.store.read(ui.root),
                () -> ui.imported(t,ui.menu::dismiss));
    }

    private void incoming(Runnable back) {
        menu.action(menu.text(R.string.template_import),R.drawable.ic_add_preset,() ->
                LayoutExchange.open(context,t -> { if (menu.isShowing()) imported(t,back); }));
    }

    private void imported(TouchTemplate t,Runnable back) {
        menu.page(t.name);
        menu.message(menu.text(R.string.template_from,buttonSets()[variant(t.controlSet)]));
        if (game!=null) action(menu.text(R.string.template_use),()->applyTemplate(t));
        action(menu.text(R.string.template_copy),()->editCopy(t,back));
        action(menu.text(R.string.template_save),()->saveCopy(t.name,t.source,back));
        menu.setBackAction(back);
        // Start with a detached preview. Back returns to the original file's options.
        if (game==null) editCopy(t,back);
    }

    private void saveCopy(String title, ProfileModel draft, Runnable back) {
        String base=title.length()>56 ? title.substring(0,56) : title;
        Set<String> names=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (SharedProfiles.Entry item:catalog.profiles) names.add(item.name);
        String initial=title;
        for (int n=2;names.contains(initial);n++) initial=base+" ("+n+")";
        name(menu.text(R.string.template_save),initial,n -> {
            SharedProfiles.Entry added;
            synchronized (store) {
                SharedProfiles.Catalog current=store.read(root);
                for (SharedProfiles.Entry item:current.profiles)
                    if (item.name.equalsIgnoreCase(n.trim())) throw new IllegalArgumentException(menu.text(R.string.manage_taken));
                if (n.trim().isEmpty() || n.trim().length()>64) throw new IllegalArgumentException(menu.text(R.string.manage_length));
                added=store.create(current,n,store.layoutValues(draft));
                added.controlSet=TouchTemplate.engine(draft.platformControls);
                try { store.write(root,current); }
                catch (java.io.IOException e) { throw new java.io.IOException(menu.text(R.string.template_storage),e); }
                catalog=current;
            }
            // External imports have no game index. Return to the document provider
            // instead of offering management actions with an empty list of linked games.
            savedLayout(added,back);
        });
    }

    private void savedLayout(SharedProfiles.Entry entry, Runnable back) {
        menu.page(menu.text(R.string.layout_saved_name,entry.name));
        defaultAction(entry,back);
        action(menu.text(R.string.pause_done),back);
        menu.setBackAction(back);
    }

    private String defaultLabel() {
        SharedProfiles.Entry selected = store.touchDefault(catalog);
        String label = menu.text(R.string.shared_profiles_default);
        return selected == null ? label : label + " · " + selected.name;
    }

    private void chooseDefault(Runnable back) {
        menu.page(menu.text(R.string.layout_default));
        menu.message(menu.text(R.string.layout_default_help));
        if (store.touchDefault(catalog) != null)
            action(menu.text(R.string.layout_default_clear),() -> changeDefault(null,null,back));
        for (SharedProfiles.Entry entry : catalog.profiles) {
            boolean current = entry == store.touchDefault(catalog);
            menu.selectionAction(entry.name,current,() -> {
                if (current) back.run();
                else withSource(entry,() -> chooseDefault(back),t -> changeDefault(entry,t.controlSet,back));
            });
        }
        if (catalog.profiles.isEmpty()) menu.message(menu.text(R.string.layout_default_empty));
        menu.setBackAction(back);
    }

    private void defaultAction(SharedProfiles.Entry entry, Runnable back) {
        if (entry == store.touchDefault(catalog))
            action(menu.text(R.string.layout_default_clear),() -> changeDefault(null,null,back));
        else action(menu.text(R.string.layout_default_use),() ->
                withSource(entry,back,t -> changeDefault(entry,t.controlSet,back)));
    }

    private void changeDefault(SharedProfiles.Entry entry, String source, Runnable back) {
        String title = entry == null ? menu.text(R.string.layout_default_clear)
                : menu.text(R.string.layout_default_name,entry.name);
        confirm(title,menu.text(R.string.layout_default_help),() -> {
            try {
                synchronized (store) {
                    SharedProfiles.Catalog current = store.read(root);
                    SharedProfiles.Entry selected = entry == null ? null : store.find(current,entry.id);
                    if (entry != null && !entry.sameDefinition(selected))
                        throw new java.io.IOException(menu.text(R.string.layout_default_changed));
                    store.selectTouchDefault(current,selected,source);
                    store.write(root,current);
                    catalog = current;
                }
                android.widget.Toast.makeText(context,defaultLabel(),android.widget.Toast.LENGTH_LONG).show();
                back.run();
            } catch (Exception e) { error(e); }
        });
    }

    private static int variant(String engine) {
        if ("phone".equals(engine)) return 0;
        for (int i=1; i<ENGINES.length; i++) if (ENGINES[i].equals(engine)) return i;
        throw new IllegalArgumentException("Unknown controls");
    }

    private void withSource(SharedProfiles.Entry entry, Runnable back,
                            java.util.function.Consumer<TouchTemplate> action) {
        ProfileModel source = store.editor(catalog,entry.id);
        List<String> choices = TouchTemplate.sources(entry.controlSet, source);
        java.util.function.Consumer<String> resume = id -> {
            source.platformControls = PlatformControls.forEngine(id);
            action.accept(new TouchTemplate(entry.name,source));
        };
        if (choices.size() == 1) {
            resume.accept(choices.get(0));
            return;
        }
        menu.page(entry.name);
        menu.message(menu.text(R.string.template_source));
        String[] names = buttonSets();
        for (String id : choices) action(names[variant(id)], () -> {
            back.run();
            resume.accept(id);
        });
        menu.setBackAction(back);
    }

    private boolean editorLayouts;

    public static void layouts(Context context, ProfileModel draft, Runnable done) {
        SharedProfileDialog ui=new SharedProfileDialog(context,draft,done,SharedProfiles.CONTROLS);
        ui.editorLayouts=true;
        ui.menu.show();
        ui.run(context.getString(R.string.shared_profiles_loading),
                ()->ui.catalog=ui.store.read(ui.root),ui::templates);
    }

    private void templates() {
        menu.page(menu.text(R.string.template_use));
        if (editorLayouts) {
            action(menu.text(R.string.template_save),()->saveCopy(menu.text(R.string.controls_layout),game,this::templates));
            outgoing(()->new TouchTemplate(menu.text(R.string.controls_layout),game));
        }
        action(menu.text(R.string.layout_default),() -> chooseDefault(this::templates));
        incoming(this::templates);
        for (SharedProfiles.Entry e : catalog.profiles)
            action(e.name, () -> withSource(e, this::templates, this::applyTemplate));
        menu.setBackAction(editorLayouts ? menu::dismiss : this::game);
    }

    private void variants(SharedProfiles.Entry e, Runnable back) {
        menu.page(e.name);
        Runnable here = () -> variants(e,back);
        if (game != null) action(menu.text(R.string.template_use), () -> withSource(e,here,this::applyTemplate));
        action(menu.text(R.string.template_copy), () -> withSource(e,here,t -> editCopy(t,this::home)));
        action(menu.text(R.string.template_export), () -> withSource(e,here,t -> LayoutExchange.export(context,t,false)));
        action(menu.text(R.string.template_share), () -> withSource(e,here,t -> LayoutExchange.export(context,t,true)));
        menu.setBackAction(back);
    }

    private void outgoing(java.util.function.Supplier<TouchTemplate> source) {
        action(menu.text(R.string.template_export),()->LayoutExchange.export(context,source.get(),false));
        action(menu.text(R.string.template_share),()->LayoutExchange.export(context,source.get(),true));
    }

    private void editCopy(TouchTemplate t, Runnable back) {
        ProfileModel copy=ProfilesManager.copy(t.source);
        preview(copy,false,R.string.layout_save_as,()->saveCopy(t.name,copy,back));
    }

    private void applyTemplate(TouchTemplate t) {
        if (!t.supports(game)) {
            menu.message(menu.text(R.string.template_incompatible));
            action(menu.text(R.string.template_save),()->saveCopy(t.name,t.source,this::templates));
            return;
        }
        ProfileModel copy=t.draft(game);
        if (editorLayouts) {
            confirm(menu.text(R.string.template_use),menu.text(R.string.template_replace),()-> {
                TouchTemplate.apply(copy,game);
                menu.dismiss();
            });
            return;
        }
        preview(copy,!t.compatible(game),R.string.template_apply,()-> {
            Runnable use=()->{
                TouchTemplate.apply(copy,game);
                android.widget.Toast.makeText(context,R.string.layout_game_save_hint,android.widget.Toast.LENGTH_LONG).show();
                menu.dismiss();
            };
            boolean overrides=Arrays.stream(TouchTemplate.FIELDS).anyMatch(k -> store.overrides(game).has(k));
            if (overrides || !t.compatible(game))
                confirm(menu.text(R.string.template_use),menu.text(overrides ? R.string.template_overrides : R.string.template_replace),use);
            else use.run();
        });
    }

    private void preview(ProfileModel copy,boolean adapting,int label,Runnable accept) {
        if (copy.usesSharedKeypad()) new LegacyKeypadEditor(context,copy,accept).show();
        else new ru.playsoftware.j2meloader.input.TouchLayoutEditor(context,copy,accept).assignButtons(adapting).acceptLabel(label).show();
    }

    private void resolution() {
        JavaScreen.pick(context, null, catalog.javaMeWidth, catalog.javaMeHeight, (w, h) -> {
                        int oldWidth = catalog.javaMeWidth, oldHeight = catalog.javaMeHeight;
                        catalog.javaMeWidth = w;
                        catalog.javaMeHeight = h;
                        if (save()) { home(); return true; }
                        catalog.javaMeWidth = oldWidth;
                        catalog.javaMeHeight = oldHeight;
                        return false;
                    });
    }

    private void home(){
        menu.page(context.getString(R.string.settings_profiles));
        if (store.graphics) {
            String size = JavaScreen.valid(catalog.javaMeWidth, catalog.javaMeHeight)
                    ? JavaScreen.size(catalog.javaMeWidth, catalog.javaMeHeight) : menu.text(R.string.pref_orientation_auto);
            menu.action(menu.text(R.string.phone_screen) + " · " + size, R.drawable.ic_quick_size, this::resolution);
        }
        if (store==SharedProfiles.CONTROLS) incoming(this::home);
        if (store == SharedProfiles.CONTROLS)
            menu.primaryAction(menu.text(R.string.layout_default) + " · " +
                    (store.touchDefault(catalog) == null ? menu.text(R.string.layout_default_off) : store.touchDefault(catalog).name),
                    R.drawable.ic_setting_default,() -> chooseDefault(this::home));
        menu.action(menu.text(store.touchDefault(catalog) == null ? R.string.shared_profiles_default : R.string.layout_fallback),
                R.drawable.ic_setting_default, () -> edit(null));
        for(SharedProfiles.Entry e:catalog.profiles)action(e.name,()->details(e));
        String create = menu.text(R.string.add_profile_description);
        int button = store == SharedProfiles.CONTROLS ? R.string.edit : R.string.library_save;
        menu.action(create, R.drawable.ic_add_preset, () -> name(create, "", button, n -> {
            SharedProfiles.Entry created = store.create(catalog,n,new com.google.gson.JsonObject());
            if (store == SharedProfiles.CONTROLS) {
                catalog.profiles.remove(created);
                edit(created);
            } else {
                try { store.write(root,catalog); } catch (Exception ex) { catalog.profiles.remove(created); throw ex; }
                home();
            }
        }));
        if(game!=null)createFromGame(this::home);
        action(context.getString(R.string.shared_profiles_assign),this::bulk);
        menu.message(context.getString(R.string.shared_profiles_help));
        menu.setBackAction(game==null?menu::dismiss:this::game);
    }
    private void createFromGame(Runnable back) {
        boolean raw = store == SharedProfiles.CONTROLS && (Objects.equals(game.touchLayout, TouchDeck.LEGACY)
                || game.touchLayout == null && game.dir != null && new File(game.dir, Config.MIDLET_KEY_LAYOUT_FILE).isFile());
        menu.action(raw ? menu.text(R.string.save_profile) + " · " + menu.text(R.string.game_legacy_controls) : menu.text(R.string.editor_from_game), R.drawable.ic_add_preset, () -> name(context.getString(R.string.add_profile_description), "", n -> {
            ProfileModel source = ProfilesManager.copy(game);
            if (raw) {
                source.legacyKeypad = LegacyKeypadEditor.capture(source);
                source.touchLayout = TouchDeck.SHARED_LEGACY;
            }
            SharedProfiles.Entry entry = store.create(catalog, n, store.profileValues(source));
            if (store==SharedProfiles.CONTROLS) entry.controlSet=TouchTemplate.engine(source.platformControls);
            try { store.write(root, catalog); } catch (Exception error) { catalog.profiles.remove(entry); throw error; }
            if (store == SharedProfiles.CONTROLS) savedLayout(entry,back); else back.run();
        }));
    }
    static int titleFor(SharedProfiles.Store store) {
        return store.graphics ? R.string.editor_graphics : store.physical ? R.string.editor_pad : R.string.editor_touch;
    }

    private String fieldLabel(int index) {
        switch (store.FIELDS[index]) {
            case "touchLayout": return menu.text(R.string.game_touch_layout);
            case "touchKeypadOverlay": return menu.text(R.string.game_keypad_placement);
            case "touchSize": return menu.text(R.string.game_button_size);
            case "touchTheme": return menu.text(R.string.game_button_theme);
            case "touchOpacity": return menu.text(R.string.touch_button_opacity);
            case "touchPortraitReach": return menu.text(R.string.game_portrait_position);
            case "touchLandscapeReach": return menu.text(R.string.game_landscape_position);
            case "touchPlacements": return menu.text(R.string.controls_position);
            case "touchChords": return menu.text(R.string.template_combo);
            case "touchGamepadMappings": return menu.text(R.string.touch_mapping_tab);
            case "extraTouchButtons": return menu.text(R.string.edit_extra_button);
            case "TouchVisibility": return menu.text(R.string.game_touch_visibility);
            case "VirtualKeyboardFeedback": return menu.text(R.string.game_feedback);
            case "platformTouchMappings": return menu.text(R.string.edit_platform_buttons);
            case "compactGameBar": return menu.text(R.string.compact_game_bar);
            case "splitDpadLeft": return menu.text(R.string.split_dpad_left);
            case "touchLeftStick": return menu.text(R.string.edit_round);
            case "touchRightStick": return menu.text(R.string.edit_virtual_right);
            case "touchGamepadOverlay": return menu.text(R.string.profile_pad) + " · " + menu.text(R.string.controls_position);
            case "touchLeftDeadZone": return menu.text(R.string.edit_dead, menu.text(R.string.controls_left_stick));
            case "touchRightDeadZone": return menu.text(R.string.edit_dead, menu.text(R.string.controls_right_stick));
            case "legacyKeypad": return menu.text(R.string.edit_legacy);
            case "buttonGeometry": return menu.text(R.string.edit_single) + " · " + menu.text(R.string.controls_position);
            case "forcePhoneKeypad": return menu.text(R.string.edit_phone);
            case "minimalTouchStyle": return menu.text(R.string.game_button_style);
            case "dockGameBar": return menu.text(R.string.compact_game_bar) + " · " + menu.text(R.string.controls_position);
            case "ScreenScaleType": return menu.text(R.string.game_picture_size);
            case "ScreenScaleRatio": return menu.text(R.string.quick_settings_scale);
            case "ScreenGravity": return menu.text(R.string.pref_screen_gravity);
            case "ScreenRotation": return menu.text(R.string.game_rotation);
            case "Orientation": return menu.text(R.string.game_orientation);
            case "ScreenBackgroundColor": return menu.text(R.string.editor_color);
            case "ScreenFilter": return menu.text(R.string.game_smoothing);
            case "RetroShader": return menu.text(R.string.game_image_preset);
            case "FsrUpscaling": return menu.text(R.string.game_fsr);
            case "FsrSharpness": return menu.text(R.string.game_sharpness);
            case "FrameInterpolation": return menu.text(R.string.game_interpolation);
            case "ScreenEffect": return menu.text(R.string.game_screen_effect);
            case "ScreenEffectIntensity": return menu.text(R.string.game_effect_intensity);
            case "ScreenshotWithEffect": return menu.text(R.string.game_screenshot_image);
            case "MophunCaptureEnhanced": return "Mophun · " + menu.text(R.string.game_capture_image);
            case "KeyMappings": return menu.text(R.string.game_controller_mapping);
            case "PlaydateCrankStick": return menu.text(R.string.edit_crank);
            default: return store.LABELS[index];
        }
    }

    private void game(){
        if (editorLayouts) { templates(); return; }
        menu.page(menu.text(titleFor(store)));
        SharedProfiles.Entry selected=store.find(catalog,store.profileId(game));
        String base = selected == null ? defaultLabel() : selected.name;
        int count = 0;
        for (int i = 0; i < store.FIELDS.length; i++) {
            if (visibleField(i) && store.overrides(game).has(store.FIELDS[i])) count++;
        }
        menu.primaryAction(menu.text(R.string.editor_base) + " · " + base, R.drawable.ic_baseline_tune_24, () -> {
            menu.page(menu.text(R.string.editor_base));
            menu.selectionAction(defaultLabel(),store.profileId(game)==null,()->{store.assign(game,null,catalog);game();});
            for(SharedProfiles.Entry e:catalog.profiles)menu.selectionAction(e.name,e.id.equals(store.profileId(game)),()->{store.assign(game,e.id,catalog);game();});
            menu.message(menu.text(R.string.editor_keep));menu.setBackAction(this::game);
        });
        if (editGame != null) menu.action(menu.text(R.string.phone_edit), store.graphics ? R.drawable.ic_quick_size
                : store.physical ? R.drawable.ic_modern_pad : R.drawable.ic_action_keyboard, () -> {
            done = editGame;
            menu.dismiss();
        });
        menu.action(menu.text(R.string.setup_fields, count), R.drawable.ic_library_list, () -> {
            menu.page(menu.text(titleFor(store)) + " · " + base);
            fields(selected == null ? store.touchDefault(catalog) : selected);
            menu.setBackAction(this::game);
        });
        if (store==SharedProfiles.CONTROLS) {
            action(menu.text(R.string.template_use),this::templates);
            outgoing(()->new TouchTemplate(menu.text(R.string.controls_layout),game));
        }
        if (count > 0) menu.action(menu.text(R.string.editor_reset), R.drawable.ic_restore, () -> confirm(menu.text(R.string.editor_reset),
                menu.text(R.string.editor_reset_help), () -> { store.clear(game, null, catalog); game(); }));
        createFromGame(this::game);
        if (store == SharedProfiles.CONTROLS && store.editor(catalog, store.profileId(game)).usesSharedKeypad()
                && (store.overrides(game).has("touchLayout") || store.overrides(game).has("legacyKeypad"))) {
            action(menu.text(R.string.editor_from_pad), () -> {
                store.clear(game, "touchLayout", catalog);
                store.clear(game, "legacyKeypad", catalog);
                game();
            });
        }
        menu.action(menu.text(R.string.settings_profiles), R.drawable.ic_popup_settings, () ->
                run(menu.text(R.string.shared_profiles_loading), this::refreshGames, this::home));
        menu.setBackAction(menu::dismiss);
    }

    private boolean visibleField(int i) {
        // Bindings, presets and active index are restored together.
        return !store.physical || i == 0 || i == 3 &&
                game.platformControls == ru.playsoftware.j2meloader.input.PlatformControls.forEngine("playdate");
    }

    private void fields(SharedProfiles.Entry selected) {
        Set<String> linked = store.linkedFields(catalog,game,selected);
        for(int i=0;i<store.FIELDS.length;i++){
            if (!visibleField(i)) continue;
            String key = store.FIELDS[i], label = fieldLabel(i);
            boolean overridden = store.overrides(game) != null && store.overrides(game).has(key);
            String source = overridden ? menu.text(R.string.editor_own)
                    : linked.contains(key) ? selected.name : menu.text(R.string.shared_profiles_default);
            if (!overridden) {
                menu.message(label + " · " + source);
                continue;
            }
            action(label + " · " + source, () -> confirm(label, menu.text(R.string.editor_inherit), () -> {
                store.clear(game, key, catalog);
                game();
            }));
        }
    }
    private void details(SharedProfiles.Entry e){
        menu.page(e.name);action(menu.text(R.string.manage_edit),()->edit(e));
        if (store==SharedProfiles.CONTROLS) {
            defaultAction(e,this::home);
            action(menu.text(R.string.template_options),()->variants(e,()->details(e)));
        }
        action(menu.text(R.string.action_context_rename),()->name(menu.text(R.string.manage_rename),e.name,n->{
            if(n.trim().isEmpty()||n.trim().length()>64)throw new IllegalArgumentException(menu.text(R.string.manage_length));
            for(SharedProfiles.Entry other:catalog.profiles)if(other!=e && other.name.equalsIgnoreCase(n.trim()))throw new IllegalArgumentException(menu.text(R.string.manage_taken));
            e.name=n.trim();if(save())details(e);
        }));
        action(menu.text(R.string.mapper_duplicate),()->name(menu.text(R.string.mapper_duplicate),menu.text(R.string.manage_copy, e.name),n->{store.create(catalog,n,e.values).controlSet=e.controlSet;if(save())home();}));
        int count=affected(e.id);
        action(menu.text(R.string.manage_delete),()->confirm(menu.text(R.string.manage_delete_prompt, e.name),
                menu.text(R.string.manage_delete_body, count) + (e == store.touchDefault(catalog)
                        ? "\n" + menu.text(R.string.layout_default_delete) : ""), () -> {
            // Clear references before removing the definition; an interrupted operation leaves a valid base.
            run(menu.text(R.string.manage_deleting),()->{for(File dir:configs()){
                ProfileModel p=ProfilesManager.loadConfig(dir);
                if(p!=null && e.id.equals(store.profileId(p))){store.assign(p,null,catalog);if(!ProfilesManager.saveConfig(p))throw new java.io.IOException(menu.text(R.string.manage_update_error, dir.getName()));}
            }
            catalog.profiles.remove(e);store.write(root,catalog);refreshGames();
            },()->{if(game!=null && e.id.equals(store.profileId(game)))store.assign(game,null,catalog);home();});
        }));menu.setBackAction(this::home);
    }
    private com.google.gson.JsonObject editorEntry;
    private String sourceEntry;

    private void edit(SharedProfiles.Entry e) {
        ProfileModel draft = store.editor(catalog,e == null ? null : e.id);
        if (store == SharedProfiles.CONTROLS && e != null) {
            List<String> choices = TouchTemplate.sources(e.controlSet,draft);
            sourceSelected = choices.size() == 1 || e.values.size() == 0;
            platformChoice = variant(choices.get(0));
            draft.platformControls = PlatformControls.forEngine(ENGINES[platformChoice]);
        }
        editorEntry = store.profileValues(draft);
        sourceEntry = TouchTemplate.engine(draft.platformControls);
        edit(e,draft);
    }
    private void edit(SharedProfiles.Entry e,ProfileModel draft){
        if (game != null && (e == null || store != SharedProfiles.CONTROLS)) draft.platformControls = game.platformControls;
        menu.page(e==null?context.getString(R.string.shared_profiles_default):e.name);
        if (searchTarget != 0) {
            int row = searchTarget == R.string.edit_stick
                    ? (store.physical ? R.string.game_controller_mapping : Objects.equals(draft.touchLayout, TouchDeck.GAMEPAD)
                        ? R.string.edit_direction : R.string.game_touch_layout)
                    : searchTarget;
            menu.focusSetting(menu.text(row));
            searchTarget = 0;
        }
        if (e != null && e == store.touchDefault(catalog)) menu.message(menu.text(R.string.layout_default_help));
        boolean creating = e != null && store.find(catalog,e.id) == null;
        Runnable persist = () -> saveProfile(e, draft, creating);
        Runnable writeProfile = creating ? persist : () -> confirm(menu.text(R.string.edit_save),
                menu.text(R.string.edit_save_help, affected(e == null ? null : e.id)), persist);
        if (creating) {
            // Naming opens a private draft. Saving it cannot affect linked games yet.
            menu.focusSetting(menu.text(R.string.edit_platform_buttons));
            menu.primaryAction(menu.text(R.string.save_profile), R.drawable.ic_check, writeProfile);
        } else menu.message(menu.text(R.string.edit_linked, affected(e == null ? null : e.id)));
        if (!store.graphics && (game == null || e != null && store == SharedProfiles.CONTROLS)) {
            draft.platformControls = ru.playsoftware.j2meloader.input.PlatformControls.forEngine(ENGINES[platformChoice]);
            menu.choice(menu.text(R.string.edit_platform_buttons), buttonSets(), platformChoice, i -> {
                sourceSelected = true; platformChoice = i; edit(e, draft);
            });
        }
        if(store.graphics) graphicsEditor(e,draft);
        else if(store.physical) {
            GameSettingsPages.crankStickChoice(menu, draft);
            action(menu.text(R.string.game_controller_mapping),()->menu.editPhysicalMapping(draft,()->edit(e,draft)));
        }
        else {
            String[] standard = PlatformControls.layoutNames(draft, menu.getContext());
            String[] layouts = Arrays.copyOf(standard, standard.length + 1);
            int shared = standard.length;
            layouts[shared] = menu.text(R.string.edit_legacy);
            int selected = draft.usesSharedKeypad() ? shared : PlatformControls.layoutChoice(draft);
            menu.choice(menu.text(R.string.game_touch_layout), layouts, selected, i -> {
                if (i == shared) LegacyKeypadEditor.select(draft);
                else PlatformControls.selectLayout(draft, i);
                edit(e, draft);
            });
            if (Objects.equals(draft.touchLayout, TouchDeck.GAMEPAD))
                GameSettingsPages.stickChoices(menu, draft, () -> edit(e, draft));
            if (Objects.equals(draft.touchLayout, TouchDeck.SPLIT))
                menu.toggle(menu.text(R.string.split_dpad_left), draft.splitDpadLeft, enabled -> draft.splitDpadLeft = enabled);
            if (selected == shared) {
                action(menu.text(R.string.game_legacy_editor), () -> new LegacyKeypadEditor(context, draft, () -> edit(e,draft)).show());
                menu.message(menu.text(R.string.edit_legacy_help));
            }
            if (selected != shared || draft.platformControls != null && !draft.platformControls.phoneKeypad())
                action(menu.text(R.string.game_touch_editor),()->menu.editTouchLayout(draft,()->edit(e,draft)));
            menu.choice(menu.text(R.string.game_button_style), menu.labels(R.array.game_button_styles),
                    draft.minimalTouchStyle ? 1 : 0, i -> draft.minimalTouchStyle = i == 1);
            menu.choice(menu.text(R.string.game_touch_visibility),menu.labels(R.array.game_touch_visibility_modes),draft.getTouchVisibility(),i->draft.touchVisibility=i);
            if (!ru.playsoftware.j2meloader.BuildConfig.HANDHELD_MODE)
                GameSettingsPages.toolbarChoice(menu, draft);
            menu.percentage(menu.text(R.string.touch_button_opacity), Math.max(20, Math.min(100, draft.touchOpacity)),
                    20, value -> draft.touchOpacity = value);
            menu.toggle(menu.text(R.string.game_feedback),draft.vkFeedback,v->draft.vkFeedback=v);
        }
        if (!creating) menu.primaryAction(menu.text(R.string.edit_save), R.drawable.ic_check, writeProfile);
        String name = e == null ? menu.text(R.string.shared_profiles_default) : e.name;
        menu.protectProfile(name, () -> creating || !store.profileValues(draft).equals(editorEntry)
                || e != null && store == SharedProfiles.CONTROLS && sourceSelected
                && !Objects.equals(sourceEntry, TouchTemplate.engine(draft.platformControls)), writeProfile, () -> {
            // A nested layout editor can save a separate profile or change the default
            // even when this draft is discarded. Do not reopen a stale catalog.
            if (store == SharedProfiles.CONTROLS)
                run(menu.text(R.string.shared_profiles_loading),()->catalog=store.read(root),this::home);
            else home();
        });
    }

    private void saveProfile(SharedProfiles.Entry e, ProfileModel draft, boolean creating) {
        // Layouts can save a new profile or change the default inside this editor.
        // Merge this one edit into the current catalog, including when editing the fallback.
        SharedProfiles.Entry saved;
        try {
            synchronized (store) {
                SharedProfiles.Catalog current = store.read(root);
                saved = e == null ? null : store.find(current,e.id);
                if (creating) saved = store.create(current,e.name,store.profileValues(draft));
                else if (e == null) current.defaults = store.profileValues(draft);
                else {
                    if (!e.sameDefinition(saved))
                        throw new java.io.IOException(menu.text(R.string.layout_default_changed));
                    saved.values = store.profileValues(draft);
                }
                if (saved != null && store == SharedProfiles.CONTROLS && sourceSelected)
                    saved.controlSet = TouchTemplate.engine(draft.platformControls);
                store.write(root,current);
                catalog = current;
            }
        } catch (Exception failure) { error(failure); return; }
        if (game != null) store.assign(game, store.profileId(game), catalog);
        if (saved != null && store == SharedProfiles.CONTROLS) savedLayout(saved,this::home);
        else home();
    }

    static void background(GameMenuDialog menu, ProfileModel draft, Runnable refresh) {
        String title = menu.text(R.string.editor_color);
        menu.action(title + " · " + String.format(java.util.Locale.ROOT, "#%06X", draft.screenBackgroundColor & 0xffffff),
                R.drawable.ic_setting_theme, () -> ru.playsoftware.j2meloader.ui.ColorChooser.show(
                        menu.getContext(), title, draft.screenBackgroundColor, ProfileModel.DEFAULT_SCREEN_BACKGROUND, color -> {
                            draft.screenBackgroundColor = color;
                            refresh.run();
                        }));
    }
    private void graphicsEditor(SharedProfiles.Entry e,ProfileModel draft) {
        menu.choice(menu.text(R.string.game_image_preset),ImagePresets.names(true),ImagePresets.selected(draft,true),i->{
            if(i==ImagePresets.CUSTOM)draft.retroShader=0;else ImagePresets.apply(draft,i,true);
            edit(e,draft);
        });
        action(menu.text(R.string.manage_support),()->{
            menu.page(menu.text(R.string.manage_support));
            menu.message(menu.text(R.string.manage_support_body));
            menu.setBackAction(()->edit(e,draft));
        });
        menu.choice(menu.text(R.string.game_picture_size),menu.labels(R.array.game_picture_sizes),Math.max(0,Math.min(3,draft.screenScaleType)),i->draft.screenScaleType=i);
        menu.percentage(menu.text(R.string.quick_settings_scale),Math.max(10,Math.min(100,draft.screenScaleRatio)),10,i->draft.screenScaleRatio=i);
        menu.choice(menu.text(R.string.pref_screen_gravity),menu.labels(R.array.pref_screen_gravity_entries),Math.max(0,Math.min(4,draft.screenGravity)),i->draft.screenGravity=i);
        menu.choice(menu.text(R.string.game_rotation),menu.labels(R.array.game_rotations),Math.floorMod(draft.screenRotation/90,4),i->draft.screenRotation=i*90);
        menu.choice(menu.text(R.string.game_orientation),menu.labels(R.array.game_orientations),Math.max(0,Math.min(2,draft.orientation-1)),i->draft.orientation=i+1);
        background(menu, draft, () -> edit(e,draft));
        if(draft.getRetroShader()==0) {
            menu.toggle(menu.text(R.string.game_smoothing),draft.screenFilter,v->draft.screenFilter=v);
            menu.toggle(menu.text(R.string.game_fsr),draft.fsrUpscaling,v->draft.fsrUpscaling=v);
            menu.percentage(menu.text(R.string.game_sharpness),Math.max(0,Math.min(100,draft.fsrSharpness)),0,i->draft.fsrSharpness=i);
            menu.toggle(menu.text(R.string.game_interpolation),draft.frameInterpolation,v->draft.frameInterpolation=v);
            GameSettingsPages.screenEffectChoice(menu,draft);
        } else menu.message(menu.text(R.string.manage_shader));
        menu.choice("Mophun · " + menu.text(R.string.game_capture_image),menu.labels(R.array.game_capture_modes),draft.mophunCaptureEnhanced?0:1,i->draft.mophunCaptureEnhanced=i==0);
    }
    private List<File> configs(){return prepared;}
    private int affected(String id){
        int count = usages.getOrDefault(id,0);
        return id != null && id.equals(catalog.touchDefaultId) ? count + usages.getOrDefault(null,0) : count;
    }
    private String gameLabel(File dir){
        if("configs".equals(dir.getParentFile().getName()))return dir.getName();
        File parent=dir.getParentFile();String id="profiles".equals(parent.getName())?parent.getParentFile().getName():parent.getName();
        String title="App "+dir.getName(),phone=id.substring(0,Math.min(8,id.length()));
        File system=new File(io.github.eriark.abyssme.storage.StoragePaths.phones(context),"symbian-systems/"+id);
        try{
            File metadata=new File(system,"set.json");
            if(metadata.length()<65536){org.json.JSONObject json=new org.json.JSONObject(new String(java.nio.file.Files.readAllBytes(metadata.toPath()),java.nio.charset.StandardCharsets.UTF_8));phone=json.optString("model",phone);}
            File names=new File(system,"library-titles.json");
            if(names.length()<1024*1024){org.json.JSONObject json=new org.json.JSONObject(new String(java.nio.file.Files.readAllBytes(names.toPath()),java.nio.charset.StandardCharsets.UTF_8));org.json.JSONObject titles=json.optJSONObject("titles");if(titles!=null)title=titles.optString(dir.getName(),title);}
        }catch(Exception ignored){/* Keep a distinct fallback for each virtual phone. */}
        return title+" · "+phone+" ("+id.substring(0,Math.min(8,id.length()))+")";
    }
    private void bulk(){
        List<File> games=configs();menu.page(menu.text(R.string.shared_profiles_assign));
        menu.message(menu.text(R.string.manage_bulk_help));
        for(File dir:games)menu.toggle(gameLabel(dir),pending.contains(dir.getAbsolutePath()),yes->{if(yes)pending.add(dir.getAbsolutePath());else pending.remove(dir.getAbsolutePath());});
        action(menu.text(R.string.manage_choose),()->{
            menu.page(menu.text(R.string.manage_count, pending.size()));
            action(context.getString(R.string.shared_profiles_default),()->bulkConfirm(null));
            for(SharedProfiles.Entry e:catalog.profiles)action(e.name,()->bulkConfirm(e.id));
            menu.setBackAction(this::bulk);
        });menu.setBackAction(this::home);
    }
    private void bulkConfirm(String id){
        boolean[] reset={false};
        String count = menu.text(R.string.manage_count, pending.size());
        String category = menu.text(store.physical ? R.string.profile_pad
                : store.graphics ? R.string.profile_video : R.string.profile_touch);
        String resetLabel = menu.text(R.string.manage_reset, category);
        menu.page(menu.text(R.string.manage_confirm));
        menu.message(count + "\n" + menu.text(R.string.manage_scope));
        menu.toggle(resetLabel, false, value -> reset[0] = value);
        action(menu.text(R.string.manage_apply), () -> confirm(menu.text(R.string.manage_ask),
                count + "\n" + (reset[0] ? resetLabel : menu.text(R.string.manage_retain)), () -> {
            // Retain failed/unprocessed games for a deliberate retry.
            run(menu.text(R.string.manage_assigning),()->{for(String path:new ArrayList<>(pending)){
                ProfileModel p=ProfilesManager.loadConfig(new File(path));if(p==null)throw new java.io.IOException(menu.text(R.string.manage_unavailable));
                store.assign(p,id,catalog);if(reset[0])store.clear(p,null,catalog);
                if(!ProfilesManager.saveConfig(p))throw new java.io.IOException(menu.text(R.string.manage_update_error, new File(path).getName()));pending.remove(path);
            }refreshGames();},this::home);
        }));menu.setBackAction(this::bulk);
    }
    private void confirm(String title, String body, Runnable action) {
        MenuPrompt.confirm(context, title, body, action);
    }

    private interface NameAction { void run(String value) throws Exception; }

    private void name(String title, String initial, NameAction action) {
        name(title, initial, R.string.library_save, action);
    }

    private void name(String title, String initial, int button, NameAction action) {
        EditText input = new EditText(context);
        input.setSingleLine(true);
        input.setText(initial);
        input.setSelectAllOnFocus(true);
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(64)});
        MenuPrompt.show(context, title, input, menu.text(button), () -> {
            try {
                action.run(input.getText().toString());
                return true;
            } catch (Exception ex) {
                input.setError(ex.getMessage());
                return false;
            }
        });
    }
}
