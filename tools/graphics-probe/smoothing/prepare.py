#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Prepare a small host build of the Java Canvas draw paths. Run from the repository root."""
from pathlib import Path
import sys

here = Path(__file__).resolve().parent
java = Path("app/src/main/java")
lcdui = java / "javax/microedition/lcdui"
out = Path(sys.argv[1])
canvas = Path(sys.argv[2] if len(sys.argv) > 2 else lcdui / "Canvas.java").read_text()
out.mkdir(parents=True, exist_ok=True)


def section(start, end):
    i = canvas.index(start)
    return canvas[i:canvas.index(end, i)]


# Compile the actual renderer methods, including the branch into the plain draw and fallback.
methods = section("public void onDrawFrame(GL10 gl)", "public void updateSize(float gl,")
probe = (here / "SmoothProbe.java").read_text()
(out / "SmoothProbe.java").write_text(probe.replace("// Canvas.GLRenderer methods", methods))


def stub(name, body):
    package, _, short = name.rpartition(".")
    (out / (short + ".java")).write_text(f"package {package}; public class {short} {{ {body} }}")


stub("android.graphics.Bitmap", """
    public final java.nio.ByteBuffer pixels = java.nio.ByteBuffer.allocateDirect(8 * 8 * 4);
    public int getWidth() { return 8; }
    public int getHeight() { return 8; }
    public Bitmap getBitmap() { return this; }
""")
stub("android.opengl.GLUtils", """
    public static void texImage2D(int target, int level, android.graphics.Bitmap b, int border) {
        GLES20.glTexImage2D(target, level, GLES20.GL_RGBA, b.getWidth(), b.getHeight(), border,
                GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, b.pixels);
    }
    public static void texSubImage2D(int target, int level, int x, int y, android.graphics.Bitmap b) {
        GLES20.glTexSubImage2D(target, level, x, y, b.getWidth(), b.getHeight(),
                GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, b.pixels);
    }
""")
stub("javax.microedition.util.ContextHolder", """
    public static String getAssetAsString(String name) {
        try { return java.nio.file.Files.readString(java.nio.file.Path.of("app/src/main/assets", name)); }
        catch (java.io.IOException e) { throw new AssertionError(e); }
    }
    public static <T> T getActivity() { return null; }
    public static Object getAppContext() { return null; }
""")
stub("android.util.Log", """
    public static void w(String tag, String message, Throwable cause) { throw new AssertionError(message, cause); }
    public static void e(String tag, String message) { throw new AssertionError(message); }
""")
stub("android.widget.Toast", """
    public static final int LENGTH_LONG = 1;
    public static Toast makeText(Object context, String text, int duration) { throw new AssertionError(text); }
    public void show() {}
""")
stub("android.opengl.GLU", "public static String gluErrorString(int code) { return String.valueOf(code); }")
stub("javax.microedition.lcdui.ViewHandler", "public static void postEvent(Runnable r) { r.run(); }")
stub("ru.playsoftware.j2meloader.config.ShaderInfo", "public String vertex, fragment, dir;")
stub("ru.playsoftware.j2meloader.util.FileUtils", "public static String getText(String s) { throw new AssertionError(s); }")
stub("javax.microedition.lcdui.graphics.PresentationFence", """
    public static boolean late;
    public boolean behind(long now, long period) { return late; }
    public void submitted(long now) {}
    public void close() {}
""")
# Freeze the submission and phase clocks across thermal pauses and shader compilation.
stub("javax.microedition.lcdui.graphics.System",
     "public static long now; public static long nanoTime() { return now; }")
stub("javax.microedition.lcdui.graphics.RetroShaderProgram", """
    enum XbrzPass { ANALYZE, RESOLVE }
    RetroShaderProgram(Object mode) { throw new AssertionError(mode); }
    void draw(Object... args) { throw new AssertionError(); }
    void close() {}
""")

