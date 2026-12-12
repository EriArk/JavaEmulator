/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.input;

import android.app.AlertDialog;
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
            19,20,21,22, ControllerZones.LEFT_STICK, ControllerZones.RIGHT_STICK};
    private static String[] labels(Context context) {
        String pad = context.getString(R.string.controls_dpad);
        return new String[]{"A","B","X","Y","L1","R1","L2","R2","L3","R3","Start","Select",
            pad + " ↑", pad + " ↓", pad + " ←", pad + " →",
                context.getString(R.string.controls_left_stick), context.getString(R.string.controls_right_stick)};
    }

    public static void show(Context context, ProfileModel draft, Bitmap frame) {
        show(context, draft, frame, () -> {});
    }

    public static void show(Context context, ProfileModel draft, Bitmap frame, Runnable saved) {
        if (frame == null) {
            Toast.makeText(context, R.string.zone_frame_unavailable, Toast.LENGTH_SHORT).show();
            return;
        }
        Map<Integer,float[]> bindings = new LinkedHashMap<>();
        if (draft.controllerTouchZones != null) bindings.putAll(draft.controllerTouchZones);
        LinearLayout body = new LinearLayout(context);
        body.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(8 * context.getResources().getDisplayMetrics().density);
        body.setPadding(pad, pad, pad, pad);
        Spinner source = new Spinner(context);
        ArrayAdapter<String> choices = new ArrayAdapter<>(context, android.R.layout.simple_spinner_dropdown_item, labels(context));
        source.setAdapter(choices);
        LinearLayout row = new LinearLayout(context);
        row.addView(source, new LinearLayout.LayoutParams(0,-2,1));
        Button remove = new Button(context);
        remove.setText(R.string.zone_remove); remove.setAllCaps(false);
        row.addView(remove);
        body.addView(row);
        TextView hint = new TextView(context);
        body.addView(hint);
        Board board = new Board(context, frame, bindings);
        body.addView(board, new LinearLayout.LayoutParams(-1,0,1));
        Runnable update = () -> {
            hint.setText(board.selected < 0 ? R.string.zone_stick_hint : R.string.zone_button_hint);
            remove.setEnabled(bindings.containsKey(board.selected));
            board.invalidate();
        };
        board.changed = update;
        remove.setOnClickListener(v -> { bindings.remove(board.selected); update.run(); });
        source.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> p, View v, int index, long id) {
                board.selected = SOURCES[index];
                update.run();
            }
            public void onNothingSelected(AdapterView<?> p) {}
        });
        update.run();
        AlertDialog dialog = new AlertDialog.Builder(context).setTitle(R.string.controller_touch_zones)
                .setView(body).setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d,w) -> {
                    draft.controllerTouchZones = bindings.isEmpty() ? null : bindings;
                    saved.run();
                })
                .create();
        dialog.show();
        dialog.getWindow().setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
    }

    private static final class Board extends View {
        final Bitmap frame;
        final String[] sourceLabels;
        final Map<Integer,float[]> bindings;
        final RectF area = new RectF();
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        int selected = SOURCES[0];
        Runnable changed;
        float anchorX, anchorY;
        boolean tracking;
        Board(Context context, Bitmap frame, Map<Integer,float[]> bindings) {
            super(context); sourceLabels = labels(context); this.frame = frame; this.bindings = bindings;
            setContentDescription(context.getString(R.string.zone_game_screen));
            setBackgroundColor(Color.BLACK);
        }
        @Override protected void onSizeChanged(int w,int h,int oldW,int oldH) {
            float scale = Math.min((float)w/frame.getWidth(),(float)h/frame.getHeight());
            float halfW = frame.getWidth()*scale/2, halfH = frame.getHeight()*scale/2;
            area.set(w/2f-halfW,h/2f-halfH,w/2f+halfW,h/2f+halfH);
        }
        @Override protected void onDraw(Canvas canvas) {
            paint.setStyle(Paint.Style.FILL); paint.setColor(Color.WHITE);
            canvas.drawBitmap(frame,null,area,paint);
            for (int i=0;i<SOURCES.length;i++) {
                if (SOURCES[i] != selected) marker(canvas,i);
            }
            for (int i=0;i<SOURCES.length;i++) if (SOURCES[i] == selected) marker(canvas,i);
        }
        private void marker(Canvas canvas,int index) {
            int source = SOURCES[index];
            float[] b = bindings.get(source);
            if (b == null || b.length < 3) return;
            float x = area.left+b[0]*area.width(), y = area.top+b[1]*area.height();
            float dp = getResources().getDisplayMetrics().density;
            paint.setColor(source == selected ? Color.YELLOW : Color.WHITE);
            paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(2*dp);
            if (source < 0) canvas.drawCircle(x,y,b[2]*Math.min(area.width(),area.height()),paint);
            canvas.drawCircle(x,y,7*dp,paint);
            paint.setStyle(Paint.Style.FILL); paint.setTextSize(14*dp);
            paint.setShadowLayer(3*dp,0,0,Color.BLACK);
            float labelX = Math.max(area.left,Math.min(x+8*dp, area.right-paint.measureText(sourceLabels[index])));
            canvas.drawText(sourceLabels[index],labelX,Math.max(area.top+15*dp,y-5*dp),paint);
            paint.clearShadowLayer();
        }
        @Override public boolean onTouchEvent(MotionEvent e) {
            float x=e.getX(), y=e.getY();
            switch(e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    tracking = area.contains(x,y);
                    anchorX=x; anchorY=y;
                    return tracking;
                case MotionEvent.ACTION_UP:
                    if (!tracking) return false;
                    tracking=false;
                    float[] old=bindings.get(selected);
                    float radius=old != null && old.length>=3 ? old[2] : ControllerZones.DEFAULT_RADIUS;
                    float distance=(float)Math.hypot(x-anchorX,y-anchorY);
                    if (selected<0 && distance>ViewConfiguration.get(getContext()).getScaledTouchSlop())
                        radius=Math.max(.04f,Math.min(1,distance/Math.min(area.width(),area.height())));
                    bindings.put(selected,new float[]{(anchorX-area.left)/area.width(),(anchorY-area.top)/area.height(),radius});
                    changed.run(); performClick(); return true;
                case MotionEvent.ACTION_CANCEL: tracking=false; return true;
                default: return tracking;
            }
        }
        @Override public boolean performClick() { super.performClick(); return true; }
    }
}
