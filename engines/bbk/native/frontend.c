// SPDX-License-Identifier: GPL-3.0-only
#include <limits.h>
#include <stdbool.h>
#include <string.h>
#include <stdio.h>
#include <jni.h>

static char system_path[PATH_MAX];
static char model_id[8];

static bool bbk_environment(unsigned command, void *data) {
    if (command == 9) {
        *(const char **)data = system_path;
        return true;
    }
    if (command == 15) {
        struct variable { const char *key, *value; } *variable = data;
        if (!strcmp(variable->key, "bbkemu_model")) {
            variable->value = model_id;
            return true;
        }
    }
    return false;
}

#define JNI_METHOD(name) Java_io_github_eriark_abyssme_bbk_BbkCore_##name
#define CORE_TAG "AbyssBBK"
#define FRONTEND_ENVIRONMENT bbk_environment
enum { W = 159, H = 96, RATE = 44100 };
#include "../../handheld/native/frontend.h"
#define FRONTEND_STATE_FILE "slot.bbkstate"
#include "../../handheld/native/checkpoint.h"

JNIEXPORT void JNICALL JNI_METHOD(system)(JNIEnv *env, jclass cls, jstring path, jstring model) {
    const char *dir = (*env)->GetStringUTFChars(env, path, NULL);
    if (!dir) return;
    snprintf(system_path, sizeof(system_path), "%s", dir);
    (*env)->ReleaseStringUTFChars(env, path, dir);
    const char *id = (*env)->GetStringUTFChars(env, model, NULL);
    if (!id) return;
    snprintf(model_id, sizeof(model_id), "%s", id);
    (*env)->ReleaseStringUTFChars(env, model, id);
}
