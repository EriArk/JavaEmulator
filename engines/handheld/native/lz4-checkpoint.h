/* SPDX-License-Identifier: GPL-3.0-only */
#ifndef STATE_PREFIX_SIZE
#define STATE_PREFIX_SIZE 0
#endif
#ifndef STATE_INNER_HEADER_SIZE
#define STATE_INNER_HEADER_SIZE 32
#endif
#ifndef STATE_PAYLOAD_OFFSET
#define STATE_PAYLOAD_OFFSET 16
#endif
#define STATE_HEADER_SIZE (STATE_PREFIX_SIZE + STATE_INNER_HEADER_SIZE)
JNIEXPORT jboolean JNICALL JNI_METHOD(checkpoint)(JNIEnv *env,jclass cls,jstring directory,jboolean save) {
    const char *dir = (*env)->GetStringUTFChars(env,directory,NULL);
    if (!dir) return JNI_FALSE;
    bool same = running && save_dir && strcmp(dir,save_dir) == 0;
    (*env)->ReleaseStringUTFChars(env,directory,dir);
    if (!same) return JNI_FALSE;
    char path[4096], staging[4096];
    if (snprintf(path,sizeof(path),"%s/" STATE_FILENAME,save_dir) >= sizeof(path)
            || snprintf(staging,sizeof(staging),"%s.tmp",path) >= sizeof(staging)) return JNI_FALSE;
    pthread_mutex_lock(&core_lock);
    size_t capacity = retro_serialize_size();
    uint8_t *buffer = capacity ? calloc(1,capacity) : NULL;
    bool ok = false;
    if (buffer && save && retro_serialize(buffer,capacity) && capacity >= STATE_HEADER_SIZE && memcmp(buffer + STATE_PREFIX_SIZE,STATE_MAGIC,sizeof(STATE_MAGIC)-1) == 0) {
        uint32_t payload;
        memcpy(&payload,buffer + STATE_PREFIX_SIZE + STATE_PAYLOAD_OFFSET,sizeof(payload));
        if (payload <= capacity - STATE_HEADER_SIZE) {
            size_t length = STATE_HEADER_SIZE + (size_t)payload;
            FILE *f = fopen(staging,"wb");
            if (f) {
                ok = fwrite(buffer,1,length,f) == length && fflush(f) == 0 && fsync(fileno(f)) == 0;
                if (fclose(f) != 0) ok = false;
                ok = ok && rename(staging,path) == 0;
                if (!ok) unlink(staging);
            }
        }
    } else if (buffer && !save) {
        FILE *f = fopen(path,"rb");
        if (f) {
            if (fseek(f,0,SEEK_END) == 0) {
                long length = ftell(f);
                if (length >= STATE_HEADER_SIZE && (size_t)length <= capacity && fseek(f,0,SEEK_SET) == 0
                        && fread(buffer,1,length,f) == (size_t)length) {
                    uint32_t payload;
                    memcpy(&payload,buffer + STATE_PREFIX_SIZE + STATE_PAYLOAD_OFFSET,sizeof(payload));
                    if (memcmp(buffer + STATE_PREFIX_SIZE,STATE_MAGIC,sizeof(STATE_MAGIC)-1) == 0 && payload == (size_t)length - STATE_HEADER_SIZE)
                        ok = frontend_unserialize(retro_unserialize, buffer, capacity);
                }
            }
            fclose(f);
        }
    }
    free(buffer);
    pthread_mutex_unlock(&core_lock);
    return ok;
}
