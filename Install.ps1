param([string]$GameRoot = "$env:APPDATA\.minecraft", [switch]$NoLaunch)
$ErrorActionPreference = 'Stop'
$GameRoot = [IO.Path]::GetFullPath($GameRoot)
$id = 'SoloLeveling-Cinema-1.1.0'
$target = Join-Path $GameRoot "versions\$id"
$launcher = Join-Path $GameRoot 'TLauncher.exe'
$utf8 = New-Object Text.UTF8Encoding($false)
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12

function Get-VerifiedFile($Url, $Path, $Digest) {
    $client = New-Object Net.WebClient
    try { $client.DownloadFile($Url, $Path) }
    finally { $client.Dispose() }
    Confirm-FileHash $Path $Digest
}

function Confirm-FileHash($Path, $Digest) {
    $sha = [Security.Cryptography.SHA256]::Create()
    $stream = [IO.File]::OpenRead($Path)
    try { $actual = [BitConverter]::ToString($sha.ComputeHash($stream)).Replace('-', '') }
    finally { $stream.Dispose(); $sha.Dispose() }
    if ($actual -ne $Digest) { throw "Checksum mismatch: $Path" }
}

function Convert-Arguments($Items) {
    foreach ($item in $Items) {
        if ($item -is [string]) {
            if ($item -eq '${game_directory}') { $item = $target }
            @{ values = @($item); rules = @() }
        } else {
            @{ values = @($item.value); rules = @($item.rules) }
        }
    }
}

function New-LocalVersion($Base, $Neo, $Output) {
    $v = Get-Content -LiteralPath "$Base\1.21.1.json" -Raw -Encoding UTF8 | ConvertFrom-Json
    $n = Get-Content -LiteralPath $Neo -Raw -Encoding UTF8 | ConvertFrom-Json
    if ($v.id -ne '1.21.1' -or $n.id -ne 'neoforge-21.1.262' -or $n.inheritsFrom -ne $v.id) {
        throw 'Unexpected Minecraft or NeoForge version'
    }
    $v.id = $id
    $v.mainClass = $n.mainClass
    $v.arguments.game = @(Convert-Arguments ($v.arguments.game + $n.arguments.game))
    $v.arguments.jvm = @(Convert-Arguments ($v.arguments.jvm + $n.arguments.jvm))
    if ($v.arguments.game.values -notcontains $target) { throw 'Missing isolated game directory' }

    # TLauncher stores resolved libraries and arguments in the local version.
    $overrides = @{}
    $v.libraries = @(foreach ($lib in ($n.libraries + $v.libraries)) {
        $key = ($lib.name.Split(':')[0..1] -join ':')
        if ($n.libraries -contains $lib) { $overrides[$key] = $true }
        elseif ($overrides[$key]) { continue }
        $entry = @{ name = $lib.name; artifact = $lib.downloads.artifact }
        if ($lib.rules) { $entry.rules = $lib.rules }
        $entry
    })
    [IO.File]::Copy("$Base\1.21.1.jar", "$Output\$id.jar")
    [IO.File]::WriteAllText("$Output\$id.json", ($v | ConvertTo-Json -Depth 25), $utf8)
}

