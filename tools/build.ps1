# Builds, signs and verifies the 2048 Pure APK using the plain Android SDK tools.
# No Gradle, no AndroidX, no network access required.
#
# Two Windows quirks are handled here:
#   * aapt2 cannot open paths with non-ASCII characters, so everything is built in
#     an ASCII staging directory (%TEMP%\pure2048-build) and the APK is copied back.
#   * Windows PowerShell 5.1 reads BOM-less scripts as ANSI, so this file is ASCII
#     only and detects the toolchain instead of hard coding a Chinese path.
param(
    [string]$SdkRoot = '',
    [string]$JdkHome = '',
    [string]$VersionName = '2.9.0',
    [int]$VersionCode = 38,
    [switch]$SkipTests,
    [switch]$SkipIcon,
    [string]$BuildToolsVersion = '',
    [string]$Platform = '',
    [string]$WorkDir = ''
)

# Native tools write warnings to stderr; with Stop that becomes a terminating
# NativeCommandError on Windows PowerShell 5.1. Every call checks $LASTEXITCODE.
$ErrorActionPreference = 'Continue'
$project = Split-Path -Parent $PSScriptRoot
$workspace = Split-Path -Parent $project
# Some sandboxes deny Java write access to %TEMP%, so WorkDir can override it
# (must be an ASCII path either way, for aapt2).
if ($WorkDir -eq '') {
    $work = Join-Path $env:TEMP 'pure2048-build'
} else {
    $work = $WorkDir
}

function Step([string]$text) {
    Write-Host ''
    Write-Host ('==> ' + $text) -ForegroundColor Cyan
}

function Assert-Path([string]$path, [string]$what) {
    if (-not (Test-Path $path)) {
        throw ($what + ' not found: ' + $path)
    }
}

# ------------------------------------------------------------- tool discovery
if ($SdkRoot -eq '') {
    $candidates = @()
    $candidates += Get-ChildItem $workspace -Directory -Force -ErrorAction SilentlyContinue |
        ForEach-Object { Join-Path $_.FullName '.android_build_tools' }
    if ($env:ANDROID_SDK_ROOT) {
        $candidates += (Split-Path -Parent $env:ANDROID_SDK_ROOT)
    }
    if ($env:ANDROID_HOME) {
        $candidates += (Split-Path -Parent $env:ANDROID_HOME)
    }
    foreach ($candidate in $candidates) {
        if (Test-Path (Join-Path $candidate 'android-sdk\build-tools')) {
            $SdkRoot = Join-Path $candidate 'android-sdk'
            if ($JdkHome -eq '') {
                $javaCandidates = @(Get-ChildItem (Join-Path $candidate 'jdk17') -Directory -ErrorAction SilentlyContinue |
                    ForEach-Object { $_.FullName } |
                    Where-Object { Test-Path (Join-Path $_ 'bin\javac.exe') })
                if ($javaCandidates.Count -gt 0) {
                    $JdkHome = $javaCandidates[0]
                }
            }
            break
        }
    }
}

if ($SdkRoot -eq '') {
    throw 'Android SDK not found. Pass -SdkRoot.'
}
if ($JdkHome -eq '') {
    throw 'JDK 17 not found. Pass -JdkHome.'
}
Assert-Path (Join-Path $JdkHome 'bin\javac.exe') 'javac'

$buildToolsRoot = Join-Path $SdkRoot 'build-tools'
if ($BuildToolsVersion -eq '') {
    $bt = Get-ChildItem $buildToolsRoot -Directory |
        Where-Object { Test-Path (Join-Path $_.FullName 'aapt2.exe') } |
        Sort-Object { [version]$_.Name } -Descending |
        Select-Object -First 1
    if (-not $bt) {
        throw 'No usable build-tools found.'
    }
    $BuildToolsVersion = $bt.Name
}
$buildTools = Join-Path $buildToolsRoot $BuildToolsVersion

