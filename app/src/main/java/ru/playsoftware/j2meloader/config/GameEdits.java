// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.config;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import ru.playsoftware.j2meloader.input.TouchLayoutEditor;

/** One game, one effective entry state. An editor can commit just its part of the parent draft. */
public final class GameEdits {
    public enum Scope { PAGE, LAYOUT, MAPPING, ZONES, HANDLE, FEEDBACK }
    private static final Gson JSON = new Gson();
    private final ProfileModel current, entry;
    public final ProfileModel draft;
    private final Runnable applied;

    public GameEdits(ProfileModel current, ProfileModel draft, Runnable applied) {
        this.current = current;
        this.draft = draft;
        this.entry = ProfilesManager.copy(draft);
        this.applied = applied;
    }

    private static JsonObject fields(ProfileModel model) {
        return JSON.toJsonTree(model).getAsJsonObject();
    }

    private static Set<String> changes(JsonObject before, JsonObject after) {
        Set<String> keys = new HashSet<>(before.keySet());
        keys.addAll(after.keySet());
        keys.removeIf(key -> Objects.equals(before.get(key), after.get(key)));
        return keys;
    }

    private static void patch(ProfileModel target, JsonObject values, Set<String> keys) {
        JsonObject merged = fields(target);
        for (String key : keys) {
            if (values.has(key)) merged.add(key, values.get(key));
            else merged.remove(key);
        }
        ProfileModel updated = JSON.fromJson(merged, ProfileModel.class);
        updated.sharedRoot = target.sharedRoot;
        // JSON patches omit the resolved profile's transient button classification.
        updated.copyAutomaticUnbound(target);
        ProfilesManager.copyInto(updated, target);
    }

    ProfileModel candidate(Scope scope, ProfileModel editor) {
        if (scope == Scope.PAGE) return editor;
        ProfileModel result = ProfilesManager.copy(entry);
        switch (scope) {
            case LAYOUT:
                restoreLayoutDraft(editor, result);
                result.controlMode = editor.controlMode;
                break;
            case HANDLE: TouchLayoutEditor.copyHandle(editor, result); break;
            case MAPPING:
                result.keyMappingProfiles = editor.keyMappingProfiles;
                result.activeKeyMappingProfile = editor.activeKeyMappingProfile;
                result.keyMappings = editor.keyMappings;
                break;
            case ZONES: result.controllerTouchZones = editor.controllerTouchZones; break;
            case FEEDBACK: result.vkFeedback = editor.vkFeedback; break;
        }
        return result;
    }

    /** Copy the layout and explicit template choices, without unrelated parent edits. */
    public void restoreLayoutDraft(ProfileModel editor, ProfileModel result) {
        TouchLayoutEditor.copyLayout(editor, result);
        // A confirmed template adds explicit overrides even for identical values.
        // Ignore pending parent edits and the toolbar, which copyLayout leaves alone.
        if (editor.sharedOverrides == null || editor.sharedOverrides.equals(draft.sharedOverrides)) return;
        JsonObject layout = TouchTemplate.values(result);
        for (String key : layout.keySet()) {
            if (!editor.sharedOverrides.has(key) || draft.sharedOverrides != null && draft.sharedOverrides.has(key)
                    || key.equals("compactGameBar") || key.equals("dockGameBar")) continue;
            if (result.sharedOverrides == null) result.sharedOverrides = new JsonObject();
            // The player may have edited the copied button again before saving.
            result.sharedOverrides.add(key, layout.get(key));
        }
    }

    public boolean dirty(Scope scope, ProfileModel editor) {
        return !fields(entry).equals(fields(candidate(scope, editor)));
    }

    public static boolean timed(ProfileModel trial) {
        if (trial.previewBaseline == null) return false;
        ProfileModel old = trial.previewBaseline;
        return risky(old, trial) || old.screenWidth != trial.screenWidth || old.screenHeight != trial.screenHeight
                || old.getRetroShader() != trial.getRetroShader()
                || !JSON.toJsonTree(old.shader).equals(JSON.toJsonTree(trial.shader));
    }