# Only the GLES2 entry points used by these classes. The host has the runtime libraries
# without the development headers. Generate matching Java and JNI signatures together.
gl = """package android.opengl;
public class GLES20 {
    public static final int GL_TEXTURE0=0x84c0, GL_TEXTURE1=0x84c1, GL_TEXTURE_2D=0xde1,
        GL_TEXTURE_MIN_FILTER=0x2801, GL_TEXTURE_MAG_FILTER=0x2800, GL_TEXTURE_WRAP_S=0x2802,
        GL_TEXTURE_WRAP_T=0x2803, GL_CLAMP_TO_EDGE=0x812f, GL_LINEAR=0x2601, GL_NEAREST=0x2600,
        GL_FLOAT=0x1406, GL_RGBA=0x1908, GL_UNSIGNED_BYTE=0x1401, GL_TRIANGLE_STRIP=5,
        GL_FRAMEBUFFER=0x8d40, GL_COLOR_ATTACHMENT0=0x8ce0, GL_FRAMEBUFFER_COMPLETE=0x8cd5,
        GL_COLOR_BUFFER_BIT=0x4000, GL_DITHER=0xbd0, GL_VERTEX_SHADER=0x8b31,
        GL_FRAGMENT_SHADER=0x8b30, GL_COMPILE_STATUS=0x8b81, GL_LINK_STATUS=0x8b82,
        GL_NO_ERROR=0, GL_RENDERER=0x1f01, GL_VERSION=0x1f02, GL_TEXTURE_BINDING_2D=0x8069,
        GL_ACTIVE_TEXTURE=0x84e0, GL_CURRENT_PROGRAM=0x8b8d;
    public static native void open(int size);
    public static native void close();
    public static native void glShaderSource(int shader, String source);
    public static native String glGetShaderInfoLog(int id);
    public static native String glGetProgramInfoLog(int id);
    public static native String glGetString(int name);
    public static void glVertexAttribPointer(int index, int size, int type, boolean norm, int stride,
                                             java.nio.FloatBuffer buf) {
        pointer(index, size, type, norm, stride, buf, buf.position());
    }
    private static native void pointer(int i, int n, int type, boolean norm, int stride,
                                       java.nio.FloatBuffer buf, int offset);
"""
native = '#include "probe.c"\n'
types = {"v": ("void", "void"), "u": ("int", "unsigned"), "i": ("int", "int"),
         "b": ("boolean", "unsigned char"), "f": ("float", "float"),
         "s": ("String", "const char *"), "p": ("java.nio.ByteBuffer", "void *"),
         "a": ("int[]", "int *"), "t": ("int[]", "unsigned *")}
for signature, names in {
    "v": "ReleaseShaderCompiler", "u": "CreateProgram GetError",
    "vu": "ActiveTexture Clear CompileShader DeleteProgram DeleteShader Disable Enable EnableVertexAttribArray LinkProgram UseProgram",
    "uu": "CheckFramebufferStatus CreateShader", "bu": "IsEnabled",
    "vuu": "AttachShader BindFramebuffer BindTexture", "vuus": "BindAttribLocation",
    "ius": "GetAttribLocation GetUniformLocation",
    "vii": "Uniform1i", "vif": "Uniform1f", "viff": "Uniform2f", "vffff": "ClearColor",
    "viiii": "Viewport", "vuii": "DrawArrays", "vuui": "TexParameteri",
    "vuuuui": "FramebufferTexture2D", "vuiiiiiuup": "TexImage2D TexSubImage2D",
    "viiiiuup": "ReadPixels", "vit": "GenTextures GenFramebuffers DeleteTextures DeleteFramebuffers",
    "vuua": "GetShaderiv GetProgramiv GetTexParameteriv", "vua": "GetIntegerv",
}.items():
    ret, *args = signature
    for name in names.split():
        params, call, release = [], [], []
        for n, arg in enumerate(args):
            var = f"x{n}"
            params.append(f"{types[arg][0]} {var}")
            if arg in ("a", "t"):
                params.append("int offset")
                call.append(f"({types[arg][1]})(data + offset)")
                release.append(f"(*e)->ReleaseIntArrayElements(e,{var},data,0);")
            elif arg == "p":
                call.append(f"{var} ? (*e)->GetDirectBufferAddress(e,{var}) : NULL")
            elif arg == "s":
                call.append("text")
                release.append(f"(*e)->ReleaseStringUTFChars(e,{var},text);")
            else:
                call.append(var)
        gl += f"    public static native {types[ret][0]} gl{name}({', '.join(params)});\n"
        c_args = ", ".join(types[arg][1] for arg in args) or "void"
        native += f"extern {types[ret][1]} gl{name}({c_args});\n"
        jni = {"int": "jint", "boolean": "jboolean", "float": "jfloat", "java.nio.ByteBuffer": "jobject",
               "String": "jstring", "int[]": "jintArray", "void": "void"}
        native += f"JNI({jni[types[ret][0]]},gl{name}) (JNIEnv *e, jclass cls"
        for param in params:
            kind, var = param.split()
            native += f", {jni[kind]} {var}"
        native += ") {\n"
        if "s" in args:
            native += f"const char *text = (*e)->GetStringUTFChars(e,x{args.index('s')},NULL);\n"
        if "a" in args or "t" in args:
            native += f"jint *data = (*e)->GetIntArrayElements(e,x{len(args)-1},NULL);\n"
        if ret != "v":
            native += types[ret][1] + " result = "
        native += f"gl{name}({', '.join(call)});\n" + "\n".join(release)
        native += ("return result;" if ret != "v" else "") + "\n}\n"
(out / "GLES20.java").write_text(gl + "}\n")
(out / "bindings.c").write_text(native)
