// SPDX-License-Identifier: Apache-2.0
package ru.playsoftware.j2meloader.input;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import javax.microedition.lcdui.graphics.CanvasWrapper;
import javax.microedition.lcdui.keyboard.LegacyLayout;
import javax.microedition.lcdui.keyboard.VirtualKeyboard;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.config.ProfilesManager;
import ru.playsoftware.j2meloader.ui.MenuAlertBuilder;

/** Edits the portable copy using the original snap and scale gestures. */
public final class LegacyKeypadEditor extends Dialog {
    private final ProfileModel target, draft;
    private final Runnable done;
    private EditorSave guard;
    private ru.playsoftware.j2meloader.config.GameEdits edits;
    private String scope;

    void bind(ru.playsoftware.j2meloader.config.GameEdits edits, String scope) {
        this.edits = edits;
        this.scope = scope;
    }

    @Override public void cancel() {
        if (guard == null) super.cancel(); else guard.leave(this::dismiss);
    }
    private final VirtualKeyboard keyboard;
    private final CanvasWrapper graphics = new CanvasWrapper(false);

    public static LegacyLayout capture(ProfileModel source) {
        VirtualKeyboard live = javax.microedition.util.ContextHolder.getVk();
        if (live != null && live.belongsTo(source)) return live.snapshot();
        VirtualKeyboard keyboard = new VirtualKeyboard(ProfilesManager.copy(source), true, null, null);
        try { return keyboard.snapshot(); } finally { keyboard.detach(); }
    }

    public static void select(ProfileModel profile) {
        if (profile.legacyKeypad == null)
            profile.legacyKeypad = capture(new ProfileModel((java.io.File) null));
        profile.touchLayout = TouchDeck.SHARED_LEGACY;
    }

    public LegacyKeypadEditor(Context c, ProfileModel target, Runnable done) {
        super(c, R.style.AppTheme_NoActionBar);
        this.target = target;
        this.done = done;
        draft = ProfilesManager.copy(target);
        select(draft);
        keyboard = new VirtualKeyboard(draft, true, null, null);
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        ru.playsoftware.j2meloader.ui.Immersive.install(getWindow());
        Context c = getContext();
        LinearLayout root = new LinearLayout(c);
        root.setOrientation(LinearLayout.VERTICAL);
        LinearLayout toolbar = new LinearLayout(c);
        root.addView(toolbar);
        Button tools = button(toolbar, getContext().getString(R.string.edit_move), () -> {});
        tools.setOnClickListener(v -> new MenuAlertBuilder(c).setTitle(getContext().getString(R.string.game_legacy_editor))
                .setItems(new String[]{getContext().getString(R.string.edit_move), getContext().getString(R.string.edit_resize), getContext().getString(R.string.edit_visible), getContext().getString(R.string.menu_opacity)}, (d, i) -> {
                    if (i < 2) {
                        keyboard.setLayoutEditMode(i == 0 ? VirtualKeyboard.LAYOUT_KEYS : VirtualKeyboard.LAYOUT_SCALES);
                        tools.setText(i == 0 ? getContext().getString(R.string.edit_move) : getContext().getString(R.string.edit_resize));
                    } else if (i == 2) visibility(); else opacity();
                }).show());
        button(toolbar, getContext().getString(R.string.game_cancel), this::cancel);
        if (edits != null) {
            Button save = button(toolbar, c.getString(R.string.save), () -> {});
            guard = new EditorSave(this, scope, () -> {
                draft.legacyKeypad = keyboard.snapshot();
                return edits.dirty(ru.playsoftware.j2meloader.config.GameEdits.Scope.LAYOUT, draft);
            }, new Runnable() {
                public void run() {
                    draft.legacyKeypad = keyboard.snapshot();
                    if (EditorSave.result(LegacyKeypadEditor.this, edits.save(
                            ru.playsoftware.j2meloader.config.GameEdits.Scope.LAYOUT, draft), this)) {
                        dismiss(); done.run();
                    }
                }
            });
            guard.bind(save);
        } else button(toolbar, getContext().getString(R.string.controls_use_layout), () -> {
            target.legacyKeypad = keyboard.snapshot();
            target.touchLayout = TouchDeck.SHARED_LEGACY;
            dismiss(); done.run();
        });
        View preview = new View(c) {
            @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
                if (w > 0 && h > 0) keyboard.resize(new RectF(0, 0, w, h), 0, 0, w,
                        keyboard.isPhone() ? h - keyboard.getPhoneKeyboardHeight(w, h) : h);
            }
            @Override protected void onDraw(Canvas canvas) {
                canvas.drawColor(0xff34434b); graphics.bind(canvas); keyboard.paint(graphics);
            }
            @Override public boolean onTouchEvent(MotionEvent e) {
                float x = e.getX(), y = e.getY();
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN: keyboard.pointerPressed(0, x, y); break;
                    case MotionEvent.ACTION_MOVE: keyboard.pointerDragged(0, x, y); break;
                    case MotionEvent.ACTION_UP: keyboard.pointerReleased(0, x, y); performClick(); break;
                }
                return true;
            }
            @Override public boolean performClick() { super.performClick(); return true; }
        };
        preview.setContentDescription(getContext().getString(R.string.controls_touch_preview));
        root.addView(preview, new LinearLayout.LayoutParams(-1, 0, 1));
        keyboard.setView(preview);
        keyboard.setLayoutEditMode(VirtualKeyboard.LAYOUT_KEYS);
        setContentView(root);
    }
    private Button button(LinearLayout row, String label, Runnable click) {
        Button button = new Button(getContext());
        button.setText(label); button.setAllCaps(false);
        button.setTextSize(14);
        button.setMinWidth(0); button.setMinimumWidth(0);
        int pad = Math.round(6 * getContext().getResources().getDisplayMetrics().density);
        button.setPadding(pad, pad, pad, pad);
        button.setMinHeight(8 * pad);
        button.setOnClickListener(v -> click.run());
        row.addView(button, new LinearLayout.LayoutParams(0, -2, 1));
        return button;
    }
    private void visibility() {
        boolean[] hidden = keyboard.getKeysVisibility(), shown = new boolean[hidden.length];
        for (int i = 0; i < hidden.length; i++) shown[i] = !hidden[i];
        new MenuAlertBuilder(getContext()).setTitle(getContext().getString(R.string.edit_visible))
                .setMultiChoiceItems(keyboard.getKeyNames(), shown, (d, i, yes) -> hidden[i] = !yes)
                .setPositiveButton(getContext().getString(R.string.controls_use_layout), (d, w) -> keyboard.setKeysVisibility(hidden))
                .setNegativeButton(getContext().getString(R.string.game_cancel), null).show();
    }
    private void opacity() {
        SeekBar alpha = new SeekBar(getContext());
        alpha.setMax(255); alpha.setProgress(draft.legacyKeypad.alpha);
        new MenuAlertBuilder(getContext()).setTitle(getContext().getString(R.string.menu_opacity)).setView(alpha)
                .setPositiveButton(getContext().getString(R.string.controls_use_layout), (d, w) -> {
                    draft.legacyKeypad.alpha = alpha.getProgress(); getWindow().getDecorView().invalidate();
                }).setNegativeButton(getContext().getString(R.string.game_cancel), null).show();
    }
    @Override public void show() { super.show(); getWindow().setLayout(-1, -1); }
    @Override public void dismiss() { keyboard.detach(); super.dismiss(); }
}
