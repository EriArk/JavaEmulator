FROM debian:trixie-slim
RUN dpkg --add-architecture arm64 && apt-get update && apt-get install -y --no-install-recommends \
    ca-certificates git curl python3 python3-venv python3-pip-whl python3-wheel python3-setuptools-whl \
    meson ninja-build gcc g++ gcc-aarch64-linux-gnu g++-aarch64-linux-gnu pkg-config bison flex make bzip2 xz-utils \
    libglib2.0-dev:arm64 libglib2.0-dev-bin libpixman-1-dev:arm64 zlib1g-dev:arm64 libfdt-dev:arm64 \
    libffi-dev:arm64 libpcre2-dev:arm64 libgmp-dev:arm64 && rm -rf /var/lib/apt/lists/*
