param([switch]$Release)
$ErrorActionPreference='Stop'
Set-Location $PSScriptRoot
$env:Path="$env:JAVA_HOME\bin;$env:ANDROID_HOME\build-tools\34.0.0;$env:Path"
$g=(Get-Command gradle.bat -ErrorAction SilentlyContinue).Source
if(!$g){$g=(Get-ChildItem "$HOME\.gradle\wrapper\dists\gradle-8.9-bin" -Recurse -Filter gradle.bat | Select-Object -First 1).FullName}
if(!$g){throw 'Gradle 8.9 required'}
New-Item -Force -ItemType Directory build | Out-Null
if($Release){
 & $g assembleRelease -x lintVitalRelease --console=plain
 if($LASTEXITCODE){throw 'Release build failed'}
 $dir="$env:LOCALAPPDATA\HyMusic\Signing"
 $env:HY_SIGN=[Net.NetworkCredential]::new('',(Import-Clixml "$dir\pass.xml")).Password
 try {
  apksigner.bat sign --ks "$dir\release.p12" --ks-pass env:HY_SIGN --out HyMusic-0.14.apk build/outputs/apk/release/HyMusic-release-unsigned.apk
  if($LASTEXITCODE){throw 'Signing failed'}
 }finally{$env:HY_SIGN=$null}
 apksigner.bat verify --print-certs HyMusic-0.14.apk
 if($LASTEXITCODE){throw 'Verify failed'}
}else{
 & $g assembleDebug --console=plain
 if($LASTEXITCODE){throw 'Debug build failed'}
}
