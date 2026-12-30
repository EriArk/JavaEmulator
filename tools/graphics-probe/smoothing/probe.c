/* SPDX-License-Identifier: GPL-3.0-only */
/* EGL pbuffer on Mesa's surfaceless platform. No window or device handles. */
#include <jni.h>
#include <stddef.h>

#define JNI(type, name) JNIEXPORT type JNICALL Java_android_opengl_GLES20_##name

extern void *eglGetDisplay(void *);
extern unsigned eglInitialize(void *, int *, int *);
extern unsigned eglBindAPI(unsigned);
extern unsigned eglChooseConfig(void *, const int *, void **, int, int *);
extern void *eglCreatePbufferSurface(void *, void *, const int *);
extern void *eglCreateContext(void *, void *, void *, const int *);
extern unsigned eglMakeCurrent(void *, void *, void *, void *);
extern unsigned eglDestroyContext(void *, void *);
extern unsigned eglDestroySurface(void *, void *);
extern unsigned eglTerminate(void *);
static void *display, *surface, *context;

JNI(void, open)(JNIEnv *e, jclass cls, jint size) {
    enum {
        EGL_SURFACE_TYPE = 0x3033, EGL_PBUFFER_BIT = 1, EGL_RENDERABLE_TYPE = 0x3040,
        EGL_OPENGL_ES2_BIT = 4, EGL_OPENGL_ES_API = 0x30a0, EGL_CONTEXT_CLIENT_VERSION = 0x3098,
        EGL_RED_SIZE = 0x3024, EGL_GREEN_SIZE = 0x3023, EGL_BLUE_SIZE = 0x3022, EGL_ALPHA_SIZE = 0x3021,
        EGL_WIDTH = 0x3057, EGL_HEIGHT = 0x3056, EGL_NONE = 0x3038
    };
    const int attrs[] = {EGL_SURFACE_TYPE, EGL_PBUFFER_BIT, EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT,
                         EGL_RED_SIZE, 8, EGL_GREEN_SIZE, 8, EGL_BLUE_SIZE, 8, EGL_ALPHA_SIZE, 8, EGL_NONE};
    const int dims[] = {EGL_WIDTH, size, EGL_HEIGHT, size, EGL_NONE};
    const int version[] = {EGL_CONTEXT_CLIENT_VERSION, 2, EGL_NONE};
    void *config;
    int count;
    display = eglGetDisplay(NULL);
    if (!display || !eglInitialize(display, NULL, NULL) || !eglBindAPI(EGL_OPENGL_ES_API)
            || !eglChooseConfig(display, attrs, &config, 1, &count) || count != 1
            || !(surface = eglCreatePbufferSurface(display, config, dims))
            || !(context = eglCreateContext(display, config, NULL, version))
            || !eglMakeCurrent(display, surface, surface, context)) {
        (*e)->ThrowNew(e, (*e)->FindClass(e, "java/lang/IllegalStateException"), "EGL pbuffer setup failed");
    }
}

JNI(void, close)(JNIEnv *e, jclass cls) {
    eglMakeCurrent(display, NULL, NULL, NULL);
    eglDestroyContext(display, context);
    eglDestroySurface(display, surface);
    eglTerminate(display);
}

extern void glShaderSource(unsigned, int, const char *const *, const int *);
extern const unsigned char *glGetString(unsigned);
extern void glGetProgramInfoLog(unsigned, int, int *, char *);
extern void glGetShaderInfoLog(unsigned, int, int *, char *);
extern void glVertexAttribPointer(unsigned, int, unsigned, unsigned char, int, const void *);

JNI(void, glShaderSource)(JNIEnv *e, jclass cls, jint shader, jstring source) {
    const char *code = (*e)->GetStringUTFChars(e, source, NULL);
    glShaderSource(shader, 1, &code, NULL);
    (*e)->ReleaseStringUTFChars(e, source, code);
}

JNI(jstring, glGetString)(JNIEnv *e, jclass cls, jint name) {
    return (*e)->NewStringUTF(e, (const char *)glGetString(name));
}

JNI(jstring, glGetShaderInfoLog)(JNIEnv *e, jclass cls, jint id) {
    char log[1024] = {0};
    glGetShaderInfoLog(id, sizeof log, NULL, log);
    return (*e)->NewStringUTF(e, log);
}

JNI(jstring, glGetProgramInfoLog)(JNIEnv *e, jclass cls, jint id) {
    char log[1024] = {0};
    glGetProgramInfoLog(id, sizeof log, NULL, log);
    return (*e)->NewStringUTF(e, log);
}

JNI(void, pointer)(JNIEnv *e, jclass cls, jint index, jint size, jint type, jboolean norm,
                   jint stride, jobject buffer, jint offset) {
    const float *base = (*e)->GetDirectBufferAddress(e, buffer);
    glVertexAttribPointer(index, size, type, norm, stride, base + offset);
}