if ($Platform -eq '') {
    $platforms = @(Get-ChildItem (Join-Path $SdkRoot 'platforms') -Directory |
        Where-Object { Test-Path (Join-Path $_.FullName 'android.jar') })
    $preferred = $platforms | Where-Object { $_.Name -eq 'android-35' } | Select-Object -First 1
    if (-not $preferred) {
        $preferred = $platforms |
            Sort-Object { [int]($_.Name -replace '[^0-9]', '') } -Descending |
            Select-Object -First 1
    }
    if (-not $preferred) {
        throw 'No android platform (android.jar) found.'
    }
    $Platform = $preferred.Name
}

$androidJar = Join-Path (Join-Path $SdkRoot 'platforms') (Join-Path $Platform 'android.jar')
$aapt2 = Join-Path $buildTools 'aapt2.exe'
$d8 = Join-Path $buildTools 'd8.bat'
$zipalign = Join-Path $buildTools 'zipalign.exe'
$apksigner = Join-Path $buildTools 'apksigner.bat'
$javac = Join-Path $JdkHome 'bin\javac.exe'
$java = Join-Path $JdkHome 'bin\java.exe'
$jar = Join-Path $JdkHome 'bin\jar.exe'
$keytool = Join-Path $JdkHome 'bin\keytool.exe'

Assert-Path $androidJar 'android.jar'
Assert-Path $aapt2 'aapt2.exe'
Assert-Path $d8 'd8.bat'
Assert-Path $zipalign 'zipalign.exe'
Assert-Path $apksigner 'apksigner.bat'

Step ('Toolchain: build-tools ' + $BuildToolsVersion + ', platform ' + $Platform)
Write-Host ('    JDK:  ' + $JdkHome)
Write-Host ('    work: ' + $work)

$env:JAVA_HOME = $JdkHome
$env:PATH = (Join-Path $JdkHome 'bin') + ';' + $buildTools + ';' + $env:PATH

if (-not $SkipIcon -and -not (Test-Path (Join-Path $project 'res\mipmap-xxhdpi\ic_launcher.png'))) {
    Step 'Generating launcher icons'
    & (Join-Path $PSScriptRoot 'gen-icon.ps1')
}

Step 'Staging sources into an ASCII build directory'
if (Test-Path $work) {
    Remove-Item $work -Recurse -Force
}
New-Item -ItemType Directory -Force -Path $work | Out-Null
Copy-Item (Join-Path $project 'src') (Join-Path $work 'src') -Recurse
Copy-Item (Join-Path $project 'res') (Join-Path $work 'res') -Recurse
if (Test-Path (Join-Path $project 'assets')) {
    Copy-Item (Join-Path $project 'assets') (Join-Path $work 'assets') -Recurse
}
Copy-Item (Join-Path $project 'test') (Join-Path $work 'test') -Recurse
Copy-Item (Join-Path $project 'AndroidManifest.xml') (Join-Path $work 'AndroidManifest.xml')

$persistentKeystore = Join-Path $project 'keystore\pure2048.jks'
New-Item -ItemType Directory -Force -Path (Join-Path $work 'keystore') | Out-Null
if (Test-Path $persistentKeystore) {
    Copy-Item $persistentKeystore (Join-Path $work 'keystore\pure2048.jks')
}

$root = $work
# aapt2 (a C++ tool) cannot open the SDK jar through a non-ASCII path either.
$sdkAndroidJar = $androidJar
$androidJar = Join-Path $work 'android.jar'
Copy-Item $sdkAndroidJar $androidJar -Force
$out = Join-Path $work 'out'
$classesDir = Join-Path $out 'classes'
$genDir = Join-Path $out 'gen'
$dexDir = Join-Path $out 'dex'
New-Item -ItemType Directory -Force -Path $classesDir, $genDir, $dexDir | Out-Null

