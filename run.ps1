param(
    [switch]$BuildOnly
)

$ErrorActionPreference = 'Stop'
Push-Location -LiteralPath $PSScriptRoot
try {
    $gameSources = @(Get-ChildItem -LiteralPath src -Recurse -Filter *.java |
        ForEach-Object { $_.FullName })
    & javac -encoding UTF-8 -d out $gameSources
    if ($LASTEXITCODE -ne 0) {
        throw 'Game compilation failed. The previous build was not launched.'
    }

    if (-not $BuildOnly) {
        & java -cp 'out;res' Main.Main
        exit $LASTEXITCODE
    }
} finally {
    Pop-Location
}
