param(
    [switch]$Clean
)

$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot

$sdk = $env:ANDROID_SDK_ROOT
if (-not $sdk) { $sdk = $env:ANDROID_HOME }
if (-not $sdk) { $sdk = 'D:\AndroidSdk' }

$androidJar = Join-Path $sdk 'platforms\android-34\android.jar'
if (-not (Test-Path $androidJar)) {
    throw "Android SDK platform 34 not found at $androidJar"
}

$jdk = $env:JAVA_HOME
if (-not $jdk -or -not (Test-Path (Join-Path $jdk 'bin\javac.exe'))) {
    $jdkCandidate = Get-ChildItem (Join-Path $sdk 'jdk') -Directory -ErrorAction SilentlyContinue |
        Sort-Object Name -Descending | Select-Object -First 1
    if (-not $jdkCandidate) { throw 'JDK not found. Set JAVA_HOME.' }
    $jdk = $jdkCandidate.FullName
}
$env:JAVA_HOME = $jdk
$env:Path = (Join-Path $jdk 'bin') + ';' + $env:Path

$buildTools = Join-Path $sdk 'build-tools\34.0.0'
$aapt2 = Join-Path $buildTools 'aapt2.exe'
$d8 = Join-Path $buildTools 'd8.bat'
$zipalign = Join-Path $buildTools 'zipalign.exe'
$apksigner = Join-Path $buildTools 'apksigner.bat'
$lambdaStubs = Join-Path $buildTools 'core-lambda-stubs.jar'
$javac = Join-Path $jdk 'bin\javac.exe'
$jar = Join-Path $jdk 'bin\jar.exe'
$keytool = Join-Path $jdk 'bin\keytool.exe'

$build = Join-Path $root 'build'
$gen = Join-Path $build 'gen'
$classes = Join-Path $build 'classes'
$dex = Join-Path $build 'dex'
$dist = Join-Path $root 'dist'
$ksDir = Join-Path $root 'keystore'
$apk = Join-Path $dist 'DayFlow-v5.0.0.apk'

if ($Clean) {
    foreach ($name in @('gen', 'classes', 'dex', 'res.zip', 'unaligned.apk', 'staged.apk', 'aligned.apk')) {
        $target = Join-Path $build $name
        if (Test-Path $target) {
            $resolvedTarget = (Resolve-Path $target).Path
            if (-not $resolvedTarget.StartsWith($root, [System.StringComparison]::OrdinalIgnoreCase)) {
                throw "Refusing to remove path outside project: $resolvedTarget"
            }
            Remove-Item $resolvedTarget -Recurse -Force
        }
    }
}

foreach ($dir in @($gen, $classes, $dex, $dist, $ksDir)) {
    New-Item -ItemType Directory -Force -Path $dir | Out-Null
}

$resZip = Join-Path $build 'res.zip'
$unaligned = Join-Path $build 'unaligned.apk'
$staged = Join-Path $build 'staged.apk'
$aligned = Join-Path $build 'aligned.apk'

foreach ($file in @($resZip, $unaligned, $staged, $aligned, $apk)) {
    if (Test-Path $file) { Remove-Item $file -Force }
}

Write-Host '==> 1/6 aapt2 compile'
& $aapt2 compile --dir (Join-Path $root 'res') -o $resZip
if ($LASTEXITCODE -ne 0) { throw 'aapt2 compile failed' }

Write-Host '==> 2/6 aapt2 link'
& $aapt2 link `
    -o $unaligned `
    -I $androidJar `
    --manifest (Join-Path $root 'AndroidManifest.xml') `
    --java $gen `
    --custom-package com.luohaowen.dayflow `
    --min-sdk-version 26 `
    --target-sdk-version 34 `
    --version-code 23 `
    --version-name 5.0.0 `
    --auto-add-overlay `
    $resZip
if ($LASTEXITCODE -ne 0) { throw 'aapt2 link failed' }

Write-Host '==> 3/6 javac'
$sources = @()
$sources += Get-ChildItem (Join-Path $root 'src') -Recurse -Filter *.java | ForEach-Object FullName
$sources += Get-ChildItem $gen -Recurse -Filter *.java | ForEach-Object FullName
& $javac `
    "-J-Duser.language=en" `
    "-J-Duser.country=US" `
    -encoding UTF-8 `
    -source 8 `
    -target 8 `
    -Xlint:-options `
    -bootclasspath "$androidJar;$lambdaStubs" `
    -classpath $androidJar `
    -d $classes `
    @sources
if ($LASTEXITCODE -ne 0) { throw 'javac failed' }

Write-Host '==> 4/6 d8'
$classesJar = Join-Path $build 'classes.jar'
if (Test-Path $classesJar) { Remove-Item $classesJar -Force }
& $jar cf $classesJar -C $classes .
if ($LASTEXITCODE -ne 0) { throw 'classes jar failed' }
& $d8 --release --lib $androidJar --min-api 26 --output $dex $classesJar
if ($LASTEXITCODE -ne 0) { throw 'd8 failed' }

Write-Host '==> 5/6 package and align'
Copy-Item $unaligned $staged
& $jar uf $staged -C $dex classes.dex
if ($LASTEXITCODE -ne 0) { throw 'jar update failed' }
& $zipalign -f 4 $staged $aligned
if ($LASTEXITCODE -ne 0) { throw 'zipalign failed' }

Write-Host '==> 6/6 sign'
$ks = Join-Path $ksDir 'dayflow-debug.jks'
if (-not (Test-Path $ks)) {
    & $keytool -genkeypair `
        -keystore $ks `
        -storepass android `
        -alias dayflow `
        -keypass android `
        -dname 'CN=DayFlow Debug,O=Local,C=CN' `
        -keyalg RSA `
        -keysize 2048 `
        -validity 10000 `
        -noprompt
    if ($LASTEXITCODE -ne 0) { throw 'keytool failed' }
}
& $apksigner sign `
    --ks $ks `
    --ks-pass pass:android `
    --key-pass pass:android `
    --out $apk `
    $aligned
if ($LASTEXITCODE -ne 0) { throw 'apksigner sign failed' }

Write-Host '==> verify'
& $apksigner verify --verbose --print-certs $apk
if ($LASTEXITCODE -ne 0) { throw 'apksigner verify failed' }
& $aapt2 dump badging $apk | Select-Object -First 12

$size = (Get-Item $apk).Length
Write-Host ("APK ready: {0} ({1:N1} KB)" -f $apk, ($size / 1KB))