# ------------------------------------------------------------------ engine tests
if (-not $SkipTests) {
    Step 'Running engine tests on the JVM'
    $testOut = Join-Path $out 'test-classes'
    New-Item -ItemType Directory -Force -Path $testOut | Out-Null
    $testFiles = @()
    $testFiles += Get-ChildItem (Join-Path $root 'src\com\pure2048\core') -Filter '*.java' |
        ForEach-Object { $_.FullName }
    $testFiles += Get-ChildItem (Join-Path $root 'src\com\pure2048\games') -Filter '*.java' -Recurse |
        ForEach-Object { $_.FullName }
    $testFiles += Get-ChildItem (Join-Path $root 'test') -Recurse -Filter '*.java' |
        ForEach-Object { $_.FullName }
    $testOnnx = Join-Path $project 'libs\onnxruntime.jar'
    $testCp = @()
    if (Test-Path $testOnnx) { $testCp = @('-classpath', $testOnnx) }
    & $javac --release 8 -encoding UTF-8 @testCp -d $testOut @testFiles
    if ($LASTEXITCODE -ne 0) {
        throw 'engine test compilation failed'
    }
    & $java -cp $testOut com.pure2048.core.TestMain
    if ($LASTEXITCODE -ne 0) {
        throw 'engine tests failed'
    }
    & $java -cp $testOut com.pure2048.games.GameTests
    if ($LASTEXITCODE -ne 0) {
        throw 'mini game tests failed'
    }
    & $java -cp $testOut com.pure2048.games.DdzTests
    if ($LASTEXITCODE -ne 0) {
        throw 'doudizhu rules tests failed'
    }
    & $java -cp $testOut com.pure2048.games.DdzFeatureTests
    if ($LASTEXITCODE -ne 0) {
        throw 'doudizhu feature tests failed'
    }
    & $java -cp $testOut com.pure2048.games.DdzGameTests
    if ($LASTEXITCODE -ne 0) {
        throw 'doudizhu game tests failed'
    }
    & $java -cp $testOut com.pure2048.games.DdzAITests
    if ($LASTEXITCODE -ne 0) {
        throw 'doudizhu AI tests failed'
    }
    & $java -cp $testOut com.pure2048.games.TableGameTests
    if ($LASTEXITCODE -ne 0) {
        throw 'table game tests failed'
    }
}

# --------------------------------------------------------------------- resources
Step 'Compiling resources (aapt2)'
$resZip = Join-Path $out 'resources.zip'
& $aapt2 compile --dir (Join-Path $root 'res') -o $resZip
if ($LASTEXITCODE -ne 0) {
    throw 'aapt2 compile failed'
}

