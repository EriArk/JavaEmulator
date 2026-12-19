/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.input;

import android.app.Dialog;
import ru.playsoftware.j2meloader.ui.AppPalette;
import ru.playsoftware.j2meloader.ui.ConsoleSurface;
import ru.playsoftware.j2meloader.ui.MenuLayout;
import android.content.Context;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.util.LinkedHashMap;
import java.util.Map;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.config.ProfileModel;

/** Edits a detached per-game draft against an unrotated guest frame. */
public final class TouchZoneEditor {
    private TouchZoneEditor() {}
    private static final int[] SOURCES = {96,97,99,100,102,103,104,105,106,107,108,109,
            ControllerZones.DPAD_STICK, 19,20,21,22, ControllerZones.LEFT_STICK, ControllerZones.RIGHT_STICK};
    private static String[] labels(Context context) {
        String pad = context.getString(R.string.controls_dpad);
        return new String[]{"A","B","X","Y","L1","R1","L2","R2","L3","R3","Start","Select",
            context.getString(R.string.zone_dpad_stick), pad + " ↑", pad + " ↓", pad + " ←", pad + " →",
                context.getString(R.string.controls_left_stick), context.getString(R.string.controls_right_stick)};
    }

    public static void show(Context context, ProfileModel draft, Bitmap frame) {
        show(context, draft, frame, () -> {});
    }

    public static void show(Context context, ProfileModel draft, Bitmap frame, Runnable saved) {
        open(context, draft, frame, saved, null, null);
    }

    static Dialog open(Context context, ProfileModel draft, Bitmap frame, Runnable saved) {
        return open(context, draft, frame, saved, null, null);
    }

