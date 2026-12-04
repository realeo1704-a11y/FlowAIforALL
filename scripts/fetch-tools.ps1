#Requires -Version 5.1
<#
.SYNOPSIS
    Scarica apktool e APKEditor usati da build.ps1.
.PARAMETER Force
    Riscarica anche se i file esistono.
#>
[CmdletBinding()]
param([switch]$Force)

$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'

$repo = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$tools = Join-Path $repo 'tools'
New-Item -ItemType Directory -Force -Path $tools | Out-Null

$items = @(
    @{
        Name = 'apktool.jar'
        Url = 'https://github.com/iBotPeaches/Apktool/releases/download/v2.11.1/apktool_2.11.1.jar'
        Size = 24562875
    },
    @{
        Name = 'APKEditor.jar'
        Url = 'https://github.com/REAndroid/APKEditor/releases/download/V1.4.4/APKEditor-1.4.4.jar'
        Size = 7597284
    }
)

foreach ($item in $items) {
    $destination = Join-Path $tools $item.Name
    if ((Test-Path $destination) -and -not $Force) {
        $length = (Get-Item $destination).Length
        if ($length -eq $item.Size) {
            Write-Host "gia' presente: $($item.Name) ($length byte)"
            continue
        }
        Write-Host "dimensione inattesa per $($item.Name): riscarico"
    }
    Write-Host "scarico $($item.Name)..."
    try {
        Invoke-WebRequest -Uri $item.Url -OutFile $destination -UseBasicParsing
    } catch {
        Remove-Item -Force $destination -ErrorAction SilentlyContinue
        throw "Download fallito per $($item.Name): $($_.Exception.Message)`nScaricalo a mano da $($item.Url) e mettilo in tools\$($item.Name)."
    }
    $length = (Get-Item $destination).Length
    if ($length -ne $item.Size) {
        Remove-Item -Force $destination
        throw "Dimensione errata per $($item.Name) ($length byte): download incompleto."
    }
    Write-Host "ok: $($item.Name) ($length byte)"
}

Write-Host 'Strumenti pronti in tools\'