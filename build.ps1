param([switch]$Release)
$ErrorActionPreference='Stop'
Set-Location $PSScriptRoot
$env:Path="$env:JAVA_HOME\bin;$env:ANDROID_HOME\build-tools\34.0.0;$env:Path"
$g=(Get-Command gradle.bat -ErrorAction SilentlyContinue).Source
if(!$g){$g=(Get-ChildItem "$HOME\.gradle\wrapper\dists\gradle-8.9-bin" -Recurse -Filter gradle.bat | Select-Object -First 1).FullName}
if(!$g){throw 'Gradle 8.9 required'}
$engine='build/yt-dlp'
New-Item -Force -ItemType Directory build/engine/raw | Out-Null
if(!(Test-Path $engine)){
 Invoke-WebRequest 'https://github.com/yt-dlp/yt-dlp/releases/download/2026.12.12/yt-dlp' -OutFile $engine
}
if((Get-FileHash $engine).Hash -ne '64dc23fcd1838b1c085d20b4e60c63add7d8847f93348f58f28dc91ddf9a07cf'){throw 'Engine hash mismatch'}
Copy-Item $engine build/engine/raw/ytdlp -Force
if($Release){
 & $g assembleRelease -x lintVitalRelease --console=plain
 if($LASTEXITCODE){throw 'Release build failed'}
 $dir="$env:LOCALAPPDATA\HyMusic\Signing"
 $env:HY_SIGN=[Net.NetworkCredential]::new('',(Import-Clixml "$dir\pass.xml")).Password
 try {
  apksigner.bat sign --ks "$dir\release.p12" --ks-pass env:HY_SIGN --out HyMusic-0.11.apk build/outputs/apk/release/HyMusic-release-unsigned.apk
  if($LASTEXITCODE){throw 'Signing failed'}
 }finally{$env:HY_SIGN=$null}
 apksigner.bat verify --print-certs HyMusic-0.11.apk
 if($LASTEXITCODE){throw 'Verify failed'}
}else{
 & $g assembleDebug --console=plain
 if($LASTEXITCODE){throw 'Debug build failed'}
}
