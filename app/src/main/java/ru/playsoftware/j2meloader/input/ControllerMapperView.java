package ru.playsoftware.j2meloader.input;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.SpannableString;
import android.text.TextUtils;
import android.text.style.RelativeSizeSpan;
import android.view.Gravity;
import android.view.FocusFinder;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.util.SparseIntArray;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.keyboard.KeyMapper;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.config.ProfileModel;

/** Paused, transactional controller editor. No input from this view reaches a MIDlet. */
public final class ControllerMapperView extends LinearLayout {
    public interface Listener {
        void save(ArrayList<ProfileModel.KeyMappingProfile> profiles, int active);
        void cancel();
    }

    private final int BG, PANEL, LINE, TEXT, MUTED, AMBER, CYAN;
    private static final int[] DPAD = {19, 20, 21, 22, -1011, -1012, -1013, -1014};
    private static final int[] STICK = {-1001, -1002, -1003, -1004, -1005, -1006, -1007, -1008};
    private static final int[] RIGHT_STICK = {-1021, -1022, -1023, -1024, -1025, -1026, -1027, -1028};
    private static final String[] DIR_ICONS = {"\u2191", "\u2193", "\u2190", "\u2192",
            "\u2196", "\u2197", "\u2199", "\u2198"};

    private final ArrayList<ProfileModel.KeyMappingProfile> profiles = new ArrayList<>();
    private final Map<Integer, View> rows = new LinkedHashMap<>();
    private final Map<Integer, TextView> values = new LinkedHashMap<>();
    private final Map<Integer, String> inputNames = new LinkedHashMap<>();
    private final Map<Integer, Button> phoneKeys = new LinkedHashMap<>();
    private final Set<Integer> capturedHeld = new HashSet<>();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final SparseIntArray captureDpad = new SparseIntArray();
    private final Listener listener;
    private PlatformControls platform;
    private final ScrollView sourceScroll;
    private final LinearLayout sourceList;
    private final LinearLayout phone;
    private final TextView lcd;
    private final Spinner profilePicker;
    private final Button detect;
    private final Button saveAction;

    void snapshot(android.os.Bundle state) {
        state.putString("mappings", new com.google.gson.Gson().toJson(profiles));
        state.putInt("active", active);
        state.putInt("selected", selected);
    }

    void restoreDraft(android.os.Bundle state) {
        ProfileModel.KeyMappingProfile[] saved = new com.google.gson.Gson().fromJson(
                state.getString("mappings"), ProfileModel.KeyMappingProfile[].class);
        profiles.clear();
        java.util.Collections.addAll(profiles, saved);
        active = state.getInt("active");
        refreshProfiles();
        select(state.getInt("selected"), false);
        refresh();
    }

    void acceptChanges() { saveAction.performClick(); }

    EditorSave bindSave(android.app.Dialog dialog, ru.playsoftware.j2meloader.config.GameEdits edits,
                        String game, Runnable done) {
        ProfileModel scratch = ru.playsoftware.j2meloader.config.ProfilesManager.copy(edits.draft);
        java.util.function.Supplier<ProfileModel> snapshot = () -> {
            scratch.keyMappingProfiles = profiles;
            scratch.setActiveKeyMappingProfile(active);
            return scratch;
        };
        com.google.gson.Gson json = new com.google.gson.Gson();
        String initial = json.toJson(profiles);
        int selected = active;
        EditorSave guard = new EditorSave(dialog, game,
                () -> active != selected || !initial.equals(json.toJson(profiles)), new Runnable() {
            public void run() {
                setListening(false);
                if (EditorSave.result(dialog, edits.save(ru.playsoftware.j2meloader.config.GameEdits.Scope.MAPPING,
                        snapshot.get()), this)) { dialog.dismiss(); done.run(); }
            }
        });
        saveAction.setText(R.string.save);
        guard.bind(saveAction);
        return guard;
    }
    private final LinearLayout headerTitle;
    private final LinearLayout body;
    private final TextView sourceHeading;
    private final TextView phoneHeading;
    private final LinearLayout phoneTabs;
    private final Button keypadTab;
    private final Button navigationTab;
    private BindingBar quick;
    private Map<Integer, float[]> zones;
    private TextView priority;
    private final ArrayList<Integer> sources = new ArrayList<>();
    private ru.playsoftware.j2meloader.ui.ModernPopup popup;
    private final LinearLayout sourcePane;
    private final Button unbind, cancel, duplicate;
    private int selected = KeyEvent.KEYCODE_BUTTON_A;
    private int active;
    private boolean listening;
    private boolean compactPhone;
    private boolean pagedPhone;
    private boolean navigationPage;
    private int sourceGroup;
    private int buildingGroup;
    private final ArrayList<Button> groupTabs = new ArrayList<>();
    private ArrayList<ProfileModel.KeyMappingProfile> undoProfiles;
    private int undoActive;
    private Button undo;
    private int candidate;
    private int navigationDirection;
    private final Runnable repeatNavigation = new Runnable() {
        @Override public void run() {
            if (navigationDirection == 0 || listening) return;
            moveFocus(navigationDirection);
            handler.postDelayed(this, 180);
        }
    };
    private final Runnable captured = () -> {
        if (listening && candidate != 0) {
            int code = candidate;
            setListening(false);
            select(code, true);
        }
    };

