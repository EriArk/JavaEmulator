// SPDX-License-Identifier: GPL-3.0-only
#include "removal_target.h"
#include <cassert>

namespace {
bool target(const std::u16string &path, bool cleanup) {
    return abyssme::remove_concrete_target(path, cleanup,
        [](const auto &p) { return p.size() >= 3 && p.substr(1, 2) == u":\\"; },
        [](const auto &p) { return p.find(u"e:\\private\\a0015ed7\\") == 0; });
}
void rejects(const std::u16string &path, bool cleanup) {
    try { target(path, cleanup); }
    catch (const std::runtime_error &) { return; }
    assert(false);
}
}
int main() {
    assert(target(u"e:\\sys\\bin\\xump.exe", false));
    assert(target(u"c:\\data\\xump\\xump.cfg", true));
    assert(!target(u"", true));
    assert(!target(u"z:\\resource\\rom.rsc", false));
    assert(!target(u"e:\\private\\a0015ed7\\*.sav", true));
    assert(!target(u"e:\\private\\a0015ed7\\", true));
    assert(!target(u"e:\\dirkdagger\\", true));
    assert(!target(u"c:\\data\\another game\\", true));
    assert(target(u"e:\\dirkdagger\\level.dat", false));
    rejects(u"e:\\dirkdagger\\", false);
    rejects(u"e:\\dirk*\\", true);
    rejects(u"e:\\sys\\bin\\", true);
    rejects(u"e:\\private\\12345678\\", true);
    rejects(u"", false);
    rejects(u"e:\\private\\a0015ed7\\*.sav", false);
    rejects(u"e:\\private\\a0015ed70\\*.sav", true);
    rejects(u"e:\\data\\", true);
    rejects(u"e:\\", true);
    rejects(u"e:\\data\\.\\*.sav", true);
    rejects(u"!:\\data\\save", true);
    rejects(u"d:\\data\\save", true);
}
