// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.input;

import android.app.Dialog;
import android.view.View;
import android.widget.Toast;
import java.util.function.BooleanSupplier;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.ui.MenuAlertBuilder;

/** A user exit may prompt. Lifecycle teardown must never accept or reject edits. */
final class EditorSave {
    private final Dialog owner;
    private final String game;
    private final BooleanSupplier dirty;
    private final Runnable save;

    EditorSave(Dialog owner, String game, BooleanSupplier dirty, Runnable save) {
        this.owner = owner;
        this.game = game;
        this.dirty = dirty;
        this.save = save;
    }

    private BooleanSupplier needsTest = () -> false;
    private String testLabel;
    private Runnable updateLabel;

    void setTestLabel(BooleanSupplier risk, String name, android.widget.Button primary, View secondary) {
        needsTest = risk;
        testLabel = name;
        updateLabel = () -> {
            boolean protectedTrial = risk.getAsBoolean();
            String label = protectedTrial ? name : owner.getContext().getString(R.string.save);
            if (!label.contentEquals(primary.getText())) primary.setText(label);
            secondary.setVisibility(protectedTrial ? View.GONE : View.VISIBLE);
        };
    }

    void leave(Runnable discard) {
        if (!dirty.getAsBoolean()) { discard.run(); return; }
        android.content.Context c = owner.getContext();
        new MenuAlertBuilder(c).setTitle(c.getString(R.string.edit_save_question, game))
                .setPositiveButton(needsTest.getAsBoolean() ? testLabel : c.getString(R.string.save), (d, i) -> save.run())
                .setNeutralButton(R.string.edit_discard, (d, i) -> discard.run())
                .setNegativeButton(R.string.edit_continue, null).show();
    }

    static boolean result(Dialog owner, boolean success, Runnable retry) {
        if (success) Toast.makeText(owner.getContext(), R.string.edit_saved_here, Toast.LENGTH_SHORT).show();
        else new MenuAlertBuilder(owner.getContext()).setMessage(R.string.game_save_settings_failed)
                .setPositiveButton(R.string.helper_retry, (d, i) -> retry.run())
                .setNegativeButton(R.string.edit_continue, null).show();
        return success;
    }

    void bind(View button) {
        button.setOnClickListener(v -> save.run());
        // Coalesce redraws from drag and focus animations. Never serialize on every frame.
        Runnable refresh = () -> {
            if (updateLabel != null) updateLabel.run();
            boolean enabled = dirty.getAsBoolean();
            if (button.isEnabled() == enabled && (enabled || button.getAlpha() < 1f)) return;
            button.setEnabled(enabled);
            button.setAlpha(enabled ? 1f : .48f);
        };
        button.setEnabled(false);
        button.setAlpha(.48f);
        View.OnAttachStateChangeListener watch = new View.OnAttachStateChangeListener() {
            boolean pending;
            final android.view.ViewTreeObserver.OnPreDrawListener listener = () -> {
                if (!pending) {
                    pending = true;
                    button.postDelayed(() -> {
                        pending = false;
                        if (button.isAttachedToWindow()) refresh.run();
                    }, 90);
                }
                return true;
            };
            public void onViewAttachedToWindow(View v) {
                v.getViewTreeObserver().addOnPreDrawListener(listener);
            }
            public void onViewDetachedFromWindow(View v) {
                v.getViewTreeObserver().removeOnPreDrawListener(listener);
            }
        };
        button.addOnAttachStateChangeListener(watch);
        if (button.isAttachedToWindow()) watch.onViewAttachedToWindow(button);
    }
}
