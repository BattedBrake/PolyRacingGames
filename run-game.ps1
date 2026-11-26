$ErrorActionPreference = 'Stop'

$portableJdk = Get-ChildItem -Path "$PSScriptRoot\.tools\jdk17" -Directory -ErrorAction SilentlyContinue |
    Select-Object -First 1

if ($portableJdk) {
    $env:JAVA_HOME = $portableJdk.FullName
} elseif (-not (Get-Command javac -ErrorAction SilentlyContinue)) {
    throw 'JDK 17 tidak ditemukan. Instal JDK 17+, atau letakkan versi portable di .tools\jdk17.'
}

Push-Location $PSScriptRoot
try {
    & "$PSScriptRoot\gradlew.bat" run @args
} finally {
    Pop-Location
}
