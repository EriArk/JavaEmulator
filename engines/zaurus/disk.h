// SPDX-License-Identifier: GPL-3.0-only
#pragma once
#include <cstdio>
#include <stdexcept>
#include "storage/Io.h"
#include "storage/ZaurusCf.h"

// The Android importer owns an empty temporary file and publishes it only on success.
inline int prepareDisk(const char *hdd1, const char *emptyFile) {
    try {
        frondStorage::Fd archive(open(hdd1, O_RDONLY | O_CLOEXEC | O_NOFOLLOW));
        frondStorage::Fd output(open(emptyFile, O_WRONLY | O_CLOEXEC | O_NOFOLLOW));
        if (archive.fd < 0 || output.fd < 0) throw std::runtime_error("Cannot open Zaurus disk files");
        frondZaurusCf::Request request;
        request.hdd1Fd = archive.fd;
        frondZaurusCf::buildToFd(request, output.fd);
        return 0;
    } catch (const std::exception &e) {
        std::fprintf(stderr, "%s\n", e.what());
        return 1;
    }
}
