[CmdletBinding()]
param(
    [ValidatePattern('^[A-Za-z0-9_][A-Za-z0-9_.-]*\z')][string]$RemoteHost = 'books-server',
    [string]$Revision = 'HEAD',
    [ValidateSet('unsigned', 'debug')][string]$Mode = 'unsigned',
    [ValidateSet('combined', 'armv7', 'platform', 'portable', 'joint', 'pmb')][string]$Target = 'combined',
    [string]$PlatformInputsSha256,
    [string]$PlatformSourcesSha256,
    [string]$PortableKitSha256,
    [string]$PmbSourcesSha256
)
$ErrorActionPreference = 'Stop'
$pins = ''
$Target = $Target.ToLowerInvariant()
$Mode = $Mode.ToLowerInvariant()
if ($Target -ne 'pmb' -and $PmbSourcesSha256) { throw 'Siemens input pin requires -Target pmb.' }
$usesPlatform = $Target -in @('platform', 'joint')
$usesPortable = $Target -in @('portable', 'joint')
if (!$usesPortable -and $PortableKitSha256) { throw 'Portable kit pin requires -Target portable or joint.' }
if ($usesPlatform) {
    if ($PlatformInputsSha256 -cnotmatch '^[0-9a-fA-F]{64}\z' -or $PlatformSourcesSha256 -cnotmatch '^[0-9a-fA-F]{64}\z') {
        throw 'Both reviewed platform SHA-256 values are required.'
    }
    $pins = " $PlatformInputsSha256 $PlatformSourcesSha256".ToLowerInvariant()
} elseif ($PlatformInputsSha256 -or $PlatformSourcesSha256) {
    throw 'Platform pins require -Target platform or joint.'
}
if ($usesPortable) {
    if ($Mode -ne 'debug' -or $PortableKitSha256 -cnotmatch '^[0-9a-fA-F]{64}\z') {
        throw 'Both portable and joint require -Mode debug and -PortableKitSha256.'
    }
    $pins += " $PortableKitSha256".ToLowerInvariant()
} elseif ($Target -eq 'pmb') {
    if ($Mode -ne 'debug' -or $PmbSourcesSha256 -cnotmatch '^[0-9a-fA-F]{64}\z') {
        throw 'The Siemens target requires -Mode debug and -PmbSourcesSha256.'
    }
    $pins = " $PmbSourcesSha256".ToLowerInvariant()
}
$repo = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path
Push-Location $repo
try {
    $sha = & git rev-parse --verify --end-of-options "$Revision^{commit}"
    if ($LASTEXITCODE -ne 0 -or $sha -isnot [string] -or $sha -cnotmatch '^[0-9a-f]{40}\z') { throw 'Invalid source revision' }
    $changes = & git status --porcelain --untracked-files=normal
    if ($LASTEXITCODE -ne 0) { throw 'Cannot check Git status' }
    if ($changes) {
        throw 'Commit and push the intended source first; private/WIP files are never uploaded.'
    }
    & ssh $RemoteHost 'mkdir -p "$HOME/abyssme-build"'
    if ($LASTEXITCODE -ne 0) { throw 'SSH setup failed' }
    & scp (Join-Path $PSScriptRoot 'run.sh') "${RemoteHost}:abyssme-build/run.sh"
    if ($LASTEXITCODE -ne 0) { throw 'Build launcher transfer failed' }
    $local = Join-Path $repo 'build/remote-artifacts'
    New-Item -ItemType Directory -Force $local | Out-Null
    $log = Join-Path $local ("request-" + (Get-Date -Format 'yyyyMMdd-HHmmss') + '.log')
    $ErrorActionPreference = 'Continue'
    try {
        & ssh $RemoteHost "bash abyssme-build/run.sh $sha $Mode $Target$pins" 2>&1 | ForEach-Object { $_.ToString() } | Tee-Object -FilePath $log
        $buildExit = $LASTEXITCODE
    } finally { $ErrorActionPreference = 'Stop' }
    if ($buildExit -ne 0) { throw "Remote build failed; retained log: $log" }
    $line = Get-Content $log | Where-Object { $_ -match '^Artifacts: ' } | Select-Object -Last 1
    if (!$line -or $line -notmatch '/out/(\d{8}T\d{6}Z-[0-9a-f]{12}-(unsigned|debug)-(combined|armv7|platform|portable|joint|pmb))$') {
        throw 'Missing/invalid artifact directory in build response'
    }
    $run = $Matches[1]
    if (!$run.EndsWith("-$($sha.Substring(0,12))-$Mode-$Target")) {
        throw 'Unexpected artifact directory'
    }
    $destination = Join-Path $local $run
    if (Test-Path $destination) { throw 'Refusing to merge with a previous artifact download' }
    New-Item -ItemType Directory $destination | Out-Null
    & scp "${RemoteHost}:abyssme-build/out/$run/*" $destination
    if ($LASTEXITCODE -ne 0) { throw 'Artifact download failed; partial files retained' }
    $checksums = @(Get-Content (Join-Path $destination 'SHA256SUMS.txt'))
    if ($checksums.Count -ne 1) { throw 'Expected exactly one APK checksum' }
    $info = Get-Content (Join-Path $destination 'BUILD-INFO.json') -Raw | ConvertFrom-Json
    $fields = @('revision','mode','target','sha256','apk')
    if ($usesPlatform) { $fields += @('platformInputsSha256','platformSourcesSha256') }
    if ($usesPortable) { $fields += @('portableKitSha256', 'ndkLinksSha256') }
    if ($Target -eq 'pmb') { $fields += @('pmbSourcesSha256', 'pmbBuildSha256') }
    foreach ($field in $fields) {
        if ($info.$field -isnot [string]) { throw "Expected a string for $field" }
    }
    if ($info.revision -ne $sha -or $info.mode -ne $Mode -or $info.target -ne $Target) { throw 'Artifact provenance mismatch' }
    if ($Target -eq 'joint') {
        $android = $info.android
        if ($info.applicationId -cne 'io.github.eriark.abyssme.jointcheck.debug' -or
                $android.applicationId -cne $info.applicationId -or $android.abi -cne 'arm64-v8a' -or
                $android.debug -isnot [bool] -or !$android.debug -or $android.zipalign -cne '-c -p 4' -or
                $android.appComponentFactory -cne 'io.github.eriark.abyssme.wp7.EngineFactory' -or
                $android.minSdk -cne '29' -or $android.targetSdk -cne '34' -or
                $android.versionCode -cne [string]$info.versionCode -or $android.versionName -cne $info.version -or
                $android.certificateSha256 -cnotmatch '^[0-9a-f]{64}$') {
            throw 'Unexpected joint Android package checks'
        }
    }
    if ($usesPlatform -and ($info.platformInputsSha256 -ne $PlatformInputsSha256 -or
                                    $info.platformSourcesSha256 -ne $PlatformSourcesSha256)) {
        throw 'Platform archive provenance mismatch'
    }
    if ($usesPortable) {
        $record = Join-Path $destination 'NDK-LINKS.json'
        $ndk = Get-Content $record -Raw | ConvertFrom-Json
        if ($info.portableKitSha256 -ne $PortableKitSha256 -or $ndk.portableKitSha256 -ne $PortableKitSha256 -or
                $ndk.apkSha256 -ne $info.sha256 -or $ndk.ndk -ne '28.2.13676358' -or
                $info.ndkLinksSha256 -ne (Get-FileHash -Algorithm SHA256 -LiteralPath $record).Hash) {
            throw 'Portable kit or NDK link provenance mismatch'
        }
    }
    if ($Target -eq 'pmb') {
        $record = Join-Path $destination 'PMB-BUILD.json'
        $linux = Get-Content $record -Raw | ConvertFrom-Json
        $image = (Get-Content (Join-Path $destination 'PMB-IMAGE-ID.txt') -Raw).Trim()
        if ($info.pmbSourcesSha256 -ne $PmbSourcesSha256 -or $linux.sources -ne $PmbSourcesSha256 -or
                $info.pmbBuildSha256 -ne (Get-FileHash -Algorithm SHA256 -LiteralPath $record).Hash -or
                $image -ne $linux.image) {
            throw 'Siemens cross-build provenance mismatch'
        }
    }
    $files = @(Get-ChildItem -LiteralPath $destination -File -Force | Where-Object { $_.Extension -eq '.apk' })
    if ($files.Count -ne 1 -or $files[0].Name -cne $info.apk) { throw 'Unexpected APK inventory' }
    foreach ($entry in $checksums) {
        if ($entry -notmatch '^([0-9a-f]{64})  ([A-Za-z0-9_.-]+\.apk)$') { throw 'Invalid checksum manifest' }
        $expected = $Matches[1]
        if ($info.sha256 -ne $expected -or $info.apk -ne $Matches[2]) { throw 'Artifact manifest mismatch' }
        if ((Get-FileHash (Join-Path $destination $Matches[2])).Hash.ToLowerInvariant() -ne $expected) {
            throw 'Downloaded APK checksum mismatch'
        }
    }
    Write-Output "Verified artifacts: $destination"
    Write-Output 'Unsigned APKs require local signing; this command never publishes or installs them.'
} finally { Pop-Location }
