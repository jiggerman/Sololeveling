$ErrorActionPreference = 'Stop'
$pack = Join-Path $PSScriptRoot 'addons'
if (!(Test-Path -LiteralPath $pack)) {
    Write-Host 'Source code only. Download SoloLeveling.zip from the release and extract it.'
    Start-Process 'https://github.com/jiggerman/Sololeveling/releases/latest'
    exit 1
}
$profile = Join-Path $env:APPDATA '.minecraft\versions\SoloLeveling'
$config = Join-Path $profile 'SoloLeveling.json'
$dest = Join-Path $PSScriptRoot 'mods'
$auto = $false
if (Test-Path -LiteralPath $config -PathType Leaf) {
    $json = Get-Content -LiteralPath $config -Raw -Encoding UTF8 | ConvertFrom-Json
    $argsText = $json.arguments.game | ConvertTo-Json -Depth 12 -Compress
    $mods = Join-Path $profile 'mods'
    if ($argsText -match '"--fml.neoForgeVersion"' -and $argsText -match '"21\.1\.262"' -and
        $argsText -match '"1\.21\.1"' -and
        (!(Test-Path -LiteralPath $mods) -or !(Get-ChildItem -LiteralPath $mods -Force))) {
        $auto = (Read-Host "Install into $mods ? [y/N]") -eq 'y'
        if ($auto) { $dest = $mods }
    }
}
$hash = '66173B1E9C91AE57F9BBB75AD43227E2A4DBB50B314C602A034E30FAB7B4F3ED'
$name = 'monarchslegacy-1.2.0.jar'
$source = Join-Path $PSScriptRoot $name
$temp = $null
try {
    if (!(Test-Path -LiteralPath $source -PathType Leaf)) {
        Write-Host 'Downloading Monarchs Legacy 1.2.0 from CurseForge...'
        $temp = [IO.Path]::GetTempFileName()
        $source = $temp
        [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
        $client = New-Object Net.WebClient
        try {
            $client.DownloadFile("https://edge.forgecdn.net/files/9636/054/$name", $source)
        } catch {
            throw "Download failed. Put $name beside Install.cmd from https://www.curseforge.com/minecraft/mc-mods/monarchs-legacy/files/9636054"
        } finally { $client.Dispose() }
    }
    $sha = [Security.Cryptography.SHA256]::Create()
    $stream = [IO.File]::OpenRead($source)
    try { $actual = [BitConverter]::ToString($sha.ComputeHash($stream)).Replace('-', '') }
    finally { $stream.Dispose(); $sha.Dispose() }
    if ($actual -ne $hash) {
        throw 'Unexpected Monarchs Legacy file. Installation stopped.'
    }
    $files = @{
        'shadowrelease-1.1.0.jar' = (Join-Path $pack 'shadowrelease-1.1.0.jar')
        'seoulgenfix-0.1.0.jar' = (Join-Path $pack 'seoulgenfix-0.1.0.jar')
    }
    $files[$name] = $source
    foreach ($file in $files.Values) {
        if (!(Test-Path -LiteralPath $file -PathType Leaf)) { throw "Missing $file" }
    }
    [IO.Directory]::CreateDirectory($dest) | Out-Null
    if (Get-ChildItem -LiteralPath $dest -Force) { throw "Folder is not empty: $dest" }
    foreach ($file in $files.Keys) {
        [IO.File]::Copy($files[$file], (Join-Path $dest $file), $false)
    }
    if ($auto) { Write-Host 'Ready. Start SoloLeveling in TLauncher.' }
    else { Write-Host "Use TL MODS > Manual installation to add all 3 files from $dest" }
} finally {
    if ($temp) { Remove-Item -LiteralPath $temp }
}