Step 'Linking resources and generating R.java'
$baseApk = Join-Path $out 'base.apk'
& $aapt2 link -o $baseApk -I $androidJar --manifest (Join-Path $root 'AndroidManifest.xml') `
    -R $resZip --java $genDir --auto-add-overlay `
    --min-sdk-version 21 --target-sdk-version 35 `
    --version-code $VersionCode --version-name $VersionName
if ($LASTEXITCODE -ne 0) {
    throw 'aapt2 link failed'
}
Assert-Path (Join-Path $genDir 'com\pure2048\game\R.java') 'R.java'

# -------------------------------------------------------------------------- java
Step 'Compiling Java sources'
$sources = @()
$sources += Get-ChildItem (Join-Path $root 'src') -Recurse -Filter '*.java' | ForEach-Object { $_.FullName }
$sources += Get-ChildItem $genDir -Recurse -Filter '*.java' | ForEach-Object { $_.FullName }
$onnxJar = Join-Path $project 'libs\onnxruntime.jar'
$mainCp = $androidJar
if (Test-Path $onnxJar) { $mainCp = $androidJar + ';' + $onnxJar }
& $javac --release 8 -encoding UTF-8 -classpath $mainCp -d $classesDir @sources
if ($LASTEXITCODE -ne 0) {
    throw 'javac failed'
}

Step 'Dexing (d8)'
$classesJar = Join-Path $out 'classes.jar'
& $jar --create --file $classesJar -C $classesDir .
if ($LASTEXITCODE -ne 0) {
    throw 'jar failed'
}
# The ONNX Runtime jar must be dexed too, not just put on the compile classpath.
$dexInputs = @($classesJar)
$ortJar = Join-Path $project 'libs\onnxruntime.jar'
if (Test-Path $ortJar) { $dexInputs += $ortJar }
& $d8 --release --min-api 21 --lib $androidJar --output $dexDir @dexInputs
if ($LASTEXITCODE -ne 0) {
    throw 'd8 failed'
}
Assert-Path (Join-Path $dexDir 'classes.dex') 'classes.dex'

Step 'Packaging APK'
$unsigned = Join-Path $out 'app-unsigned.apk'
Copy-Item $baseApk $unsigned -Force
& $jar --update --file $unsigned -C $dexDir classes.dex
$libsRoot = Join-Path $project 'libs'
if (Test-Path $libsRoot) {
    $libStage = Join-Path $out 'lib-stage'
    if (Test-Path $libStage) { Remove-Item $libStage -Recurse -Force }
    $abiDirs = Get-ChildItem $libsRoot -Directory | Where-Object { $_.Name -ne 'x86_64' -or $env:MG_ALL_ABIS -eq '1' }
    foreach ($abi in $abiDirs) {
        $target = Join-Path $libStage ('lib\' + $abi.Name)
        New-Item -ItemType Directory -Force -Path $target | Out-Null
        Copy-Item (Join-Path $abi.FullName '*.so') $target
        Write-Host ("    native libs: " + $abi.Name)
    }
    if (Test-Path $libStage) {
        & $jar --update --file $unsigned -C $libStage .
        if ($LASTEXITCODE -ne 0) { throw 'packaging native libs failed' }
    }
}
if (Test-Path (Join-Path $root 'assets')) {
    $assetsStage = Join-Path $out 'assets-stage'
    if (Test-Path $assetsStage) { Remove-Item $assetsStage -Recurse -Force }
    New-Item -ItemType Directory -Force -Path $assetsStage | Out-Null
    Copy-Item (Join-Path $root 'assets') (Join-Path $assetsStage 'assets') -Recurse
    & $jar --update --file $unsigned -C $assetsStage .
    if ($LASTEXITCODE -ne 0) {
        throw 'packaging assets failed'
    }
}
if ($LASTEXITCODE -ne 0) {
    throw 'packaging classes.dex failed'
}

Step 'Aligning'
$aligned = Join-Path $out 'app-aligned.apk'
& $zipalign -f -p 4 $unsigned $aligned
if ($LASTEXITCODE -ne 0) {
    throw 'zipalign failed'
}

Step 'Signing'
$keystore = Join-Path $work 'keystore\pure2048.jks'
$storePass = 'pure2048-local-signing'
if (-not (Test-Path $keystore)) {
    & $keytool -genkeypair -v -keystore $keystore -alias pure2048 -keyalg RSA -keysize 2048 `
        -validity 10000 -storepass $storePass -keypass $storePass `
        -dname 'CN=Pure2048, OU=Mobile, O=Pure2048, L=Beijing, ST=Beijing, C=CN'
    if ($LASTEXITCODE -ne 0) {
        throw 'keytool failed'
    }
}
$finalApk = Join-Path $work ('MiniGames-' + $VersionName + '.apk')
& $apksigner sign --ks $keystore --ks-key-alias pure2048 `
    --ks-pass ('pass:' + $storePass) --key-pass ('pass:' + $storePass) `
    --out $finalApk $aligned
if ($LASTEXITCODE -ne 0) {
    throw 'apksigner sign failed'
}

Step 'Verifying signature'
& $apksigner verify --verbose --print-certs $finalApk
if ($LASTEXITCODE -ne 0) {
    throw 'apksigner verify failed'
}

Step 'Publishing to dist'
$dist = Join-Path $project 'dist'
if (-not (Test-Path $dist)) {
    New-Item -ItemType Directory -Force -Path $dist | Out-Null
}
$published = Join-Path $dist ('MiniGames-' + $VersionName + '.apk')
Copy-Item $finalApk $published -Force
if (-not (Test-Path $persistentKeystore)) {
    New-Item -ItemType Directory -Force -Path (Split-Path -Parent $persistentKeystore) | Out-Null
    Copy-Item $keystore $persistentKeystore -Force
}

Step 'APK summary'
& $aapt2 dump badging $published | Select-String -Pattern 'package:|application-label|sdkVersion|targetSdkVersion|uses-permission|launchable-activity'
$size = [Math]::Round((Get-Item $published).Length / 1KB, 1)
Write-Host ''
Write-Host ('APK OK  ->  ' + $published + '  (' + $size + ' KB)') -ForegroundColor Green

