    public static boolean testingControls(ProfileModel trial) {
        ProfileModel old = trial.previewBaseline;
        return old != null && (!SharedProfiles.CONTROLS.values(old).equals(SharedProfiles.CONTROLS.values(trial))
                || !SharedProfiles.PHYSICAL.values(old).equals(SharedProfiles.PHYSICAL.values(trial))
                || old.controlMode != trial.controlMode || old.gameHandleVisible != trial.gameHandleVisible);
    }

    public boolean protectedChange() { return risky(entry, draft); }

    private static boolean risky(ProfileModel entry, ProfileModel draft) {
        return draft.graphicsMode != entry.graphicsMode || draft.immediateMode != entry.immediateMode
                || draft.parallelRedrawScreen != entry.parallelRedrawScreen
                || !Objects.equals(draft.systemProperties, entry.systemProperties)
                || draft.symbianScreenPreset != entry.symbianScreenPreset;
    }

    // Save only pending edits. Reopening a picker must not roll back a newer disk config.
    public String snapshot() {
        JsonObject before = fields(entry), after = fields(draft), delta = new JsonObject();
        for (String key : changes(before, after)) delta.add(key, after.get(key));
        return delta.toString();
    }

    public void restore(String state) {
        JsonObject delta = JSON.fromJson(state, JsonObject.class);
        patch(draft, delta, delta.keySet());
    }

    public void discard() { ProfilesManager.copyInto(entry, draft); }

    // Keep one local undo record. A later unrelated change is never overwritten by Undo.
    private android.util.AtomicFile history() {
        return new android.util.AtomicFile(new java.io.File(current.dir, "last-game-edit.json"));
    }

    public boolean hasPrevious() {
        return current.dir != null && !ProfilesManager.isPreview(current) && history().getBaseFile().isFile();
    }

    private void remember(JsonObject before, JsonObject after, Set<String> keys) {
        JsonObject old = new JsonObject(), saved = new JsonObject();
        for (String key : keys) {
            if (before.has(key)) old.add(key, before.get(key));
            if (after.has(key)) saved.add(key, after.get(key));
        }
        JsonObject record = new JsonObject();
        record.add("old", old);
        record.add("saved", saved);
        android.util.AtomicFile file = history();
        java.io.FileOutputStream out = null;
        try {
            out = file.startWrite();
            out.write(record.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            file.finishWrite(out);
        } catch (java.io.IOException e) {
            file.failWrite(out);
            android.util.Log.w("GameEdits", "Could not store undo record", e);
        }
    }

    public boolean undoLast() {
        if (!hasPrevious() || dirty(Scope.PAGE, draft)) return false;
        try {
            JsonObject record = JSON.fromJson(new String(history().readFully(),
                    java.nio.charset.StandardCharsets.UTF_8), JsonObject.class);
            JsonObject old = record.getAsJsonObject("old"), saved = record.getAsJsonObject("saved");
            JsonObject now = fields(current);
            Set<String> keys = changes(old, saved);
            for (String key : keys) if (!Objects.equals(now.get(key), saved.get(key))) return false;
            ProfileModel previous = ProfilesManager.copy(entry);
            patch(previous, old, keys);
            if (risky(entry, previous)) return false;
            return save(Scope.PAGE, previous);
        } catch (java.io.IOException | RuntimeException e) {
            android.util.Log.w("GameEdits", "Cannot undo last change", e);
            return false;
        }
    }

    public boolean save(Scope scope, ProfileModel editor) {
        JsonObject proposed = fields(candidate(scope, editor));
        Set<String> changed = changes(fields(entry), proposed);
        if (changed.isEmpty()) return true;
        ProfileModel confirmed = current.previewBaseline == null ? current : current.previewBaseline;
        ProfileModel saved = ProfilesManager.copy(confirmed);
        patch(saved, proposed, changed);
        // Never pass the live model to saveConfig. Preview autosaves intentionally do nothing.
        if (!ProfilesManager.saveConfig(saved)) return false;
        JsonObject written = fields(saved);
        JsonObject before = fields(confirmed);
        changed.addAll(changes(before, written)); // include resolved profile metadata
        remember(before, written, changed);
        if (confirmed != current) ProfilesManager.copyInto(saved, confirmed);
        patch(current, written, changed);
        patch(entry, written, changed);
        patch(draft, written, changed);
        applied.run();
        return true;
    }
}
