// SPDX-License-Identifier: GPL-3.0-only
// Draw the same touch-controlled sprite as a strip and as indexed triangles.
enum {
    TRIANGLES = 4, TRIANGLE_STRIP = 5, TEXTURE_2D = 0x0de1, UNSIGNED_BYTE = 0x1401,
    UNSIGNED_SHORT = 0x1403, FLOAT = 0x1406, RGBA = 0x1908, NEAREST = 0x2600,
    TEXTURE_MAG_FILTER = 0x2800, TEXTURE_MIN_FILTER = 0x2801, COLOR_BUFFER_BIT = 0x4000,
    VERTEX_ARRAY = 0x8074, TEXTURE_COORD_ARRAY = 0x8078
};
extern int listen(void*, void*) __asm__("_ZN3Osp2Ui7Control21AddTouchEventListenerERKNS0_19ITouchEventListenerE");
extern void glEnableClientState_1(unsigned);
extern void glVertexPointer_1(int, unsigned, int, const void*);
extern void glTexCoordPointer_1(int, unsigned, int, const void*);
extern void glDrawArrays_1(unsigned, int, int);
extern void glDrawElements_1(unsigned, int, unsigned, const void*);
extern void glClear_1(unsigned);
extern void glGenTextures_1(int, unsigned*);
extern void glBindTexture_1(unsigned, unsigned);
extern void glTexParameteri_1(unsigned, unsigned, int);
extern void glTexImage2D_1(unsigned, int, int, int, int, int, unsigned, unsigned, const void*);
extern void glEnable_1(unsigned);
extern int sglSwapBuffers(unsigned, unsigned);

static unsigned control;
static volatile int right;
void press(void*, void*, int*, void*)
    __asm__("_ZN5Probe14OnTouchPressedERKN3Osp2Ui7ControlERKNS0_8Graphics5PointERKNS1_14TouchEventInfoE");
void press(void* self, void* source, int* point, void* event) { right = point[1] >= 400; }
void lift(void*, void*, int*, void*)
    __asm__("_ZN5Probe15OnTouchReleasedERKN3Osp2Ui7ControlERKNS0_8Graphics5PointERKNS1_14TouchEventInfoE");
void lift(void* self, void* source, int* point, void* event) { right = 0; }

int OspMain(int argc, char** argv) {
    // The second quad needs the high byte of each index. Position and UV share a stride.
    static const float vertices[][4] = {
        {-0.75f, -0.5f, 0, 1}, {-0.25f, -0.5f, 1, 1},
        {-0.75f,  0.5f, 0, 0}, {-0.25f,  0.5f, 1, 0},
        [256] = {0.25f, -0.5f, 0, 1}, {0.75f, -0.5f, 1, 1},
                {0.25f,  0.5f, 0, 0}, {0.75f,  0.5f, 1, 0}
    };
    static const unsigned char left_indices[] = {0, 1, 2, 3, 2, 1};
    static const unsigned short right_indices[] = {256, 257, 258, 259, 258, 257};
    static const unsigned char colors[] = {
        255, 0, 0, 255, 0, 255, 0, 255,
        0, 0, 255, 255, 255, 255, 0, 255
    };
    if (listen(&control, &control)) return 1;
    unsigned texture;
    glGenTextures_1(1, &texture);
    glBindTexture_1(TEXTURE_2D, texture);
    glTexParameteri_1(TEXTURE_2D, TEXTURE_MIN_FILTER, NEAREST);
    glTexParameteri_1(TEXTURE_2D, TEXTURE_MAG_FILTER, NEAREST);
    glTexImage2D_1(TEXTURE_2D, 0, RGBA, 2, 2, 0, RGBA, UNSIGNED_BYTE, colors);
    glEnable_1(TEXTURE_2D);
    glEnableClientState_1(VERTEX_ARRAY);
    glEnableClientState_1(TEXTURE_COORD_ARRAY);
    glVertexPointer_1(2, FLOAT, sizeof(vertices[0]), vertices);
    glTexCoordPointer_1(2, FLOAT, sizeof(vertices[0]), &vertices[0][2]);
    for (int frame = 0; frame < 4; ++frame) {
        glClear_1(COLOR_BUFFER_BIT);
        if (frame < 2) glDrawArrays_1(TRIANGLE_STRIP, right ? 256 : 0, 4);
        else if (right) glDrawElements_1(TRIANGLES, 6, UNSIGNED_SHORT, right_indices);
        else glDrawElements_1(TRIANGLES, 6, UNSIGNED_BYTE, left_indices);
        sglSwapBuffers(1, 1);
    }
    return 0;
}
