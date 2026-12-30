/* SPDX-License-Identifier: GPL-3.0-only */
// A core with a separate save format can validate an existing slot and
// choose a unique temporary filename in the supplied buffer for writes.
#ifndef FRONTEND_OPEN_CHECKPOINT
#define FRONTEND_OPEN_CHECKPOINT(path, mode) fopen(path, mode)
#endif

JNIEXPORT jboolean JNICALL JNI_METHOD(checkpoint)(JNIEnv *env, jclass cls, jstring directory, jboolean save) {
    const char *dir = (*env)->GetStringUTFChars(env, directory, NULL);
    if (!dir) return false;
    char slot[4096], tmp[4096];
    bool ok = false;
    pthread_mutex_lock(&core_lock);
    if (running && save_dir && !strcmp(dir, save_dir) &&
            snprintf(slot, sizeof(slot), "%s/" FRONTEND_STATE_FILE, dir) < sizeof(slot) &&
            snprintf(tmp, sizeof(tmp), "%s.tmp", slot) < sizeof(tmp)) {
        size_t size = retro_serialize_size();
        unsigned char *state = size ? calloc(1, size) : NULL;
        if (state && save && retro_serialize(state, size)) {
            FILE *file = FRONTEND_OPEN_CHECKPOINT(tmp, "wb");
            if (file) {
                ok = fwrite(state, 1, size, file) == size && !fflush(file) && !fsync(fileno(file));
                if (fclose(file)) ok = false;
                ok = ok && !rename(tmp, slot);
                if (!ok) unlink(tmp);
            }
        } else if (state && !save) {
            FILE *file = FRONTEND_OPEN_CHECKPOINT(slot, "rb");
            if (file) {
                ok = fread(state, 1, size, file) == size && fgetc(file) == EOF && !ferror(file)
                        && frontend_unserialize(retro_unserialize, state, size);
                fclose(file);
            }
        }
        free(state);
    }
    pthread_mutex_unlock(&core_lock);
    (*env)->ReleaseStringUTFChars(env, directory, dir);
    return ok;
}
#undef FRONTEND_OPEN_CHECKPOINT
