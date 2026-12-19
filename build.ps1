$ErrorActionPreference='Stop'
Set-Location $PSScriptRoot
$bt="$env:ANDROID_HOME\build-tools\34.0.0"
$jar="$env:ANDROID_HOME\platforms\android-34\android.jar"
$env:Path="$env:JAVA_HOME\bin;$bt;$env:Path"
function Check-BuildStep { if($LASTEXITCODE){throw "Build failed $LASTEXITCODE"} }
New-Item -Force -ItemType Directory build/classes | Out-Null


aapt package -f -M AndroidManifest.xml -S res -I $jar -F build/raw.apk
Check-BuildStep
javac -encoding UTF-8 -source 8 -target 8 -classpath $jar -d build/classes src/Main.java src/Player.java src/Order.java src/Importer.java
Check-BuildStep
jar cf build/code.jar -C build/classes .
Check-BuildStep
d8.bat --lib $jar --min-api 26 --output build build/code.jar
Check-BuildStep
Push-Location build
aapt add raw.apk classes.dex
Check-BuildStep
Pop-Location
zipalign -f 4 build/raw.apk build/aligned.apk
Check-BuildStep
if(!(Test-Path build/test.jks)){
keytool -genkeypair -keystore build/test.jks -storepass android -keypass android -alias test -keyalg RSA -validity 3650 -dname CN=Moonwave
Check-BuildStep
}
apksigner.bat sign --ks build/test.jks --ks-pass pass:android --out HyMusic.apk build/aligned.apk
Check-BuildStep
apksigner.bat verify --verbose HyMusic.apk
Check-BuildStep
