#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
# Run one compiler invocation from the repository root. No SDK, build server or restore.
set -eu
: "${DOTNET_ROOT:?Set DOTNET_ROOT to the extracted Linux runtime}"
: "${CSC_DLL:?Set CSC_DLL to the standalone Roslyn compiler}"
out=${1:?Choose an ignored host output directory}
case "/$out/" in
    */../*|*/./*) echo 'Use a direct output path' >&2; exit 2 ;;
esac
case "$out" in
    build/continuation-wp7/*|build/continuation-wp7-compat/*) ;;
    *) echo 'Use a WP7 test output directory under build' >&2; exit 2 ;;
esac
mkdir -p "$out"
src=tools/wp7-probe/csharp
core="$DOTNET_ROOT/shared/Microsoft.NETCore.App/8.0.12/System.Private.CoreLib.dll"
optimization=-optimize+
case "${2:-}" in
    framework) set -- -out:"$out/Microsoft.Xna.Framework.dll" "$src/Framework.cs" ;;
    storage) set -- -out:"$out/System.Windows.dll" "$src/Storage.cs" ;;
    game|game-unoptimized)
        if [[ $2 == game-unoptimized ]]; then optimization=-optimize-; fi
        set -- -out:"$out/SignalDock.dll" -r:"$out/Microsoft.Xna.Framework.dll" \
            -r:"$out/System.Windows.dll" "$src/SignalDock.cs" ;;
    meter)
        set -- -out:"$out/Meter.dll" -r:"$out/Microsoft.Xna.Framework.dll" \
            -r:"$out/System.Windows.dll" "$src/Meter.cs" ;;
    finally|finally-unoptimized)
        if [[ $2 == finally-unoptimized ]]; then optimization=-optimize-; fi
        mkdir -p "$out/$2"
        set -- -out:"$out/$2/Finally.dll" -r:"$out/Microsoft.Xna.Framework.dll" "$src/Finally.cs" ;;
    original|adapted)
        # Only compile the checked source copies prepared by compat.py. Never execute a project file.
        [[ $out == build/continuation-wp7-compat/* && $out != build/continuation-wp7-compat/upstream* ]] || exit 2
        dir="$out/$2"
        set -- -out:"$dir/PongTwo.dll" -r:"$out/Microsoft.Xna.Framework.dll" \
            -r:"${core%/*}/System.Linq.dll" -define:TRACE,WINDOWS_PHONE -nowarn:0414 \
            "$dir/AssemblyInfo.cs" "$dir/Program.cs" "$dir/Game1.cs" ;;
    *) echo 'Select framework, storage, game, game-unoptimized, meter, finally, finally-unoptimized, original or adapted' >&2; exit 2 ;;
esac
export DOTNET_PROCESSOR_COUNT=1 DOTNET_EnableDiagnostics=0 DOTNET_CLI_TELEMETRY_OPTOUT=1
exec "$DOTNET_ROOT/dotnet" "$CSC_DLL" -nologo -parallel- -noconfig -nostdlib+ \
    -target:library -langversion:4 "$optimization" -deterministic+ -warnaserror+ -r:"$core" "$@"
