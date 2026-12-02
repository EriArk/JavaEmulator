// SPDX-License-Identifier: GPL-3.0-only
#pragma once

#include <cstdint>
#include <string>
#include <common/algorithm.h>
#include <common/cvt.h>
#include <common/path.h>
#include <package/manager.h>
#include <vfs/vfs.h>

namespace abyssme {
template<class Io>
bool has_ngage_game_data(Io &io, std::uint32_t uid) {
    const auto dir = u"\\private\\20007b39\\game" + eka2l1::common::utf8_to_ucs2(std::to_string(uid));
    return io.exist(u"C:" + dir) || io.exist(u"E:" + dir);
}

// The platform can register a package without registering a standalone app.
// Match the installed E32 executable by its header UID, just as the launcher does.
template<class Io>
std::u16string ngage_game_executable(Io &io, const eka2l1::package::object &package) {
    std::u16string executable;
    for (const auto &file : package.file_descriptions) {
        const auto path = eka2l1::common::lowercase_ucs2_string(file.target);
        if (!eka2l1::package::is_valid_target_path(file.target) || path.size() < 5
                || (path[0] != u'c' && path[0] != u'e') || eka2l1::path_extension(path) != u".exe") continue;
        auto input = io.open_file(file.target, READ_MODE | BIN_MODE);
        std::uint32_t header[3]{};
        if (!input || input->read_file(0, header, 1, sizeof(header)) != sizeof(header)
                || header[0] != 0x1000007a || header[2] != package.uid) continue;
        if (!executable.empty() && executable != file.target) return {};
        executable = file.target;
    }
    return executable;
}
}
