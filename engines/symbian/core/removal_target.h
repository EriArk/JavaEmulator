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
        if (cleanup && wildcard == path.npos) {
            // A literal FILENULL directory is a cleanup hint, not evidence
            // that its contents were installed by this package. Leave it in
            // place, even if empty. Concrete file records are planned separately.
            const auto first = path.substr(3, path.find(u'\\', 3) - 3);
            if (first != u"sys" && first != u"system" && first != u"private"
                    && first != u"resource" && path.substr(3) != u"data\\")
                return false;
        }
        throw std::runtime_error(wildcard != path.npos
            ? "Wildcard does not identify a package-owned file"
            : "Directory does not identify a package-owned file");
    }
    return true;
}
}