    static Dialog open(Context context, ProfileModel draft, Bitmap frame, Runnable saved,
                       ru.playsoftware.j2meloader.config.GameEdits edits, String game) {
        if (frame == null) {
            Toast.makeText(context, R.string.zone_frame_unavailable, Toast.LENGTH_SHORT).show();
            return null;
        }
        Map<Integer,float[]> bindings = new LinkedHashMap<>();
        if (draft.controllerTouchZones != null) bindings.putAll(draft.controllerTouchZones);
        ru.playsoftware.j2meloader.ui.ModernPopup popup = ru.playsoftware.j2meloader.ui.ModernPopup.forContext(context);
        Board board = new Board(context, frame, bindings);
        EditorSave[] guard = new EditorSave[1];
        Dialog dialog = new Dialog(context) {
            @Override public void cancel() {
                if (guard[0] == null) super.cancel(); else guard[0].leave(this::dismiss);
            }
            @Override public boolean dispatchGenericMotionEvent(MotionEvent event) {
                if (board.listening && event.isFromSource(InputDevice.SOURCE_JOYSTICK)) {
                    board.identify(event);
                    return true;
                }
                return super.dispatchGenericMotionEvent(event);
            }
        };
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setTitle(R.string.controller_touch_zones);
        int pad = Math.round(8 * context.getResources().getDisplayMetrics().density);
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(AppPalette.color(context, R.color.background));
        root.setPadding(pad, pad, pad, pad);
        LinearLayout header = new LinearLayout(context);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(context);
        title.setText(popup == null ? R.string.controller_touch_zones : R.string.pause_zones);
        if (edits != null) title.setText(title.getText() + " · " + game);
        title.setAccessibilityHeading(true);
        title.setTextColor(AppPalette.color(context, R.color.text_primary));
        title.setTextSize(17);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setPaddingRelative(pad, 0, pad, 0);
        title.setMaxLines(2);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        Button cancel = action(context, R.string.game_cancel, pad);
        cancel.setId(android.R.id.button2);
        cancel.setOnClickListener(v -> dialog.cancel());
        header.addView(cancel);
        Button save = action(context, android.R.string.ok, pad);
        save.setId(android.R.id.button1);
        if (popup == null) save.setSelected(true);
        else {
            popup.control(cancel, false, true);
            save.setText(R.string.pause_done);
            popup.primary(save);
        }
        save.setOnClickListener(v -> {
            if (board.aiming) board.place();
            draft.controllerTouchZones = bindings.isEmpty() ? null : bindings;
            dialog.dismiss();
            saved.run();
        });
        if (edits != null) {
            save.setText(R.string.save);
            ProfileModel scratch = ru.playsoftware.j2meloader.config.ProfilesManager.copy(draft);
            com.google.gson.Gson json = new com.google.gson.Gson();
            String initial = json.toJson(bindings);
            guard[0] = new EditorSave(dialog, game, () -> board.aiming || !initial.equals(json.toJson(bindings)),
                    new Runnable() {
                public void run() {
                    if (board.aiming) board.place();
                    scratch.controllerTouchZones = bindings.isEmpty() ? null : bindings;
                    if (EditorSave.result(dialog, edits.save(ru.playsoftware.j2meloader.config.GameEdits.Scope.ZONES,
                            scratch), this)) { dialog.dismiss(); saved.run(); }
                }
            });
            guard[0].bind(save);
        }
        header.addView(save);
        root.addView(header, -1, -2);

        ScrollView controls = new ScrollView(context);
        LinearLayout fields = new LinearLayout(context);
        fields.setOrientation(LinearLayout.VERTICAL);
        fields.setPadding(pad, pad, pad, pad);
        controls.addView(fields);
        LinearLayout body = new LinearLayout(context) {
            @Override protected void onMeasure(int w, int h) {
                int width = MeasureSpec.getSize(w), height = MeasureSpec.getSize(h);
                boolean side = width >= 46 * pad && (width >= height * 1.25f || height < 35 * pad);
                if (getOrientation() != (side ? HORIZONTAL : VERTICAL)) setOrientation(side ? HORIZONTAL : VERTICAL);
                LayoutParams screen = (LayoutParams) board.getLayoutParams();
                screen.width = side ? 0 : LayoutParams.MATCH_PARENT;
                screen.height = side ? LayoutParams.MATCH_PARENT : 0;
                LayoutParams tools = (LayoutParams) controls.getLayoutParams();
                int sideWidth = popup == null ? Math.min(36 * pad, Math.round(width * .42f))
                        : Math.min(40 * pad, Math.round(width * .50f));
                tools.width = side ? sideWidth : LayoutParams.MATCH_PARENT;
                tools.height = side ? LayoutParams.MATCH_PARENT : LayoutParams.WRAP_CONTENT;
                if (!side) {
                    controls.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                            MeasureSpec.makeMeasureSpec(height / 2, MeasureSpec.AT_MOST));
                    tools.height = controls.getMeasuredHeight();
                }
                super.onMeasure(w, h);
            }
        };
        body.addView(board, new LinearLayout.LayoutParams(0, -1, 1));
        body.addView(controls, new LinearLayout.LayoutParams(-1, -2));
        root.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
        Spinner source;
        if (popup == null) {
            source = new Spinner(context, Spinner.MODE_DROPDOWN);
            source.setContentDescription(context.getString(R.string.touch_mapping_button));
            GameMenuDialog.styleChoices(source, labels(context), true);
            fields.addView(source, -1, -2);
        } else {
            Button detect = action(context, R.string.mapper_detect, pad);
            board.bar = new BindingBar(context, detect, index -> board.choose(SOURCES[index]));
            source = board.bar.picker;
            detect.setOnClickListener(v -> board.listen(!board.listening));
            fields.addView(board.bar, -1, -2);
        }
        TextView hint = new TextView(context);
        hint.setPadding(pad, pad, pad, pad);
        hint.setTextColor(AppPalette.color(context, R.color.text_secondary));
        hint.setTextSize(14);
        fields.addView(hint);
        Button remove = action(context, R.string.zone_remove, pad);
        Button aim = action(context, R.string.pause_position, pad);
        Button undo = action(context, R.string.mapper_undo, pad);
        if (popup == null) fields.addView(remove, -1, -2);
        else {
            LinearLayout commands = new LinearLayout(context);
            commands.setBaselineAligned(false);
            popup.control(aim, false, false);
            popup.control(remove, false, true);
            popup.control(undo, false, true);
            for (Button command : new Button[]{aim, remove}) {
                command.setTextSize(13);
                command.setTypeface(Typeface.DEFAULT);
                command.setMinHeight(6*pad);
                command.setPadding(pad/2, pad, pad/2, pad);
            }
            commands.setPadding(0, pad/2, 0, 0);
            aim.setOnClickListener(v -> {
                aim.requestFocusFromTouch();
                board.aim(!board.aiming);
            });
            undo.setOnClickListener(v -> board.undo());
            undo.setMinWidth(0);
            undo.setMinimumWidth(0);
            undo.setText("");
            undo.setContentDescription(context.getString(R.string.mapper_undo));
            undo.setTooltipText(undo.getContentDescription());
            android.graphics.drawable.Drawable icon = context.getDrawable(android.R.drawable.ic_menu_revert).mutate();
            icon.setTint(popup.accent());
            icon.setBounds(0, 0, 3*pad, 3*pad);
            undo.setCompoundDrawables(icon, null, null, null);
            commands.addView(aim, new LinearLayout.LayoutParams(0, -2, 1));
            commands.addView(remove, new LinearLayout.LayoutParams(0, -2, 1));
            commands.addView(undo, 6*pad, -2);
            fields.addView(commands, 1);
            hint.setTextSize(13);
        }
        Runnable update = () -> {
            boolean separate = ControllerInput.direction(board.selected) != 0;
            hint.setText(board.selected == ControllerZones.DPAD_STICK ? R.string.zone_dpad_hint
                    : separate && bindings.containsKey(ControllerZones.DPAD_STICK) ? R.string.zone_dpad_restore
                    : board.selected < 0 ? R.string.zone_stick_hint : R.string.zone_button_hint);
            if (board.bar != null) {
                String[] options = labels(context);
                for (int i = 0; i < SOURCES.length; i++) {
                    float[] b = bindings.get(SOURCES[i]);
                    if (b != null && b.length >= 3 && !(bindings.containsKey(ControllerZones.DPAD_STICK)
                            && ControllerInput.direction(SOURCES[i]) != 0)) {
                        options[i] += "  ·  " + Math.round(b[0]*100) + "%  " + Math.round(b[1]*100) + "%";
                    }
                }
                board.bar.update(options, indexOf(board.selected));
                undo.setEnabled(board.previous != null);
                undo.setAlpha(undo.isEnabled() ? 1 : .4f);
                aim.setSelected(board.aiming);
                if (board.aiming) {
                    hint.setText(context.getString(R.string.pause_aim) + (board.selected < 0
                            ? "\n" + context.getString(R.string.pause_radius) : ""));
                }
            }
            remove.setEnabled(bindings.containsKey(board.selected));
            if (popup != null) remove.setAlpha(remove.isEnabled() ? 1 : .45f);
            board.invalidate();
        };
        board.changed = update;
        remove.setOnClickListener(v -> {
            board.snapshot();
            board.listen(false);
            board.aim(false);
            bindings.remove(board.selected);
            update.run();
        });
        if (popup == null) source.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> p, View v, int index, long id) {
                board.tracking = false;
                board.selected = SOURCES[index];
                controls.scrollTo(0, 0);
                update.run();
            }
            public void onNothingSelected(AdapterView<?> p) {}
        });
        if (bindings.containsKey(ControllerZones.DPAD_STICK)) {
            board.selected = ControllerZones.DPAD_STICK;
            if (popup == null) source.setSelection(indexOf(board.selected));
        }
        update.run();
        dialog.setContentView(root);
        Window window = dialog.getWindow();
        window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        window.setLayout(-1, -1);
        MenuLayout.watchDialog(dialog);
        dialog.setOnKeyListener((d, key, event) -> {
            if (board.bar != null && board.handle(key, event)) return true;
            if (key != KeyEvent.KEYCODE_BUTTON_B && key != KeyEvent.KEYCODE_BUTTON_A) return false;
            if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) {
                if (key == KeyEvent.KEYCODE_BUTTON_B) dialog.cancel();
                else {
                    View focus = dialog.getCurrentFocus();
                    if (focus != null && focus.isClickable()) focus.performClick();
                    else source.requestFocusFromTouch();
                }
            }
            return true;
        });
        dialog.show();
        source.requestFocusFromTouch();
        return dialog;
    }

    private static Button action(Context context, int label, int pad) {
        Button button = new Button(context);
        ConsoleSurface.apply(button, ConsoleSurface.Kind.KEY);
        button.setTextColor(AppPalette.color(context, R.color.text_primary));
        button.setText(label);
        button.setAllCaps(false);
        button.setMinHeight(6 * pad);
        button.setMinWidth(7 * pad);
        button.setMinimumWidth(7 * pad);
        button.setPadding(pad, pad, pad, pad);
        return button;
    }

    private static int indexOf(int source) {
        for (int i = 0; i < SOURCES.length; i++) if (SOURCES[i] == source) return i;
        throw new IllegalArgumentException("Unknown touch source");
    }

    private static final class Board extends View {
        final Bitmap frame;
        final String[] sourceLabels;
        final Map<Integer,float[]> bindings;
        final RectF area = new RectF();
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        int selected = SOURCES[0];
        Runnable changed;
        float anchorX, anchorY, radius;
        boolean tracking, aiming, listening;
        BindingBar bar;
        Map<Integer,float[]> previous;
        int previousSource;
        private int captured = KeyEvent.KEYCODE_UNKNOWN;

        void choose(int code) {
            listen(false);
            if (selected == code) return;
            tracking = aiming = false;
            selected = code;
            changed.run();
        }

        void listen(boolean enabled) {
            listening = enabled;
            if (enabled) aim(false);
            if (bar != null) bar.listening(enabled);
        }

        void identify(MotionEvent e) {
            ControllerMotion.Sticks s = ControllerMotion.sticks(e);
            if (ControllerInput.axisMask(s.leftX, s.leftY, 0) != 0) choose(ControllerZones.LEFT_STICK);
            else if (ControllerInput.axisMask(s.rightX, s.rightY, 0) != 0) choose(ControllerZones.RIGHT_STICK);
            else if (Math.max(e.getAxisValue(MotionEvent.AXIS_LTRIGGER), e.getAxisValue(MotionEvent.AXIS_BRAKE)) > .55f) choose(104);
            else if (Math.max(e.getAxisValue(MotionEvent.AXIS_RTRIGGER), e.getAxisValue(MotionEvent.AXIS_GAS)) > .55f) choose(105);
            else {
                int hat = ControllerInput.axisMask(e.getAxisValue(MotionEvent.AXIS_HAT_X), e.getAxisValue(MotionEvent.AXIS_HAT_Y), 0);
                if (hat != 0) choose((hat & ControllerInput.UP) != 0 ? 19 : (hat & ControllerInput.DOWN) != 0 ? 20
                        : (hat & ControllerInput.LEFT) != 0 ? 21 : 22);
            }
        }

        void aim(boolean enabled) {
            aiming = tracking = enabled;
            if (enabled) {
                listen(false);
                float[] b = bindings.get(selected);
                if (b == null || b.length < 3) b = new float[]{.5f,.5f,ControllerZones.DEFAULT_RADIUS};
                anchorX = area.left + b[0]*area.width();
                anchorY = area.top + b[1]*area.height();
                radius = b[2];
            }
            changed.run();
        }

        boolean handle(int key, KeyEvent e) {
            boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
            if (key == captured && key != KeyEvent.KEYCODE_UNKNOWN) {
                if (!down) captured = KeyEvent.KEYCODE_UNKNOWN;
                return true;
            }
            if (listening) {
                if (key == KeyEvent.KEYCODE_BACK) {
                    if (!down) listen(false);
                    return true;
                }
                for (int code : SOURCES) if (code == key) {
                    if (down) { captured = key; choose(key); }
                    return true;
                }
                return false;
            }
            if (!aiming) return false;
            if (key == KeyEvent.KEYCODE_BUTTON_A || key == KeyEvent.KEYCODE_DPAD_CENTER || key == KeyEvent.KEYCODE_ENTER) {
                if (!down && !e.isCanceled()) place();
            } else if (key == KeyEvent.KEYCODE_BUTTON_B || key == KeyEvent.KEYCODE_BACK) {
                if (!down) aim(false);
            } else if (down) {
                float step = Math.max(1, Math.min(area.width(), area.height()) * (e.getRepeatCount() > 3 ? .04f : .008f));
                switch (key) {
                    case KeyEvent.KEYCODE_DPAD_LEFT: anchorX = Math.max(area.left, anchorX-step); break;
                    case KeyEvent.KEYCODE_DPAD_RIGHT: anchorX = Math.min(area.right, anchorX+step); break;
                    case KeyEvent.KEYCODE_DPAD_UP: anchorY = Math.max(area.top, anchorY-step); break;
                    case KeyEvent.KEYCODE_DPAD_DOWN: anchorY = Math.min(area.bottom, anchorY+step); break;
                    case KeyEvent.KEYCODE_BUTTON_L1: if (selected < 0) radius = Math.max(.04f, radius-.02f); break;
                    case KeyEvent.KEYCODE_BUTTON_R1: if (selected < 0) radius = Math.min(1, radius+.02f); break;
                    default: return false;
                }
                invalidate();
            }
            return true;
        }

        // Binding arrays are replaced, never edited in place. Restore the whole D-pad mode on undo.
        void snapshot() {
            previous = new LinkedHashMap<>(bindings);
            previousSource = selected;
        }
        void undo() {
            if (previous == null) return;
            bindings.clear();
            bindings.putAll(previous);
            previous = null;
            tracking = aiming = false;
            listen(false);
            selected = previousSource;
            changed.run();
        }
        void place() {
            if (area.isEmpty()) return;
            snapshot();
            tracking = aiming = false;
            if (ControllerInput.direction(selected) != 0) bindings.remove(ControllerZones.DPAD_STICK);
            bindings.put(selected,new float[]{(anchorX-area.left)/area.width(),(anchorY-area.top)/area.height(),radius});
            changed.run();
        }
        Board(Context context, Bitmap frame, Map<Integer,float[]> bindings) {
            super(context); sourceLabels = labels(context); this.frame = frame; this.bindings = bindings;
            setContentDescription(context.getString(R.string.zone_game_screen));
            setBackgroundColor(Color.BLACK);
        }
        @Override protected void onSizeChanged(int w,int h,int oldW,int oldH) {
            // The hint and source label can reflow while the cursor is active.
            float nx = area.isEmpty() ? .5f : (anchorX-area.left)/area.width();
            float ny = area.isEmpty() ? .5f : (anchorY-area.top)/area.height();
            float scale = Math.min((float)w/frame.getWidth(),(float)h/frame.getHeight());
            float halfW = frame.getWidth()*scale/2, halfH = frame.getHeight()*scale/2;
            area.set(w/2f-halfW,h/2f-halfH,w/2f+halfW,h/2f+halfH);
            if (tracking) {
                anchorX = area.left + nx*area.width();
                anchorY = area.top + ny*area.height();
            }
        }
        private final java.util.ArrayList<android.graphics.RectF> occupied = new java.util.ArrayList<>();
        @Override protected void onDraw(Canvas canvas) {
            occupied.clear();
            paint.setStyle(Paint.Style.FILL); paint.setColor(Color.WHITE);
            canvas.drawBitmap(frame,null,area,paint);
            for (int i=0;i<SOURCES.length;i++) if (SOURCES[i] != selected) marker(canvas,i,false);
            for (int i=0;i<SOURCES.length;i++) if (SOURCES[i] == selected) marker(canvas,i,false);
            // Place the active label first, then fit neighbours around all marker centres.
            for (int i=0;i<SOURCES.length;i++) if (SOURCES[i] == selected) marker(canvas,i,true);
            for (int i=0;i<SOURCES.length;i++) if (SOURCES[i] != selected) marker(canvas,i,true);
        }
        private void marker(Canvas canvas,int index,boolean caption) {
            int source = SOURCES[index];
            if (ControllerInput.direction(source) != 0 && bindings.containsKey(ControllerZones.DPAD_STICK)
                    && !(tracking && source == selected)) return;
            boolean preview = tracking && source == selected;
            float[] b = bindings.get(source);
            if (!preview && (b == null || b.length < 3)) return;
            float x = preview ? anchorX : area.left + b[0] * area.width();
            float y = preview ? anchorY : area.top + b[1] * area.height();
            float dp = getResources().getDisplayMetrics().density;
            paint.setColor(source == selected ? Color.YELLOW : Color.WHITE);
            paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(2*dp);
            if (!caption && source < 0) {
                float reach = (preview ? radius : b[2]) * Math.min(area.width(), area.height());
                paint.setStyle(Paint.Style.FILL);
                paint.setAlpha(45);
                canvas.drawCircle(x, y, reach, paint);
                paint.setAlpha(255);
                paint.setStyle(Paint.Style.STROKE);
                canvas.drawCircle(x, y, reach, paint);
                if (source == ControllerZones.DPAD_STICK) {
                    canvas.drawLine(x - reach, y, x + reach, y, paint);
                    canvas.drawLine(x, y - reach, x, y + reach, paint);
                }
            }
            if (!caption) {
                canvas.drawCircle(x,y,7*dp,paint);
                occupied.add(new android.graphics.RectF(x-8*dp,y-8*dp,x+8*dp,y+8*dp));
                return;
            }
            paint.setStyle(Paint.Style.FILL); paint.setTextSize(14*dp);
            paint.setShadowLayer(3*dp,0,0,Color.BLACK);
            if (source == ControllerZones.DPAD_STICK) { paint.clearShadowLayer(); return; }
            String label = sourceLabels[index];
            if (ControllerInput.direction(source) != 0) label = label.substring(label.length() - 1);
            if (source == ControllerZones.LEFT_STICK) label = "L";
            if (source == ControllerZones.RIGHT_STICK) label = "R";
            float w = paint.measureText(label)+4*dp, h = 19*dp;
            android.graphics.RectF box = new android.graphics.RectF(0,0,w,h);
            for (int side=0;side<4;side++) {
                float left = side == 0 ? x+9*dp : side == 1 ? x-9*dp-w : x-w/2;
                float top = side == 2 ? y-9*dp-h : side == 3 ? y+9*dp : y-h/2;
                box.offsetTo(Math.max(area.left,Math.min(left,area.right-w)),
                        Math.max(area.top,Math.min(top,area.bottom-h)));
                boolean clear = true;
                for (android.graphics.RectF busy : occupied) {
                    if (android.graphics.RectF.intersects(busy,box)) { clear=false; break; }
                }
                if (!clear) continue;
                occupied.add(box);
                canvas.drawText(label,box.left+2*dp,box.top+14*dp,paint);
                break;
            }
            paint.clearShadowLayer();
        }
        @Override public boolean onTouchEvent(MotionEvent e) {
            float x=e.getX(), y=e.getY();
            switch(e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    if (aiming) aim(false);
                    listen(false);
                    tracking = area.contains(x,y);
                    anchorX=x; anchorY=y;
                    float[] old = bindings.get(selected);
                    radius = old != null && old.length >= 3 ? old[2] : ControllerZones.DEFAULT_RADIUS;
                    invalidate();
                    return tracking;
                case MotionEvent.ACTION_MOVE:
                case MotionEvent.ACTION_UP:
                    if (!tracking) return false;
                    float distance = (float) Math.hypot(x - anchorX, y - anchorY);
                    if (selected < 0 && distance > ViewConfiguration.get(getContext()).getScaledTouchSlop())
                        radius = Math.max(.04f, Math.min(1, distance / Math.min(area.width(), area.height())));
                    invalidate();
                    if (e.getActionMasked() == MotionEvent.ACTION_MOVE) return true;
                    place(); performClick(); return true;
                case MotionEvent.ACTION_CANCEL: tracking=false; invalidate(); return true;
                default: return tracking;
            }
        }
        @Override public boolean performClick() { super.performClick(); return true; }
    }
}