    public ControllerMapperView(Context context, String game,
                                ArrayList<ProfileModel.KeyMappingProfile> original,
                                int activeIndex, Listener listener) {
        super(context);
        BG = ru.playsoftware.j2meloader.ui.AppPalette.color(context, ru.playsoftware.j2meloader.R.color.background);
        PANEL = ru.playsoftware.j2meloader.ui.AppPalette.color(context, ru.playsoftware.j2meloader.R.color.phone_panel_alt);
        LINE = ru.playsoftware.j2meloader.ui.AppPalette.color(context, ru.playsoftware.j2meloader.R.color.phone_line);
        TEXT = ru.playsoftware.j2meloader.ui.AppPalette.color(context, ru.playsoftware.j2meloader.R.color.text_primary);
        MUTED = ru.playsoftware.j2meloader.ui.AppPalette.color(context, ru.playsoftware.j2meloader.R.color.text_secondary);
        AMBER = ru.playsoftware.j2meloader.ui.AppPalette.color(context, ru.playsoftware.j2meloader.R.color.accent);
        CYAN = ru.playsoftware.j2meloader.ui.AppPalette.color(context, ru.playsoftware.j2meloader.R.color.phone_cyan);
        this.listener = listener;
        for (ProfileModel.KeyMappingProfile p : original) {
            profiles.add(new ProfileModel.KeyMappingProfile(p.name,
                    p.mappings == null ? null : p.mappings.clone()));
        }
        boolean hasEightWay = false;
        for (ProfileModel.KeyMappingProfile p : profiles) hasEightWay |= "8-way numpad".equals(p.name);
        if (!hasEightWay) profiles.add(new ProfileModel.KeyMappingProfile("8-way numpad", KeyMapper.getEightWayKeyMap()));
        active = Math.max(0, Math.min(activeIndex, profiles.size() - 1));
        setOrientation(VERTICAL);
        setBackgroundColor(BG);
        setPadding(dp(16), dp(12), dp(16), dp(10));
        setFocusable(true);
        setClickable(true);

        LinearLayout header = new LinearLayout(context);
        header.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout title = new LinearLayout(context);
        headerTitle = title;
        title.setOrientation(VERTICAL);
        title.addView(text(context.getString(R.string.mapper_title), 21, TEXT));
        TextView subtitle = text(game, 12, MUTED);
        subtitle.setSingleLine(true);
        subtitle.setEllipsize(TextUtils.TruncateAt.END);
        title.addView(subtitle);
        header.addView(title, new LayoutParams(0, dp(52), 1));
        profilePicker = new Spinner(context);
        profilePicker.setContentDescription(getContext().getString(R.string.controls_profile));
        profilePicker.setBackground(states(PANEL));
        header.addView(profilePicker, new LayoutParams(0, dp(44), 1.2f));
        duplicate = iconButton(android.R.drawable.ic_menu_add, R.string.mapper_duplicate);
        duplicate.setOnClickListener(v -> copyProfile());
        LayoutParams addParams = new LayoutParams(dp(40), dp(40));
        addParams.setMargins(dp(6), 0, 0, 0);
        header.addView(duplicate, addParams);
        addView(header);

        body = new LinearLayout(context);
        LayoutParams bodyParams = new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1);
        bodyParams.setMargins(0, dp(12), 0, dp(10));
        addView(body, bodyParams);
        LinearLayout sources = sourcePane = new LinearLayout(context);
        sources.setOrientation(VERTICAL);
        sourceHeading = section(R.string.mapper_controller);
        sources.addView(sourceHeading);
        android.widget.HorizontalScrollView groupStrip = new android.widget.HorizontalScrollView(context);
        groupStrip.setFillViewport(true);
        groupStrip.setHorizontalScrollBarEnabled(false);
        LinearLayout groups = new LinearLayout(context);
        String[] groupNames = {getContext().getString(R.string.controls_buttons), getContext().getString(R.string.controls_dpad), getContext().getString(R.string.controls_sticks)};
        for (int i = 0; i < groupNames.length; i++) {
            final int group = i;
            Button tab = button(groupNames[i]);
            tab.setTextSize(12);
            tab.setSingleLine(true);
            tab.setPadding(dp(8), 0, dp(8), 0);
            tab.setOnClickListener(v -> showGroup(group));
            groups.addView(tab, new LayoutParams(-2, dp(40), 1));
            groupTabs.add(tab);
        }
        groupStrip.addView(groups);
        sources.addView(groupStrip);
        groupStrip.setPadding(0, 0, 0, dp(4));
        sourceScroll = new ScrollView(context);
        sourceScroll.setFillViewport(false);
        sourceList = new LinearLayout(context);
        sourceList.setOrientation(VERTICAL);
        sourceScroll.addView(sourceList);
        sources.addView(sourceScroll, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));
        LayoutParams sourceParams = new LayoutParams(0, LayoutParams.MATCH_PARENT, 1);
        sourceParams.setMargins(0, 0, dp(16), 0);
        body.addView(sources, sourceParams);

        LinearLayout destination = new LinearLayout(context);
        destination.setOrientation(VERTICAL);
        phoneHeading = section(R.string.mapper_phone);
        destination.addView(phoneHeading);
        phoneTabs = new LinearLayout(context);
        keypadTab = button(getContext().getString(R.string.controls_keypad));
        navigationTab = button(getContext().getString(R.string.controls_navigation));
        keypadTab.setOnClickListener(v -> showPhonePage(false));
        navigationTab.setOnClickListener(v -> showPhonePage(true));
        phoneTabs.addView(keypadTab, new LayoutParams(0, dp(32), 1));
        phoneTabs.addView(navigationTab, new LayoutParams(0, dp(32), 1));
        phoneTabs.setVisibility(GONE);
        destination.addView(phoneTabs);
        phone = new LinearLayout(context);
        phone.setOrientation(VERTICAL);
        phone.setPadding(dp(10), dp(10), dp(10), dp(10));
        phone.setBackground(shape(ru.playsoftware.j2meloader.ui.AppPalette.color(getContext(), ru.playsoftware.j2meloader.R.color.phone_panel), ru.playsoftware.j2meloader.ui.AppPalette.color(getContext(), ru.playsoftware.j2meloader.R.color.phone_line), 8));
        phone.setMinimumHeight(dp(350));
        ScrollView phoneScroll = new ScrollView(context);
        phoneScroll.setFillViewport(true);
        phoneScroll.addView(phone, new ScrollView.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        destination.addView(phoneScroll, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));
        body.addView(destination, new LayoutParams(0, LayoutParams.MATCH_PARENT, 1));
        lcd = text("", 13, ru.playsoftware.j2meloader.ui.AppPalette.color(getContext(), ru.playsoftware.j2meloader.R.color.mapper_lcd_text));
        lcd.setTypeface(Typeface.MONOSPACE);
        lcd.setGravity(Gravity.CENTER);
        lcd.setMaxLines(2);
        lcd.setBackground(shape(ru.playsoftware.j2meloader.ui.AppPalette.color(getContext(), ru.playsoftware.j2meloader.R.color.mapper_lcd), ru.playsoftware.j2meloader.ui.AppPalette.color(getContext(), ru.playsoftware.j2meloader.R.color.mapper_lcd_line), 3));
        rebuildPhone();

        addSection(getContext().getString(R.string.controls_buttons));
        addInput(96, "A", "A", ru.playsoftware.j2meloader.ui.AppPalette.color(getContext(), ru.playsoftware.j2meloader.R.color.control_a));
        addInput(97, "B", "B", ru.playsoftware.j2meloader.ui.AppPalette.color(getContext(), ru.playsoftware.j2meloader.R.color.control_b));
        addInput(99, "X", "X", ru.playsoftware.j2meloader.ui.AppPalette.color(getContext(), ru.playsoftware.j2meloader.R.color.control_x));
        addInput(100, "Y", "Y", ru.playsoftware.j2meloader.ui.AppPalette.color(getContext(), ru.playsoftware.j2meloader.R.color.control_y));
        buildingGroup = 1;
        addSection(getContext().getString(R.string.controls_dpad));
        String[] directions = getResources().getStringArray(R.array.controls_directions);
        for (int i = 0; i < DPAD.length; i++) addInput(DPAD[i], DIR_ICONS[i], getContext().getString(R.string.controls_dpad_direction, directions[i]), CYAN);
        buildingGroup = 0;
        addSection(getContext().getString(R.string.controls_shoulders));
        addInput(102, "L1", "L1", TEXT); addInput(103, "R1", "R1", TEXT);
        addInput(104, "L2", "L2", TEXT); addInput(105, "R2", "R2", TEXT);
        addInput(109, "\u2212", "Select", TEXT); addInput(108, "+", "Start", TEXT);
        addInput(106, "L3", "L3", TEXT); addInput(107, "R3", "R3", TEXT);
        buildingGroup = 2;
        addSection(getContext().getString(R.string.controls_left_stick));
        for (int i = 0; i < STICK.length; i++) addInput(STICK[i], DIR_ICONS[i], getContext().getString(R.string.controls_stick_direction, directions[i]), CYAN);
        addSection(getContext().getString(R.string.controls_right_stick));
        for (int i = 0; i < RIGHT_STICK.length; i++) addInput(RIGHT_STICK[i], DIR_ICONS[i], getContext().getString(R.string.controls_right_stick_direction, directions[i]), CYAN);

        LinearLayout footer = new LinearLayout(context) {
            @Override protected void onMeasure(int widthSpec, int heightSpec) {
                boolean stacked = MeasureSpec.getSize(widthSpec) < dp(quick == null ? 364 : 286);
                int orientation = stacked ? VERTICAL : HORIZONTAL;
                if (getOrientation() != orientation) {
                    setOrientation(orientation);
                    LayoutParams lp = (LayoutParams) getChildAt(1).getLayoutParams();
                    lp.width = stacked ? LayoutParams.MATCH_PARENT : 0;
                    lp.weight = stacked ? 0 : 1;
                }
                super.onMeasure(widthSpec, heightSpec);
            }
        };
        footer.setGravity(Gravity.CENTER);
        LinearLayout tools = new LinearLayout(context);
        tools.setGravity(Gravity.CENTER_VERTICAL);
        footer.addView(tools, new LayoutParams(-2, -2));
        LinearLayout actions = new LinearLayout(context);
        actions.setBaselineAligned(false);
        footer.addView(actions, new LayoutParams(0, -2, 1));
        detect = iconButton(android.R.drawable.ic_menu_search, R.string.mapper_detect);
        detect.setOnClickListener(v -> setListening(!listening));
        tools.addView(detect, new LayoutParams(dp(44), dp(44)));
        unbind = iconButton(android.R.drawable.ic_menu_close_clear_cancel, R.string.mapper_unbind);
        unbind.setOnClickListener(v -> bind(ControllerInput.UNBOUND));
        LayoutParams unbindParams = new LayoutParams(dp(44), dp(44));
        unbindParams.setMargins(dp(6), 0, 0, 0);
        tools.addView(unbind, unbindParams);
        undo = iconButton(android.R.drawable.ic_menu_revert, R.string.mapper_undo);
        undo.setEnabled(false);
        undo.setOnClickListener(v -> {
            if (undoProfiles == null) return;
            profiles.clear(); profiles.addAll(undoProfiles); active = undoActive;
            undoProfiles = null; undo.setEnabled(false); refreshProfiles(); refresh();
        });
        tools.addView(undo, new LayoutParams(dp(40), dp(44)));
        cancel = button(context.getString(android.R.string.cancel));
        cancel.setOnClickListener(v -> listener.cancel());
        actions.addView(cancel, new LayoutParams(0, -1, 0.8f));
        Button save = button(context.getString(R.string.mapper_save));
        saveAction = save;
        save.setTextColor(AMBER);
        save.setOnClickListener(v -> { setListening(false); listener.save(profiles, active); });
        save.setMinHeight(dp(48));
        cancel.setMinHeight(dp(48));
        LayoutParams saveParams = new LayoutParams(0, -1, 1.3f);
        saveParams.setMargins(dp(6), 0, 0, 0);
        actions.addView(save, saveParams);
        addView(footer);

        refreshProfiles();
        profilePicker.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onNothingSelected(AdapterView<?> parent) { }
            public void onItemSelected(AdapterView<?> parent, View view, int index, long id) {
                active = index;
                refresh();
            }
        });
        refresh();
        showGroup(0);
        sourceFocus().requestFocusFromTouch();
    }

    /** Keep the full grouped list available without splitting narrow screens by default. */
    void useQuickPicker(Map<Integer,float[]> bindings) {
        popup = ru.playsoftware.j2meloader.ui.ModernPopup.forContext(getContext());
        if (popup == null) return;
        headerTitle.setVisibility(GONE);
        setBackgroundColor(BG | 0xff000000);
        popup.control(duplicate, false, false);
        popup.control(cancel, false, true);
        cancel.setPadding(dp(2),0,dp(2),0);
        popup.control(profilePicker, false, false);
        profilePicker.setPopupBackgroundDrawable(popup.panel());
        zones = bindings;
        priority = text(getContext().getString(R.string.pause_zone_priority), 13, MUTED);
        priority.setPadding(dp(6),0,dp(6),dp(4));
        priority.setVisibility(GONE);
        addView(priority, 1, new LayoutParams(-1,-2));
        LinearLayout header = (LinearLayout) headerTitle.getParent();
        Button list = iconButton(R.drawable.ic_library_list, R.string.game_controller_mapping);
        popup.control(list, false, false);
        sourcePane.setVisibility(GONE);
        list.setOnClickListener(v -> {
            setListening(false);
            boolean expanded = sourcePane.getVisibility() != VISIBLE;
            list.setSelected(expanded);
            sourcePane.setVisibility(expanded ? VISIBLE : GONE);
            if (expanded) select(selected, true);
        });
        header.addView(list, 0, new LayoutParams(dp(44), dp(44)));
        ((LayoutParams) profilePicker.getLayoutParams()).setMarginStart(dp(6));
        ((ViewGroup) detect.getParent()).removeView(detect);
        quick = new BindingBar(getContext(), detect, index -> {
            if (index < sources.size() && selected != sources.get(index)) {
                setListening(false);
                select(sources.get(index), true);
            }
        });
        LayoutParams bar = new LayoutParams(-1, -2);
        bar.setMargins(0,dp(4),0,dp(4));
        addView(quick, 1, bar);
        setPadding(dp(8),dp(4),dp(8),dp(4));
        ((LayoutParams) body.getLayoutParams()).setMargins(0,0,0,dp(4));
        phoneHeading.setVisibility(GONE);
        sourceHeading.setVisibility(GONE);
        phone.setBackground(null);
        popup.primary(saveAction);
        popup.control(undo, false, true);
        popup.control(unbind, false, true);
        unbind.setCompoundDrawables(tinted(R.drawable.ic_pause_unlink), null, null, null);
        refreshProfiles();
        rebuildPhone();
        quick.picker.requestFocusFromTouch();
    }

    private View sourceFocus() {
        return quick != null && sourcePane.getVisibility() == GONE ? quick.picker : rows.get(selected);
    }

    private void refreshProfiles() {
        ArrayList<String> names = new ArrayList<>();
        for (ProfileModel.KeyMappingProfile profile : profiles) {
            String name = profile.name;
            if ("Native arrows".equals(name)) name = getContext().getString(R.string.controls_preset_arrows);
            else if ("Numpad 2/4/6/8".equals(name)) name = getContext().getString(R.string.controls_preset_numbers);
            else if ("8-way numpad".equals(name)) name = getContext().getString(R.string.controls_preset_eight_way);
            else if ("Numpad diagonals".equals(name)) name = getContext().getString(R.string.controls_preset_diagonals);
            else if ("Action digits".equals(name)) name = getContext().getString(R.string.controls_preset_actions);
            names.add(name);
        }
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(getContext(), android.R.layout.simple_spinner_item, names) {
            @Override public View getView(int position, View convertView, ViewGroup parent) {
                TextView view = (TextView) label(position, false);
                view.setCompoundDrawablesWithIntrinsicBounds(null, null, tinted(android.R.drawable.arrow_down_float), null);
                return view;
            }
            @Override public View getDropDownView(int position, View convertView, ViewGroup parent) { return label(position, true); }
            private View label(int position, boolean dropdown) {
                TextView label = text(getItem(position), 13, TEXT);
                label.setMaxLines(2);
                label.setEllipsize(TextUtils.TruncateAt.END);
                label.setGravity(Gravity.CENTER_VERTICAL);
                label.setPadding(dp(6), 0, dp(6), 0);
                if (quick == null) label.setBackground(states(PANEL));
                else popup.choice(label, dropdown);
                label.setLayoutParams(new ViewGroup.LayoutParams(LayoutParams.MATCH_PARENT, dp(44)));
                return label;
            }
        };
        profilePicker.setAdapter(adapter);
        profilePicker.setSelection(active);
    }

    private void copyProfile() {
        ProfileModel.KeyMappingProfile current = profiles.get(active);
        HashSet<String> names = new HashSet<>();
        for (ProfileModel.KeyMappingProfile profile : profiles) names.add(profile.name);
        int suffix = 1;
        while (names.contains("Custom " + suffix)) suffix++;
        profiles.add(new ProfileModel.KeyMappingProfile("Custom " + suffix,
                PlatformControls.resolveMappings(platform, current.mappings)));
        active = profiles.size() - 1;
        refreshProfiles();
        refresh();
    }

    private void bind(int key) {
        undoProfiles = new ArrayList<>();
        for (ProfileModel.KeyMappingProfile p : profiles) undoProfiles.add(
                new ProfileModel.KeyMappingProfile(p.name, p.mappings == null ? null : p.mappings.clone()));
        undoActive = active;
        undo.setEnabled(true);
        setListening(false);
        String name = profiles.get(active).name;
        if ("Native arrows".equals(name) || "Numpad 2/4/6/8".equals(name)
                || "Numpad diagonals".equals(name) || "Action digits".equals(name) || "8-way numpad".equals(name)) {
            copyProfile();
        }
        SparseIntArray mappings = PlatformControls.resolveMappings(platform, profiles.get(active).mappings);
        mappings.put(selected, key);
        profiles.get(active).mappings = mappings;
        refresh();
    }

    private void select(int code, boolean scroll) {
        if (!rows.containsKey(code)) {
            addInput(code, "\u2022", KeyEvent.keyCodeToString(code).replace("KEYCODE_", ""), TEXT);
        }
        selected = code;
        showGroup((Integer) rows.get(code).getTag());
        refresh();
        if (scroll) sourceScroll.post(() -> sourceScroll.smoothScrollTo(0, rows.get(code).getTop()));
    }

    private void refresh() {
        SparseIntArray mappings = PlatformControls.resolveMappings(platform, profiles.get(active).mappings);
        for (Map.Entry<Integer, View> row : rows.entrySet()) {
            int code = row.getKey();
            int value = mappings.get(code, ControllerInput.UNBOUND);
            String label = ControllerInput.isDiagonal(code) && mappings.indexOfKey(code) < 0
                    ? getContext().getString(R.string.mapper_combined) : keyName(value);
            values.get(code).setText(label);
            row.getValue().setSelected(code == selected);
        }
        if (quick != null) {
            priority.setVisibility(ControllerZones.overrides(zones, selected) ? VISIBLE : GONE);
            undo.setAlpha(undo.isEnabled() ? 1 : .4f);
            sources.clear();
            sources.addAll(rows.keySet());
            String[] labels = new String[sources.size()];
            for (int i = 0; i < labels.length; i++) {
                int code = sources.get(i);
                labels[i] = inputNames.get(code) + "  →  " + values.get(code).getText();
            }
            quick.update(labels, sources.indexOf(selected));
        }
        int key = mappings.get(selected, ControllerInput.UNBOUND);
        lcd.setText(inputNames.get(selected) + (compactPhone ? "  :  " : "\n") + values.get(selected).getText());
        for (Map.Entry<Integer, Button> entry : phoneKeys.entrySet()) entry.getValue().setSelected(entry.getKey() == key);
    }

    private String keyName(int key) {
        PlatformControls.Button button = platform == null ? null : platform.binding(key);
        if (button != null) return button.name;
        // A saved phone binding may still be valid elsewhere. Only change the label here.
        if (key == ControllerInput.UNBOUND || (platform != null && platform.touchOnly()))
            return getContext().getString(R.string.mapper_unbound);
        switch (key) {
            case Canvas.KEY_SOFT_LEFT: return getContext().getString(R.string.controls_soft_left);
            case Canvas.KEY_SOFT_RIGHT: return getContext().getString(R.string.controls_soft_right);
            case Canvas.KEY_UP: return getContext().getString(R.string.controls_up);
            case Canvas.KEY_DOWN: return getContext().getString(R.string.controls_down);
            case Canvas.KEY_LEFT: return getContext().getString(R.string.controls_left);
            case Canvas.KEY_RIGHT: return getContext().getString(R.string.controls_right);
            case Canvas.KEY_FIRE: return getContext().getString(R.string.controls_fire);
            case Canvas.KEY_CLEAR: return getContext().getString(R.string.controls_clear);
            case Canvas.KEY_END: return getContext().getString(R.string.controls_end_call);
            case 0: return getContext().getString(R.string.controls_menu);
            default: return key > 0 && key < 128 ? Character.toString((char) key) : Integer.toString(key);
        }
    }

    private void addSection(String label) {
        TextView heading = text(label, 11, MUTED);
        heading.setTag(buildingGroup);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        sourceList.addView(heading, new LayoutParams(LayoutParams.MATCH_PARENT, dp(28)));
    }

    private void addInput(int code, String icon, String name, int color) {
        LinearLayout row = new LinearLayout(getContext());
        row.setTag(buildingGroup);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(8), dp(4), dp(8), dp(4));
        row.setBackground(states(PANEL));
        row.setFocusable(true);
        row.setClickable(true);
        row.setContentDescription(name);
        TextView badge = text(icon, icon.length() > 1 ? 12 : 20, color);
        badge.setGravity(Gravity.CENTER);
        badge.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        badge.setBackground(shape(ru.playsoftware.j2meloader.ui.AppPalette.color(getContext(), ru.playsoftware.j2meloader.R.color.input_surface), LINE, icon.length() > 1 ? 5 : 18));
        row.addView(badge, new LayoutParams(dp(36), dp(36)));
        LinearLayout labels = new LinearLayout(getContext());
        labels.setOrientation(VERTICAL);
        labels.setPadding(dp(10), 0, 0, 0);
        TextView title = text(name, 13, TEXT);
        title.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NORMAL);
        labels.addView(title);
        TextView value = text("", 11, CYAN);
        labels.addView(value);
        row.addView(labels, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
        TextView arrow = text("\u2192", 16, MUTED);
        row.addView(arrow);
        row.setMinimumHeight(dp(52));
        LayoutParams lp = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(4));
        sourceList.addView(row, lp);
        row.setOnClickListener(v -> {
            setListening(false);
            select(code, false);
            Button target = phoneKeys.get(Canvas.KEY_FIRE);
            if (target == null) target = phoneKeys.get(53);
            if (target == null && !phoneKeys.isEmpty()) target = phoneKeys.values().iterator().next();
            if (target != null) target.requestFocusFromTouch();
        });
        rows.put(code, row);
        values.put(code, value);
        inputNames.put(code, name);
    }

    private void rebuildPhone() {
        View focus = findFocus();
        Integer focusedKey = null;
        for (Map.Entry<Integer, Button> entry : phoneKeys.entrySet()) {
            if (entry.getValue() == focus) focusedKey = entry.getKey();
        }
        phone.removeAllViews();
        phoneKeys.clear();
        phone.setPadding(dp(compactPhone ? 4 : 10), dp(compactPhone ? 3 : 10),
                dp(compactPhone ? 4 : 10), dp(compactPhone ? 3 : 10));
        phone.setMinimumHeight(dp(pagedPhone ? 178 : compactPhone ? 204 : 350));
        if (quick != null) {
            phone.setPadding(0,0,0,0);
            phone.setMinimumHeight(dp(compactPhone ? 144 : 280));
        }
        if (!pagedPhone && quick == null) phone.addView(lcd, new LayoutParams(LayoutParams.MATCH_PARENT, dp(compactPhone ? 24 : 42)));
        phoneTabs.setVisibility(pagedPhone ? VISIBLE : GONE);
        keypadTab.setSelected(!navigationPage);
        navigationTab.setSelected(navigationPage);
        LinearLayout navigation = phone, digits = phone;
        if (platform != null) {
            keypadTab.setText(getContext().getString(R.string.controls_keypad));
            navigationTab.setText(getContext().getString(R.string.edit_platform));
            // A single Touch target must not scroll like a full phone keypad.
            if (platform.touchOnly()) phone.setMinimumHeight(0);
            phoneTabs.setVisibility(platform.touchOnly() ? GONE : VISIBLE);
        }
        if (platform != null && navigationPage) {
            addPlatformRow(PlatformControls.DIRECTIONS);
            for (PlatformControls.Button[] row : platform.mappingRows()) addPlatformRow(row);
        } else {
            if (compactPhone && !pagedPhone) {
                LinearLayout keys = new LinearLayout(getContext());
                phone.addView(keys, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));
                navigation = new LinearLayout(getContext());
                navigation.setOrientation(VERTICAL);
                digits = new LinearLayout(getContext());
                digits.setOrientation(VERTICAL);
                LayoutParams navParams = new LayoutParams(0, LayoutParams.MATCH_PARENT, 1);
                navParams.setMargins(0, 0, dp(10), 0);
                keys.addView(navigation, navParams);
                keys.addView(digits, new LayoutParams(0, LayoutParams.MATCH_PARENT, 1.2f));
            }
            if (!pagedPhone || navigationPage) {
                addPhoneRow(navigation, new int[]{Canvas.KEY_SOFT_LEFT, Canvas.KEY_UP, Canvas.KEY_SOFT_RIGHT},
                    new String[]{"\u2014", "\u2191", "\u2014"});
            addPhoneRow(navigation, new int[]{Canvas.KEY_LEFT, Canvas.KEY_FIRE, Canvas.KEY_RIGHT},
                    new String[]{"\u2190", "OK", "\u2192"});
            addPhoneRow(navigation, new int[]{Canvas.KEY_CLEAR, Canvas.KEY_DOWN, Canvas.KEY_END},
                    new String[]{"C", "\u2193", "End"});
            }
            if (!pagedPhone || !navigationPage) {
            addPhoneRow(digits, new int[]{49, 50, 51}, new String[]{"1\n\u00b7", "2\nABC", "3\nDEF"});
            addPhoneRow(digits, new int[]{52, 53, 54}, new String[]{"4\nGHI", "5\nJKL", "6\nMNO"});
            addPhoneRow(digits, new int[]{55, 56, 57}, new String[]{"7\nPQRS", "8\nTUV", "9\nWXYZ"});
            addPhoneRow(digits, new int[]{42, 48, 35}, new String[]{"*", "0\n+", "#"});
            }
        }
        if (!rows.isEmpty()) refresh();
        if (focusedKey != null && phoneKeys.containsKey(focusedKey)) phoneKeys.get(focusedKey).requestFocus();
    }

    private void addPlatformRow(PlatformControls.Button[] buttons) {
        java.util.ArrayList<PlatformControls.Button> targets = new java.util.ArrayList<>();
        for (PlatformControls.Button button : buttons) if (button != null && (buttons != PlatformControls.DIRECTIONS || platform.supportsDirection(button.code))) targets.add(button);
        if (targets.isEmpty()) return;
        int[] codes = new int[targets.size()];
        String[] labels = new String[codes.length];
        for (int i = 0; i < codes.length; i++) {
            PlatformControls.Button button = targets.get(i);
            codes[i] = button.code;
            labels[i] = button.face.length() <= 2 && !button.name.equals(button.face) && buttons != PlatformControls.DIRECTIONS
                    ? button.face + " " + button.name : button.face;
        }
        addPhoneRow(phone, codes, labels);
    }

    private void showPhonePage(boolean navigation) {
        navigationPage = navigation;
        rebuildPhone();
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        boolean compact = MeasureSpec.getSize(heightSpec) < dp(450)
                && MeasureSpec.getSize(widthSpec) > MeasureSpec.getSize(heightSpec);
        boolean paged = compact && quick == null && MeasureSpec.getSize(widthSpec) < dp(560);
        if (compact != compactPhone || paged != pagedPhone) {
            compactPhone = compact;
            pagedPhone = paged;
            setPadding(dp(compact ? 8 : 16), dp(compact ? 2 : 12), dp(compact ? 8 : 16), dp(compact ? 2 : 10));
            headerTitle.getLayoutParams().height = dp(compact ? 44 : 52);
            LayoutParams bodyParams = (LayoutParams) body.getLayoutParams();
            bodyParams.setMargins(0, dp(compact ? 0 : 12), 0, dp(compact ? 0 : 10));
            if (quick != null) {
                setPadding(dp(8),dp(4),dp(8),dp(4));
                bodyParams.setMargins(0,0,0,dp(4));
            }
            sourceHeading.setVisibility(compact || quick != null ? GONE : VISIBLE);
            phoneHeading.setVisibility(compact || quick != null ? GONE : VISIBLE);
            rebuildPhone();
            showGroup(sourceGroup);
        }
        super.onMeasure(widthSpec, heightSpec);
    }

    private void addPhoneRow(LinearLayout container, int[] keys, String[] labels) {
        LinearLayout row = new LinearLayout(getContext());
        LayoutParams rowParams = new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1);
        if (platform != null && navigationPage) rowParams = new LayoutParams(LayoutParams.MATCH_PARENT, dp(46));
        rowParams.setMargins(0, dp(compactPhone ? 3 : 5), 0, 0);
        container.addView(row, rowParams);
        for (int i = 0; i < keys.length; i++) {
            final int key = keys[i];
            Button button = button(labels[i]);
            button.setTextSize(compactPhone ? 15 : 19);
            if (quick != null && platform == null) {
                button.setTextSize(compactPhone ? 14 : 17);
                button.setIncludeFontPadding(false);
            }
            button.setPadding(0, 0, 0, 0);
            button.setGravity(Gravity.CENTER);
            button.setContentDescription(platform != null && navigationPage ? keyName(key) : getContext().getString(R.string.controls_phone_key, keyName(key)));
            button.setTooltipText(keyName(key));
            button.setBackground(states(ru.playsoftware.j2meloader.ui.AppPalette.color(getContext(), ru.playsoftware.j2meloader.R.color.phone_panel_alt)));
            if (quick != null && labels[i].contains("\n")) {
                button.setText(labels[i].substring(0, labels[i].indexOf('\n')));
            } else if (labels[i].contains("\n")) {
                SpannableString styled = new SpannableString(labels[i]);
                styled.setSpan(new RelativeSizeSpan(0.43f), labels[i].indexOf('\n') + 1, labels[i].length(), 0);
                button.setText(styled);
                button.setLineSpacing(0, 0.85f);
            }
            if (quick != null) {
                popup.control(button, false, false);
                if (platform != null && navigationPage) {
                    button.setTextSize(14);
                    button.setAutoSizeTextTypeUniformWithConfiguration(9, 15, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
                }
            }
            button.setOnClickListener(v -> bind(key));
            LayoutParams lp = new LayoutParams(0, LayoutParams.MATCH_PARENT, 1);
            if (i != 0) lp.setMargins(dp(5), 0, 0, 0);
            row.addView(button, lp);
            phoneKeys.put(key, button);
        }
    }

    public boolean handleKey(KeyEvent event) {
        int key = event.getKeyCode();
        if (capturedHeld.contains(key)) {
            if (event.getAction() == KeyEvent.ACTION_UP) {
                capturedHeld.remove(key);
                captureDpad.put(event.getDeviceId(), captureDpad.get(event.getDeviceId()) & ~ControllerInput.direction(key));
            }
            return true;
        }
        if (key == KeyEvent.KEYCODE_BACK) {
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                if (quick != null && listening) setListening(false);
                else listener.cancel();
            }
            return true;
        }
        if (listening && (KeyEvent.isGamepadButton(key) || ControllerInput.direction(key) != 0)) {
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                capturedHeld.add(key);
                int mask = captureDpad.get(event.getDeviceId()) | ControllerInput.direction(key);
                captureDpad.put(event.getDeviceId(), mask);
                int diagonal = ControllerInput.diagonal(mask, false);
                candidate = diagonal != 0 ? diagonal : key;
                handler.removeCallbacks(captured);
                handler.postDelayed(captured, 120);
            }
            return true;
        }
        if (key == KeyEvent.KEYCODE_BUTTON_L1 || key == KeyEvent.KEYCODE_BUTTON_R1) {
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                if (quick != null && sourcePane.getVisibility() == GONE) {
                    int delta = key == KeyEvent.KEYCODE_BUTTON_R1 ? 1 : -1;
                    select(sources.get(Math.floorMod(sources.indexOf(selected) + delta, sources.size())), false);
                    return true;
                }
                showGroup((sourceGroup + (key == KeyEvent.KEYCODE_BUTTON_R1 ? 1 : 2)) % 3);
                groupTabs.get(sourceGroup).requestFocusFromTouch();
            }
            return true;
        }
        if (ControllerInput.direction(key) != 0) {
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                int direction = key == 19 ? View.FOCUS_UP : key == 20 ? View.FOCUS_DOWN
                        : key == 21 ? View.FOCUS_LEFT : View.FOCUS_RIGHT;
                moveFocus(direction);
            }
            return true;
        }
        if (key == KeyEvent.KEYCODE_BUTTON_A || key == KeyEvent.KEYCODE_BUTTON_B) {
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                if (key == KeyEvent.KEYCODE_BUTTON_A) {
                    View focus = findFocus();
                    if (focus == null || focus == this) focus = sourceFocus();
                    focus.performClick();
                } else if (isInPhone(findFocus())) sourceFocus().requestFocusFromTouch();
                else listener.cancel();
            }
            return true;
        }
        return false;
    }

    private void moveFocus(int direction) {
        View focus = findFocus();
        if (focus == null || focus == this) {
            sourceFocus().requestFocusFromTouch();
            return;
        }
        View next = FocusFinder.getInstance().findNextFocus(this, focus, direction);
        if (next != null) next.requestFocusFromTouch();
    }

    private void showGroup(int group) {
        if (sourceGroup != group) sourceScroll.scrollTo(0, 0);
        sourceGroup = group;
        for (int i = 0; i < sourceList.getChildCount(); i++) {
            View child = sourceList.getChildAt(i);
            child.setVisibility(Integer.valueOf(group).equals(child.getTag())
                    && !(compactPhone && child instanceof TextView) ? VISIBLE : GONE);
        }
        for (int i = 0; i < groupTabs.size(); i++) groupTabs.get(i).setSelected(i == group);
        if (!Integer.valueOf(group).equals(rows.get(selected).getTag())) {
            for (Map.Entry<Integer,View> entry : rows.entrySet()) {
                if (Integer.valueOf(group).equals(entry.getValue().getTag())) {
                    selected = entry.getKey(); break;
                }
            }
            refresh();
        }
    }

    private boolean isInPhone(View focus) {
        while (focus != null) {
            if (focus == phone) return true;
            focus = focus.getParent() instanceof View ? (View) focus.getParent() : null;
        }
        return false;
    }

    public void captureAxes(MotionEvent event) {
        if (event.getActionMasked() != MotionEvent.ACTION_MOVE
                || !event.isFromSource(android.view.InputDevice.SOURCE_JOYSTICK)) return;
        ControllerMotion.Sticks axes = ControllerMotion.sticks(event);
        if (!listening) {
            int mask = ControllerInput.axisMask(axes.leftX, axes.leftY, 0);
            int direction = (mask & ControllerInput.UP) != 0 ? View.FOCUS_UP
                    : (mask & ControllerInput.DOWN) != 0 ? View.FOCUS_DOWN
                    : (mask & ControllerInput.LEFT) != 0 ? View.FOCUS_LEFT
                    : (mask & ControllerInput.RIGHT) != 0 ? View.FOCUS_RIGHT : 0;
            if (direction != navigationDirection) {
                navigationDirection = direction;
                handler.removeCallbacks(repeatNavigation);
                if (direction != 0) {
                    moveFocus(direction);
                    handler.postDelayed(repeatNavigation, 350);
                }
            }
            return;
        }
        int stick = ControllerInput.axisMask(axes.leftX, axes.leftY, 0);
        int hat = ControllerInput.axisMask(event.getAxisValue(MotionEvent.AXIS_HAT_X), event.getAxisValue(MotionEvent.AXIS_HAT_Y), 0);
        int right = ControllerInput.axisMask(axes.rightX, axes.rightY, 0);
        boolean useRight = hat == 0 && stick == 0;
        int mask = hat != 0 ? hat : stick != 0 ? stick : right;
        int input = useRight ? ControllerInput.rightDiagonal(mask) : ControllerInput.diagonal(mask, hat == 0);
        if (input == 0) {
            int[] codes = hat != 0 ? DPAD : useRight ? RIGHT_STICK : STICK;
            if ((mask & ControllerInput.UP) != 0) input = codes[0];
            else if ((mask & ControllerInput.DOWN) != 0) input = codes[1];
            else if ((mask & ControllerInput.LEFT) != 0) input = codes[2];
            else if ((mask & ControllerInput.RIGHT) != 0) input = codes[3];
        }
        if (input == 0 && Math.max(event.getAxisValue(MotionEvent.AXIS_LTRIGGER), event.getAxisValue(MotionEvent.AXIS_BRAKE)) > 0.55f) input = 104;
        if (input == 0 && Math.max(event.getAxisValue(MotionEvent.AXIS_RTRIGGER), event.getAxisValue(MotionEvent.AXIS_GAS)) > 0.55f) input = 105;
        if (input != 0 && input != candidate) {
            candidate = input;
            handler.removeCallbacks(captured);
            handler.postDelayed(captured, 120);
        }
    }

    private void setListening(boolean enabled) {
        navigationDirection = 0;
        handler.removeCallbacks(repeatNavigation);
        listening = enabled;
        candidate = 0;
        captureDpad.clear();
        handler.removeCallbacks(captured);
        String description = getContext().getString(enabled ? R.string.mapper_listening : R.string.mapper_detect);
        detect.setContentDescription(description);
        detect.setTooltipText(description);
        detect.setSelected(enabled);
        if (quick != null) quick.listening(enabled);
    }

    @Override protected void onDetachedFromWindow() {
        handler.removeCallbacksAndMessages(null);
        super.onDetachedFromWindow();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        post(() -> sourceFocus().requestFocusFromTouch());
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (!hasFocus) {
            navigationDirection = 0;
            handler.removeCallbacks(repeatNavigation);
        }
    }

    private TextView section(int title) {
        TextView label = text(getContext().getString(title), 11, CYAN);
        label.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        label.setLayoutParams(new LayoutParams(LayoutParams.MATCH_PARENT, dp(25)));
        return label;
    }

    private TextView text(String value, int size, int color) {
        TextView view = new TextView(getContext());
        view.setText(value);
        view.setTextColor(color);
        view.setTextSize(size);
        view.setLetterSpacing(0);
        return view;
    }

    public void setPlatform(PlatformControls platform) {
        if (platform == null) return;
        this.platform = platform;
        navigationPage = true;
        phoneHeading.setText(getContext().getString(R.string.edit_platform_buttons));
        rebuildPhone();
    }
    public void setSaveLabel(String label) {
        saveAction.setText(quick == null ? label : getContext().getString(R.string.pause_done));
    }

    private Button button(String label) {
        Button view = new Button(getContext());
        view.setText(label);
        view.setTextSize(13);
        view.setLetterSpacing(0);
        view.setAllCaps(false);
        view.setMinHeight(0); view.setMinimumHeight(0);
        view.setMinWidth(0); view.setMinimumWidth(0);
        view.setPadding(dp(8), 0, dp(8), 0);
        view.setTextColor(TEXT);
        view.setBackgroundTintList(null);
        view.setBackground(states(PANEL));
        view.setStateListAnimator(null);
        view.setFocusable(true);
        return view;
    }

    private Button iconButton(int icon, int title) {
        Button view = button("");
        view.setContentDescription(getContext().getString(title));
        view.setTooltipText(getContext().getString(title));
        view.setPadding(dp(10),0,dp(10),0);
        view.setCompoundDrawables(tinted(icon), null, null, null);
        return view;
    }

    private android.graphics.drawable.Drawable tinted(int resource) {
        android.graphics.drawable.Drawable icon = getContext().getDrawable(resource).mutate();
        icon.setTint(MUTED);
        icon.setBounds(0,0,dp(22),dp(22));
        return icon;
    }

    private StateListDrawable states(int color) {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed}, shape(ru.playsoftware.j2meloader.ui.AppPalette.color(getContext(), ru.playsoftware.j2meloader.R.color.btn_bg_pressed), AMBER, 6));
        states.addState(new int[]{android.R.attr.state_focused}, shape(ru.playsoftware.j2meloader.ui.AppPalette.color(getContext(), ru.playsoftware.j2meloader.R.color.focus_surface), CYAN, 6));
        states.addState(new int[]{android.R.attr.state_selected}, shape(ru.playsoftware.j2meloader.ui.AppPalette.color(getContext(), ru.playsoftware.j2meloader.R.color.selected_surface), AMBER, 6));
        states.addState(new int[]{}, shape(color, LINE, 6));
        return states;
    }

    private GradientDrawable shape(int color, int stroke, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));
        drawable.setStroke(dp(1), stroke);
        return drawable;
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
