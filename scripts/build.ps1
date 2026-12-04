#Requires -Version 5.1
<#
.SYNOPSIS
    Costruisce FlowAIForALL-<versione>-universal.apk dall'APKM originale di Flow.
.DESCRIPTION
    Pipeline: split -> merge universale -> decode -> patch -> javac/d8 -> apktool build
    -> iniezione asset + classes5.dex -> zipalign -> firma -> verifica.
    L'APKM originale non e' incluso nel repository: mettilo in input\flow.apkm.
.PARAMETER Apkm
    Percorso dell'APKM. Se omesso usa il primo input\*.apkm.
.PARAMETER OutDir
    Cartella di output (default: dist).
.PARAMETER Keystore
    Keystore di firma (default: keystore\flowai.jks).
.PARAMETER KsPass
    Password del keystore (default: flowai2026, override con FLOWAI_KS_PASS).
#>
[CmdletBinding()]
param(
    [string]$Apkm,
    [string]$OutDir,
    [string]$Keystore,
    [string]$KsPass = 'flowai2026'
)

$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'

$repo = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$work = Join-Path $repo 'work'
$tools = Join-Path $repo 'tools'
$app = Join-Path $repo 'app'
$log = Join-Path $work 'build.log'
if (-not $OutDir) { $OutDir = Join-Path $repo 'dist' }
if (-not $Keystore) { $Keystore = Join-Path $repo 'keystore\flowai.jks' }
if ($env:FLOWAI_KS_PASS) { $KsPass = $env:FLOWAI_KS_PASS }

New-Item -ItemType Directory -Force -Path $work, $OutDir | Out-Null
Remove-Item -Force $log -ErrorAction SilentlyContinue

function Write-Step([string]$Text) {
    Write-Host ""
    Write-Host "==> $Text" -ForegroundColor Cyan
}

function Invoke-Native {
    param(
        [Parameter(Mandatory = $true)][string]$FilePath,
        [string[]]$ArgumentList = @(),
        [string]$LogPath
    )
    $output = @()
    $code = 0
    $previous = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try {
        $output = & $FilePath @ArgumentList 2>&1 | Out-String
        $code = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $previous
    }
    if ($LogPath) { Out-File -FilePath $LogPath -InputObject $output -Append -Encoding utf8 }
    if ($code -ne 0) {
        Write-Host $output
        throw "Comando fallito (exit $code): $FilePath $($ArgumentList -join ' ')"
    }
    return $output
}

function Resolve-JavaHome {
    $candidates = New-Object System.Collections.Generic.List[string]
    if ($env:JAVA_HOME) { $candidates.Add($env:JAVA_HOME) }
    $candidates.Add((Join-Path $env:ProgramFiles 'Android\Android Studio\jbr'))
    $candidates.Add((Join-Path $env:LOCALAPPDATA 'Programs\Android Studio\jbr'))
    $candidates.Add((Join-Path $env:ProgramFiles 'Java\jdk-17'))
    foreach ($base in @((Join-Path $env:ProgramFiles 'Eclipse Adoptium'),
                        (Join-Path $env:ProgramFiles 'Microsoft'),
                        (Join-Path $env:ProgramFiles 'Java'))) {
        if (Test-Path $base) {
            Get-ChildItem $base -Directory -ErrorAction SilentlyContinue |
                ForEach-Object { $candidates.Add($_.FullName) }
        }
    }
    foreach ($candidate in $candidates) {
        if ($candidate -and (Test-Path (Join-Path $candidate 'bin\java.exe'))) { return $candidate }
    }
    $java = Get-Command java.exe -ErrorAction SilentlyContinue
    if ($java) { return (Split-Path (Split-Path $java.Source -Parent) -Parent) }
    throw 'JDK 17 non trovato. Installa Android Studio o imposta JAVA_HOME.'
}

function Resolve-Python {
    $candidates = New-Object System.Collections.Generic.List[string]
    if ($env:PYTHON) { $candidates.Add($env:PYTHON) }
    $candidates.Add('python')
    $candidates.Add('py')
    foreach ($candidate in $candidates) {
        try {
            $previous = $ErrorActionPreference
            $ErrorActionPreference = 'Continue'
            $text = & $candidate -c "import sys; print(sys.version_info[0])" 2>&1 | Out-String
            $code = $LASTEXITCODE
            $ErrorActionPreference = $previous
            if ($code -eq 0 -and $text.Trim() -eq '3') { return $candidate }
        } catch { }
    }
    throw 'Python 3 non trovato. Installa Python 3.10+ o imposta PYTHON.'
}

# ------------------------------------------------------------------ toolchain
$javaHome = Resolve-JavaHome
$java = Join-Path $javaHome 'bin\java.exe'
$javac = Join-Path $javaHome 'bin\javac.exe'
$jar = Join-Path $javaHome 'bin\jar.exe'
$keytool = Join-Path $javaHome 'bin\keytool.exe'