function Install-Pack {
    $profile = "$work\profile"
    [IO.Directory]::CreateDirectory("$profile\mods") | Out-Null
    foreach ($jar in 'shadowrelease-1.1.0.jar','seoulgenfix-0.1.0.jar',
                     'seoulfacades-0.3.1.jar','seoultraffic-0.1.0.jar','seoulvisuals-0.1.0.jar') {
        [IO.File]::Copy("$PSScriptRoot\addons\$jar", "$profile\mods\$jar")
    }
    $lock = Get-Content -LiteralPath "$PSScriptRoot\cinema.json" -Raw -Encoding UTF8 | ConvertFrom-Json
    foreach ($entry in $lock.files.PSObject.Properties) {
        if (!$entry.Name.StartsWith('settings/')) { continue }
        $relative = $entry.Name.Substring(9)
        if ($relative -notmatch '^(options\.txt|(config|resourcepacks|shaderpacks)/[a-zA-Z0-9_.-]+)$') {
            throw "Invalid Cinema setting: $relative"
        }
        $dest = Join-Path $profile $relative
        [IO.Directory]::CreateDirectory([IO.Path]::GetDirectoryName($dest)) | Out-Null
        [IO.File]::Copy("$PSScriptRoot\settings\$relative", $dest)
        Confirm-FileHash $dest $entry.Value
    }
    foreach ($item in $lock.downloads) {
        if ($item.file -notmatch '^[a-zA-Z0-9_.+-]+\.(jar|zip)$' -or $item.url -notlike 'https://cdn.modrinth.com/data/*') {
            throw 'Invalid Cinema dependency'
        }
        $folder = if ($item.file.EndsWith('.zip')) { 'shaderpacks' } else { 'mods' }
        Write-Host "Downloading $($item.file)..."
        Get-VerifiedFile $item.url "$profile\$folder\$($item.file)" $item.sha256
    }
    $java = "$GameRoot\runtime\java-runtime-delta\windows\java-runtime-delta\bin\java.exe"
    if (![IO.File]::Exists($java)) {
        Write-Host 'Getting a temporary Java 21 runtime...'
        Get-VerifiedFile 'https://github.com/adoptium/temurin21-binaries/releases/download/jdk-21.0.13.1%2B2/OpenJDK21U-jre_x64_windows_hotspot_21.0.13.1_2.zip' "$work\java.zip" 'e15ee1e54a5a3b38027a09cedfa87bc3348d7dd3ce50866dd3d9671d7fffc6c1'
        Add-Type -AssemblyName System.IO.Compression.FileSystem
        [IO.Compression.ZipFile]::ExtractToDirectory("$work\java.zip", "$work\jre")
        $java = (Get-ChildItem -LiteralPath "$work\jre" -Filter java.exe -Recurse | Select-Object -First 1).FullName
    }
    Write-Host 'Downloading Monarchs Legacy 1.2.0...'
    Get-VerifiedFile 'https://edge.forgecdn.net/files/9636/054/monarchslegacy-1.2.0.jar' "$profile\mods\monarchslegacy-1.2.0.jar" '66173B1E9C91AE57F9BBB75AD43227E2A4DBB50B314C602A034E30FAB7B4F3ED'
    Write-Host 'Installing Minecraft 1.21.1 and NeoForge 21.1.262. This may take several minutes...'
    Get-VerifiedFile 'https://maven.neoforged.net/releases/net/neoforged/neoforge/21.1.262/neoforge-21.1.262-installer.jar' "$work\installer.jar" 'E86F5D78ED310465BD1ECF79823ABCBC58782699B068AC776F4C5E226D994A8F'
    $mc = "$work\mc"
    [IO.Directory]::CreateDirectory($mc) | Out-Null
    [IO.File]::WriteAllText("$mc\launcher_profiles.json", '{}', $utf8)
    Push-Location -LiteralPath $work
    try {
        & $java -jar installer.jar --installClient mc
        if ($LASTEXITCODE -ne 0) { throw "NeoForge installer failed ($LASTEXITCODE)" }
    } finally { Pop-Location }
    if (![IO.File]::Exists("$mc\libraries\net\neoforged\neoforge\21.1.262\neoforge-21.1.262-client.jar")) {
        throw 'NeoForge client was not generated'
    }
    New-LocalVersion "$mc\versions\1.21.1" "$mc\versions\neoforge-21.1.262\neoforge-21.1.262.json" $profile
    foreach ($file in Get-ChildItem -LiteralPath "$mc\libraries" -File -Recurse -Filter '*.jar') {
        $dest = Join-Path $GameRoot $file.FullName.Substring($mc.Length + 1)
        if (![IO.File]::Exists($dest)) {
            [IO.Directory]::CreateDirectory([IO.Path]::GetDirectoryName($dest)) | Out-Null
            [IO.File]::Move($file.FullName, $dest)
        }
    }
    [IO.Directory]::CreateDirectory("$GameRoot\versions") | Out-Null
    [IO.Directory]::Move($profile, $target)
}

if (!(Test-Path -LiteralPath "$PSScriptRoot\addons")) {
    throw 'Download and extract SoloLeveling.zip from https://github.com/jiggerman/Sololeveling/releases/latest'
}
if (Test-Path -LiteralPath $target) {
    Write-Host "Already exists. No files changed: $target"
} else {
    $work = Join-Path $GameRoot ('sl-' + [guid]::NewGuid().ToString('N').Substring(0,12))
    if (Test-Path -LiteralPath $work) { throw 'Temporary path already exists' }
    [IO.Directory]::CreateDirectory($work) | Out-Null
    try { Install-Pack }
    finally {
        $resolved = (Resolve-Path -LiteralPath $work).ProviderPath
        if ($resolved -eq $work -and [IO.Path]::GetFileName($resolved) -match '^sl-[a-f0-9]{12}$') {
            for ($attempt = 1; $attempt -le 5; $attempt++) {
                try {
                    Remove-Item -LiteralPath $resolved -Recurse -Force -ErrorAction Stop
                    break
                } catch {
                    if ($attempt -eq 5) { Write-Warning "Could not clean temporary folder: $resolved" }
                    else { Start-Sleep -Seconds 2 }
                }
            }
        }
    }
    Write-Host "Installed $id"
}
Write-Host "Open TLauncher, select $id and click Play. Restart TLauncher if already open."
if (!$NoLaunch -and [IO.File]::Exists($launcher)) { Start-Process -FilePath $launcher -WorkingDirectory $GameRoot }
