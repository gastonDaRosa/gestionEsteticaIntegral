$ErrorActionPreference = 'Stop'

$base = 'https://esteticaysaludlenizaacuna.koobing.uy'
$output = Join-Path $PSScriptRoot 'koobing_assets'
New-Item -ItemType Directory -Force -Path $output | Out-Null

$assets = @(
    '/_next/static/chunks/pages/index-eff3b415189cda5b.js',
    '/_next/static/chunks/533-3c42e82c6c8ab115.js',
    '/_next/static/chunks/21-006584fb255b5a9f.js',
    '/_next/static/chunks/pages/_app-c48ae660bad5753e.js'
)

foreach ($asset in $assets) {
    $name = Split-Path $asset -Leaf
    $target = Join-Path $output $name
    Invoke-WebRequest -Uri ($base + $asset) -UseBasicParsing -TimeoutSec 30 -OutFile $target
    Get-Item -LiteralPath $target | Select-Object Name, Length
}