$sdk = $env:ANDROID_HOME
if (-not $sdk) { $sdk = $env:ANDROID_SDK_ROOT }
if (-not $sdk) { $sdk = Join-Path $env:LOCALAPPDATA 'Android\Sdk' }
if (-not (Test-Path $sdk)) { throw "Android SDK non trovato: $sdk (imposta ANDROID_HOME)." }

$buildTools = Join-Path $sdk 'build-tools\35.0.0'
if (-not (Test-Path (Join-Path $buildTools 'zipalign.exe'))) {
    $buildTools = Get-ChildItem (Join-Path $sdk 'build-tools') -Directory |
        Where-Object { Test-Path (Join-Path $_.FullName 'zipalign.exe') } |
        Sort-Object Name -Descending | Select-Object -First 1 -ExpandProperty FullName
}
if (-not $buildTools) { throw 'build-tools con zipalign non trovati. Installa build-tools;35.0.0.' }

$androidJar = Join-Path $sdk 'platforms\android-35\android.jar'
if (-not (Test-Path $androidJar)) {
    $platform = Get-ChildItem (Join-Path $sdk 'platforms') -Directory |
        Sort-Object Name -Descending | Select-Object -First 1
    if (-not $platform) { throw 'platforms/android-35 non trovato.' }
    $androidJar = Join-Path $platform.FullName 'android.jar'
}

$apktool = Join-Path $tools 'apktool.jar'
$apkEditor = Join-Path $tools 'APKEditor.jar'
if (-not (Test-Path $apktool) -or -not (Test-Path $apkEditor)) {
    throw 'apktool.jar / APKEditor.jar mancanti: esegui prima .\scripts\fetch-tools.ps1'
}
$python = Resolve-Python
$pythonExe = $python
$patchScript = Join-Path $PSScriptRoot 'patch_decoded.py'
$injectScript = Join-Path $PSScriptRoot 'inject.py'

# --------------------------------------------------------------------- input
if (-not $Apkm) {
    $found = Get-ChildItem (Join-Path $repo 'input') -Filter '*.apkm' -ErrorAction SilentlyContinue |
        Select-Object -First 1
    if ($found) { $Apkm = $found.FullName }
}
if (-not $Apkm -or -not (Test-Path $Apkm)) {
    throw "APKM non trovato. Scarica Flow 1.633.0 e mettilo in input\flow.apkm, oppure usa -Apkm <percorso>."
}
$Apkm = (Resolve-Path $Apkm).Path
Write-Host "APKM: $Apkm"

# ------------------------------------------------------------------ estrazione
Write-Step 'Estrazione split'
$apkmDir = Join-Path $work 'apkm'
if (Test-Path $apkmDir) { Remove-Item -Recurse -Force $apkmDir }
New-Item -ItemType Directory -Force -Path $apkmDir | Out-Null
Add-Type -AssemblyName System.IO.Compression.FileSystem
[System.IO.Compression.ZipFile]::ExtractToDirectory($Apkm, $apkmDir)
$splits = @(Get-ChildItem $apkmDir -Recurse -Filter '*.apk')
if ($splits.Count -eq 0) { throw 'Nessun file .apk dentro l''APKM.' }
$splitsDir = Join-Path $work 'splits'
if (Test-Path $splitsDir) { Remove-Item -Recurse -Force $splitsDir }
New-Item -ItemType Directory -Force -Path $splitsDir | Out-Null
foreach ($split in $splits) { Copy-Item $split.FullName $splitsDir }
Write-Host "split: $($splits.Count)"

# ---------------------------------------------------------------------- merge
Write-Step 'Merge universale (APKEditor)'
$universal = Join-Path $work 'Flow-universal-unsigned.apk'
if (Test-Path $universal) { Remove-Item -Force $universal }
if ($splits.Count -eq 1) {
    Copy-Item (Join-Path $splitsDir $splits[0].Name) $universal
} else {
    Invoke-Native $java @('-jar', $apkEditor, 'm', '-i', $splitsDir, '-o', $universal) -LogPath $log | Out-Null
}
if (-not (Test-Path $universal)) { throw 'Merge fallito: APK universale non creato.' }
Write-Host "universale: $((Get-Item $universal).Length) byte"

# --------------------------------------------------------------------- decode
Write-Step 'Decode (apktool, --no-assets)'
$decoded = Join-Path $work 'decoded'
if (Test-Path $decoded) { Remove-Item -Recurse -Force $decoded }
Invoke-Native $java @('-Xmx6g', '-jar', $apktool, 'd', '-f', '--no-assets', $universal, '-o', $decoded) -LogPath $log | Out-Null

# ---------------------------------------------------------------------- patch
Write-Step 'Patch manifest e risorse'
Invoke-Native $python @($patchScript, $decoded) | Out-Null

