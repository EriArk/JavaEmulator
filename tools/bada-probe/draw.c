// SPDX-License-Identifier: GPL-3.0-only
// Freestanding GLES 1 guest for the OSP shader state checks.
enum {
    TRIANGLE_STRIP = 5, TEXTURE_2D = 0x0de1, UNSIGNED_BYTE = 0x1401,
    FLOAT = 0x1406, RGBA = 0x1908, PROJECTION = 0x1701, NEAREST = 0x2600,
    TEXTURE_MIN_FILTER = 0x2801, COLOR_BUFFER_BIT = 0x4000, VERTEX_ARRAY = 0x8074
};
extern void glEnableClientState_1(unsigned);
extern void glVertexPointer_1(int, unsigned, int, const void*);
extern void glDrawArrays_1(unsigned, int, int);
extern void glClear_1(unsigned);
extern void glColor4f_1(float, float, float, float);
extern void glMatrixMode_1(unsigned);
extern void glOrthof_1(float, float, float, float, float, float);
extern void glLoadIdentity_1(void);
extern void glGenTextures_1(int, unsigned*);
extern void glBindTexture_1(unsigned, unsigned);
extern void glTexParameterf_1(unsigned, unsigned, float);
extern void glTexImage2D_1(unsigned, int, int, int, int, int, unsigned, unsigned, const void*);
extern void glEnable_1(unsigned);
extern void glDisable_1(unsigned);
extern int sglSwapBuffers(unsigned, unsigned);

static void present(void) {
    glDrawArrays_1(TRIANGLE_STRIP, 0, 4);
    glDrawArrays_1(TRIANGLE_STRIP, 0, 4);
    sglSwapBuffers(1, 1);
}

int OspMain(int argc, char** argv) {
    static const float quad[] = {-1, -1, 1, -1, -1, 1, 1, 1};
    static const unsigned char blue[] = {0, 0, 255, 255};
    unsigned texture;
    glEnableClientState_1(VERTEX_ARRAY);
    glVertexPointer_1(2, FLOAT, 0, quad);
    present(); // Initial projection and tint cover the display in white.

    glColor4f_1(0, 1, 0, 1);
    glDrawArrays_1(TRIANGLE_STRIP, 0, 4);
    glMatrixMode_1(PROJECTION);
    glOrthof_1(-1, 3, -1, 1, -1, 1);
    glColor4f_1(1, 0, 0, 1);
    present(); // Red on the left, green on the right.
    glClear_1(COLOR_BUFFER_BIT);
    present(); // Keep the projection and tint across the swap.

    glLoadIdentity_1();
    glColor4f_1(1, 1, 1, 1);
    glGenTextures_1(1, &texture);
    glBindTexture_1(TEXTURE_2D, texture);
    glTexParameterf_1(TEXTURE_2D, TEXTURE_MIN_FILTER, NEAREST);
    glTexImage2D_1(TEXTURE_2D, 0, RGBA, 1, 1, 0, RGBA, UNSIGNED_BYTE, blue);
    glEnable_1(TEXTURE_2D);
    present();
    glDisable_1(TEXTURE_2D);
    present();
    return 0;
}
