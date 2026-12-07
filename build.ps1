# Build Klodik.apk without Gradle: aapt2 -> javac -> d8 -> zipalign -> apksigner.
# Needs: Android SDK (build-tools 36, platform android-36) and a JDK (looked up in ~/.jdks or JAVA_HOME).
param([string]$Version = '1.0', [int]$Code = 1)
$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
$sdk = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { Join-Path $env:LOCALAPPDATA 'Android\Sdk' }
$bt = Join-Path $sdk 'build-tools\36.0.0'
$jar = Join-Path $sdk 'platforms\android-36\android.jar'
$jdk = if ($env:JAVA_HOME -and (Test-Path "$env:JAVA_HOME\bin\javac.exe")) { $env:JAVA_HOME } else { (Get-ChildItem (Join-Path $env:USERPROFILE '.jdks') -Directory | Sort-Object Name -Descending | Select-Object -First 1).FullName }
$env:JAVA_HOME = $jdk
$env:PATH = "$jdk\bin;$env:PATH"

function Run($exe, [string[]]$a) {
  & $exe @a
  if ($LASTEXITCODE -ne 0) { throw "$([IO.Path]::GetFileName($exe)) failed ($LASTEXITCODE)" }
}

$out = Join-Path $root 'build'
if (Test-Path $out) { Remove-Item $out -Recurse -Force }
New-Item -ItemType Directory -Force "$out\gen", "$out\classes", "$out\dex" | Out-Null

Write-Host '1/6 resources'
Run "$bt\aapt2.exe" @('compile', '--dir', "$root\res", '-o', "$out\res.zip")
Run "$bt\aapt2.exe" @('link', '-o', "$out\base.apk", '-I', $jar, '--manifest', "$root\AndroidManifest.xml",
  '--java', "$out\gen", '--min-sdk-version', '30', '--target-sdk-version', '36',
  '--version-code', "$Code", '--version-name', $Version, "$out\res.zip")

Write-Host '2/6 javac'
$srcs = @(Get-ChildItem "$root\src", "$out\gen" -Recurse -Filter *.java | ForEach-Object FullName)
Run "$jdk\bin\javac.exe" (@('-encoding', 'UTF-8', '--release', '11', '-cp', $jar, '-d', "$out\classes", '-Xlint:-options') + $srcs)

Write-Host '3/6 d8'
$classes = @(Get-ChildItem "$out\classes" -Recurse -Filter *.class | ForEach-Object FullName)
Run "$bt\d8.bat" (@('--release', '--min-api', '30', '--lib', $jar, '--output', "$out\dex") + $classes)

Write-Host '4/6 pack'
Add-Type -AssemblyName System.IO.Compression, System.IO.Compression.FileSystem
Copy-Item "$out\base.apk" "$out\unsigned.apk"
$z = [IO.Compression.ZipFile]::Open("$out\unsigned.apk", 'Update')
[void][IO.Compression.ZipFileExtensions]::CreateEntryFromFile($z, "$out\dex\classes.dex", 'classes.dex')
$z.Dispose()
Run "$bt\zipalign.exe" @('-p', '-f', '4', "$out\unsigned.apk", "$out\aligned.apk")

Write-Host '5/6 key'
$ks = Join-Path $root 'keystore'
$props = Join-Path $ks 'keystore.properties'
if (-not (Test-Path $props)) {
  New-Item -ItemType Directory -Force $ks | Out-Null
  $pw = -join ((48..57) + (65..90) + (97..122) | Get-Random -Count 24 | ForEach-Object { [char]$_ })
  Run "$jdk\bin\keytool.exe" @('-genkeypair', '-keystore', "$ks\klodik.jks", '-alias', 'klodik', '-keyalg', 'RSA', '-keysize', '2048',
    '-validity', '10000', '-storepass', $pw, '-keypass', $pw, '-dname', 'CN=Klodik')
  Set-Content $props "password=$pw" -Encoding ASCII
}
$env:KLODIK_PW = ((Get-Content $props) -replace '^password=', '')

Write-Host '6/6 sign'
$dist = Join-Path $root 'dist'
New-Item -ItemType Directory -Force $dist | Out-Null
$apk = Join-Path $dist "Klodik-$Version.apk"
Run "$bt\apksigner.bat" @('sign', '--ks', "$ks\klodik.jks", '--ks-pass', 'env:KLODIK_PW', '--ks-key-alias', 'klodik', '--out', $apk, "$out\aligned.apk")
Run "$bt\apksigner.bat" @('verify', $apk)
Remove-Item Env:KLODIK_PW
Write-Host "OK: $apk ($([math]::Round((Get-Item $apk).Length / 1KB)) KB)"
