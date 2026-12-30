// SPDX-License-Identifier: GPL-3.0-only
package android.app;

import android.content.DialogInterface;

/** Keep dismissed listeners callable to exercise late delivery. */
public final class AlertDialog implements DialogInterface {
    public static AlertDialog active;
    private OnClickListener start, cancel;
    private OnCancelListener back;

    public void dismiss() { if (active == this) active = null; }
    public void start() { start.onClick(this, -1); dismiss(); }
    public void cancel() { cancel.onClick(this, -2); dismiss(); }
    public void back() { back.onCancel(this); dismiss(); }

    public static final class Builder {
        private final AlertDialog dialog = new AlertDialog();
        public Builder(Activity owner) {}
        public Builder setTitle(CharSequence title) { return this; }
        public Builder setMessage(CharSequence message) { return this; }
        public Builder setPositiveButton(CharSequence text, OnClickListener action) {
            dialog.start = action;
            return this;
        }
        public Builder setNegativeButton(CharSequence text, OnClickListener action) {
            dialog.cancel = action;
            return this;
        }
        public Builder setOnCancelListener(OnCancelListener action) { dialog.back = action; return this; }
        public AlertDialog show() {
            if (active != null) throw new AssertionError("duplicate dialog");
            return active = dialog;
        }
    }
}
