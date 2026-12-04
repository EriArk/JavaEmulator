#!/bin/sh
# SPDX-License-Identifier: GPL-3.0-only
# Stage only the SDL add-on libraries; never modify the source phone environment.
set -eu
src=$(realpath "$1")
dest=$(realpath -m "$2")
mkdir -p "$dest"
for lib in "$src"/*.so*; do
    name=$(basename "$lib")
    case "$name" in
        libSDL_ttf-2.0.so.0|libSDL_gfx.so.13)
            cp --remove-destination "$lib" "$dest/$name"
            # These two ports inherited unused Motorola service dependencies
            # from the SDK's default linker flags.
            for needed in $(patchelf --print-needed "$dest/$name"); do
                case "$needed" in libezx*|libipp*) patchelf --remove-needed "$needed" "$dest/$name";; esac
            done ;;
        *) ln -sf "$lib" "$dest/$name" ;;
    esac
done