# -------------------------------------------------------------------- compile
Write-Step 'Compilazione modulo Java'
$classes = Join-Path $work 'java-classes'
if (Test-Path $classes) { Remove-Item -Recurse -Force $classes }
New-Item -ItemType Directory -Force -Path $classes | Out-Null
$sources = @(Get-ChildItem (Join-Path $app 'src\main\java') -Recurse -Filter '*.java' |
    ForEach-Object { $_.FullName })
$sources += (Join-Path $app 'src\stubs\com\google\android\apps\labs\whisk\MainActivity.java')
Invoke-Native $javac (@('--release', '8', '-encoding', 'UTF-8', '-classpath', $androidJar, '-d', $classes) + $sources) -LogPath $log | Out-Null

$stubJar = Join-Path $work 'stub.jar'
if (Test-Path $stubJar) { Remove-Item -Force $stubJar }
Invoke-Native $jar @('cf', $stubJar, '-C', $classes, 'com/google/android/apps/labs/whisk') | Out-Null

Write-Step 'Dex (d8)'
$dexDir = Join-Path $work 'custom-dex'
if (Test-Path $dexDir) { Remove-Item -Recurse -Force $dexDir }
New-Item -ItemType Directory -Force -Path $dexDir | Out-Null
$flowClasses = @(Get-ChildItem (Join-Path $classes 'com\flowai') -Recurse -Filter '*.class' |
    ForEach-Object { $_.FullName })
$d8Jar = Join-Path $buildTools 'lib\d8.jar'
Invoke-Native $java (@('-cp', $d8Jar, 'com.android.tools.r8.D8', '--min-api', '29',
    '--lib', $androidJar, '--lib', $stubJar, '--output', $dexDir) + $flowClasses) -LogPath $log | Out-Null

# ---------------------------------------------------------------------- build
Write-Step 'Build APK (apktool)'
$built = Join-Path $work 'flowai-built.apk'
if (Test-Path $built) { Remove-Item -Force $built }
Invoke-Native $java @('-Xmx6g', '-jar', $apktool, 'b', $decoded, '-o', $built) -LogPath $log | Out-Null

# --------------------------------------------------------------------- inject
Write-Step 'Iniezione classes5.dex + asset Flutter'
$injected = Join-Path $work 'flowai-injected.apk'
if (Test-Path $injected) { Remove-Item -Force $injected }
Invoke-Native $python @($injectScript, $built, $universal, (Join-Path $dexDir 'classes.dex'), $injected) | Out-Null

# -------------------------------------------------------------------- align
Write-Step 'Zipalign'
$aligned = Join-Path $work 'flowai-aligned.apk'
if (Test-Path $aligned) { Remove-Item -Force $aligned }
Invoke-Native (Join-Path $buildTools 'zipalign.exe') @('-p', '-f', '4', $injected, $aligned) | Out-Null

# --------------------------------------------------------------------- sign
Write-Step 'Firma'
if (-not (Test-Path $Keystore)) {
    New-Item -ItemType Directory -Force -Path (Split-Path $Keystore) | Out-Null
    Write-Host 'keystore assente: ne genero uno nuovo'
    Invoke-Native $keytool @('-genkeypair', '-v', '-keystore', $Keystore, '-alias', 'flowai',
        '-keyalg', 'RSA', '-keysize', '2048', '-validity', '12000',
        '-storepass', $KsPass, '-keypass', $KsPass,
        '-dname', 'CN=Flow AI for ALL, OU=Mod, O=FlowAI, L=Internet, C=IT') -LogPath $log | Out-Null
}

$badging = Invoke-Native (Join-Path $buildTools 'aapt2.exe') @('dump', 'badging', $universal)
$version = 'dev'
$match = [regex]::Match($badging, "versionName='([^']+)'")
if ($match.Success) { $version = $match.Groups[1].Value }

$signed = Join-Path $OutDir "FlowAIForALL-$version-universal.apk"
if (Test-Path $signed) { Remove-Item -Force $signed }
$apksigner = Join-Path $buildTools 'lib\apksigner.jar'
Invoke-Native $java @('-jar', $apksigner, 'sign', '--ks', $Keystore, '--ks-pass', "pass:$KsPass",
    '--key-pass', "pass:$KsPass", '--out', $signed, $aligned) | Out-Null

# ------------------------------------------------------------------- verify
Write-Step 'Verifica firma e allineamento'
Invoke-Native $java @('-jar', $apksigner, 'verify', '-v', '--print-certs', $signed) -LogPath $log | Out-Null
Invoke-Native (Join-Path $buildTools 'zipalign.exe') @('-c', '-p', '4', $signed) | Out-Null

$file = Get-Item $signed
$hash = (Get-FileHash $signed -Algorithm SHA256).Hash
Write-Host ''
Write-Host 'Build completata.' -ForegroundColor Green
Write-Host "APK:     $($file.FullName)"
Write-Host "Dimensione: $($file.Length) byte"
Write-Host "SHA-256:    $hash"
Write-Host "Log:        $log"
