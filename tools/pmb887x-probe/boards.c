/* SPDX-License-Identifier: GPL-3.0-only */
/* Compare the host's profile selection with full TOML parsing and inheritance. */
#include "tomlc17.h"
#include <assert.h>
#include <string.h>

static toml_result_t config(const char *file, unsigned depth)
{
    assert(depth < 5);
    toml_result_t leaf = toml_parse_file_ex(file);
    assert(leaf.ok);
    toml_datum_t base = toml_seek(leaf.toptab, "board.extends");
    if (base.type == TOML_UNKNOWN) return leaf;
    assert(base.type == TOML_STRING && !strstr(base.u.s, ".."));
    toml_result_t parent = config(base.u.s, depth + 1);
    toml_result_t result = toml_merge(&parent, &leaf);
    toml_free(leaf);
    toml_free(parent);
    assert(result.ok);
    return result;
}

int main(int argc, char **argv)
{
    for (int i = 1; i < argc; ++i) {
        toml_result_t model = config(argv[i], 0);
        toml_datum_t cpu = toml_seek(model.toptab, "board.cpu.type");
        toml_datum_t rev = toml_seek(model.toptab, "board.cpu.rev");
        toml_datum_t dsp = toml_seek(model.toptab, "dsp.rom_version");
        assert(cpu.type == TOML_STRING && !strncmp(cpu.u.s, "pmb", 3));
        assert(rev.type == TOML_INT64 && dsp.type == TOML_INT64);
        printf("%.*s=%s-%d-%04x\n", (int)strlen(argv[i]) - 5, argv[i],
               cpu.u.s + 3, (int)rev.u.int64, (unsigned)dsp.u.int64);
        toml_free(model);
    }
}
