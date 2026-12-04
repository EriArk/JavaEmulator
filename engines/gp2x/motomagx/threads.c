// SPDX-License-Identifier: GPL-3.0-only
// MotoMAGX shipped LinuxThreads with older symbol versions than GNU armel.
// Adapt the version references in the temporary guest copy before execution.
#include <elf.h>
#include <fcntl.h>
#include <stdint.h>
#include <string.h>
#include <sys/mman.h>
#include <sys/stat.h>
#include <unistd.h>

static int fits(size_t size, size_t off, size_t len) {
    return off <= size && len <= size - off;
}
static int named(const char *table, size_t size, size_t off, const char *name) {
    size_t length = strlen(name) + 1;
    return fits(size, off, length) && !memcmp(table + off, name, length);
}
static void adapt(char *data, size_t size) {
    Elf32_Ehdr eh;
    if (size < sizeof(eh)) return;
    memcpy(&eh, data, sizeof(eh));
    if (memcmp(eh.e_ident, "\177ELF\1\1", 6) || eh.e_machine != EM_ARM ||
        eh.e_shentsize != sizeof(Elf32_Shdr) || eh.e_shoff % 4 ||
        !fits(size, eh.e_shoff, eh.e_shnum * sizeof(Elf32_Shdr))) return;
    Elf32_Shdr *sections = (void *)(data + eh.e_shoff);
    for (unsigned i = 0; i < eh.e_shnum; i++) {
        Elf32_Shdr section = sections[i];
        if (section.sh_type != SHT_GNU_verneed || section.sh_link >= eh.e_shnum ||
            section.sh_offset % 4 || !fits(size, section.sh_offset, section.sh_size)) continue;
        Elf32_Shdr strings = sections[section.sh_link];
        if (!fits(size, strings.sh_offset, strings.sh_size)) continue;
        char *table = data + strings.sh_offset, *base = data + section.sh_offset;
        size_t native = 0;
        while (native < strings.sh_size && !named(table, strings.sh_size, native, "GLIBC_2.4")) native++;
        if (native == strings.sh_size) continue;
        size_t pos = 0;
        while (fits(section.sh_size, pos, sizeof(Elf32_Verneed))) {
            Elf32_Verneed need;
            memcpy(&need, base + pos, sizeof(need));
            if (named(table, strings.sh_size, need.vn_file, "libpthread.so.0") &&
                fits(section.sh_size, pos, need.vn_aux)) {
                size_t off = pos + need.vn_aux;
                for (unsigned j = 0; j < need.vn_cnt && fits(section.sh_size, off, sizeof(Elf32_Vernaux)); j++) {
                    Elf32_Vernaux aux;
                    memcpy(&aux, base + off, sizeof(aux));
                    if (named(table, strings.sh_size, aux.vna_name, "GLIBC_2.0") ||
                        named(table, strings.sh_size, aux.vna_name, "GLIBC_2.1")) {
                        aux.vna_name = native;
                        aux.vna_hash = 0x0d696914; // ELF hash of GLIBC_2.4
                        memcpy(base + off, &aux, sizeof(aux));
                    }
                    if (!aux.vna_next || !fits(section.sh_size, off, aux.vna_next)) break;
                    off += aux.vna_next;
                }
            }
            if (!need.vn_next || !fits(section.sh_size, pos, need.vn_next)) break;
            pos += need.vn_next;
        }
    }
}
int main(int argc, char **argv) {
    if (argc != 2) return 1;
    int fd = open(argv[1], O_RDWR);
    struct stat st;
    if (fd < 0 || fstat(fd, &st) || st.st_size <= 0) return 1;
    void *data = mmap(0, st.st_size, PROT_READ | PROT_WRITE, MAP_SHARED, fd, 0);
    if (data == MAP_FAILED) return 1;
    adapt(data, st.st_size);
    munmap(data, st.st_size);
    close(fd);
    return 0;
}
