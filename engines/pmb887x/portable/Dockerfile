# SPDX-License-Identifier: GPL-3.0-only
# Debian trixie-slim amd64, 2026-12-18. The build runs offline after provisioning.
# The base already contains libc6 deb13u6. Use the matching security
# archive for the ARM64 libraries and the native development headers.
FROM debian@sha256:110eb7328fd5fe79e6ffe98b9049db1d444f645f6978f5b3575aefdf998d4dea
RUN dpkg --add-architecture arm64 && \
    rm /etc/apt/sources.list.d/debian.sources && \
    printf '%s\n' \
      'deb http://snapshot.debian.org/archive/debian/20261230T000000Z/ trixie main' \
      'deb http://snapshot.debian.org/archive/debian-security/20261230T000000Z/ trixie-security main' \
      > /etc/apt/sources.list && \
    apt-get update --error-on=any && apt-get install -y --no-install-recommends \
      python3 python3-venv python3-pip python3-distlib python3-wheel python3-setuptools \
      meson ninja-build gcc g++ gcc-aarch64-linux-gnu g++-aarch64-linux-gnu \
      libc6-dev-arm64-cross pkgconf bison flex make \
      libglib2.0-dev:arm64 libglib2.0-dev-bin libpixman-1-dev:arm64 zlib1g-dev:arm64 libfdt-dev:arm64 \
      libffi-dev:arm64 libpcre2-dev:arm64 libgmp-dev:arm64 && \
    python3 -B -c 'import distlib.scripts, mesonbuild, pip, wheel' && \
    rm -rf /var/lib/apt/lists/*
