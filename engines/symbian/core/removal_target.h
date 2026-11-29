// SPDX-License-Identifier: GPL-3.0-only
#pragma once

#include <stdexcept>
#include <string>

namespace abyssme {
// Input is case-folded with backslashes. The caller supplies the pinned
// installer's path validator and the private directories of installed EXEs.
template<class IsValid, class OwnsPrivate>
bool remove_concrete_target(const std::u16string &path, bool cleanup,
        IsValid valid, OwnsPrivate owns_private) {
    if (cleanup && path.empty()) return false; // FILENULL without a target.
    if (path.size() >= 2 && path[0] == u'!' && path[1] == u':')
        throw std::runtime_error("Unresolved SIS installation drive");
    if (!valid(path) || path.size() <= 3 || path.find(u'\0') != path.npos
            || path.find(u':', 2) != path.npos || path.find(u"\\.\\") != path.npos
            || path.substr(path.size() - 2) == u"\\.")
        throw std::runtime_error("Invalid absolute guest file path");
    if (path[0] == u'z') return false; // The native uninstaller skips ROM.
    if (path[0] != u'c' && path[0] != u'e')
        throw std::runtime_error("Package target is outside the installed C: and E: drives");
    const auto wildcard = path.find_first_of(u"*?");
    if (wildcard != path.npos || path.back() == u'\\') {
        // The core already removes an executable's private tree. Never pass
        // patterns or directory records to delete_entry, which can recurse.
        if (cleanup && owns_private(path)) return false;
        throw std::runtime_error(wildcard != path.npos
            ? "Wildcard does not identify a package-owned file"
            : "Directory does not identify a package-owned file");
    }
    return true;
}
}
