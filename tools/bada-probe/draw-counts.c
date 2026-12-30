// SPDX-License-Identifier: GPL-3.0-only
// Optional GNU ld --wrap counters for the single-threaded Linux x86-64 probe.
// Only references from linked objects are counted. Driver internals are excluded.
#include <GLES2/gl2.h>
#include <stddef.h>
#include <stdio.h>

static unsigned frame, draws, queries, u1, u3, u4, attrib, allocations;

// Scalar operator new(unsigned long) in the host C++ ABI.
extern void* __real__Znwm(size_t);
void* __wrap__Znwm(size_t size) {
    ++allocations;
    return __real__Znwm(size);
}

extern GLint __real_glGetUniformLocation(GLuint, const GLchar*);
GLint __wrap_glGetUniformLocation(GLuint program, const GLchar* name) {
    ++queries;
    return __real_glGetUniformLocation(program, name);
}

#define COUNT_CALL(fn, counter, signature, args) \
    extern void __real_##fn signature; \
    void __wrap_##fn signature { ++counter; __real_##fn args; }
COUNT_CALL(glDrawArrays, draws, (GLenum mode, GLint first, GLsizei count), (mode, first, count))
COUNT_CALL(glUniform1i, u1, (GLint id, GLint value), (id, value))
COUNT_CALL(glUniform3fv, u3, (GLint id, GLsizei n, const GLfloat* values), (id, n, values))
COUNT_CALL(glUniform4fv, u4, (GLint id, GLsizei n, const GLfloat* values), (id, n, values))
COUNT_CALL(glVertexAttribPointer, attrib,
           (GLuint id, GLint n, GLenum type, GLboolean norm, GLsizei stride, const void* ptr),
           (id, n, type, norm, stride, ptr))

extern void __real_glReadPixels(GLint, GLint, GLsizei, GLsizei, GLenum, GLenum, void*);
void __wrap_glReadPixels(GLint x, GLint y, GLsizei w, GLsizei h, GLenum format, GLenum type, void* dst) {
    // Frame zero includes initialization. Later intervals start at the previous readback.
    fprintf(stderr, "frame %u draws %u queries %u u1 %u u3 %u u4 %u attrib %u new %u\n",
            frame++, draws, queries, u1, u3, u4, attrib, allocations);
    draws = queries = u1 = u3 = u4 = attrib = allocations = 0;
    __real_glReadPixels(x, y, w, h, format, type, dst);
}
