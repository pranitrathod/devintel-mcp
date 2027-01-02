# Run from PowerShell with a full JDK 21. The saved build is independent of target/.
[CmdletBinding()]
param([switch]$Build, [switch]$CheckOnly)
$ErrorActionPreference = 'Stop'
$folder = Join-Path $PSScriptRoot '.runtime'
$jar = Join-Path $folder 'devintel.jar'
$checksum = "$jar.sha256"

function Test-DevIntelPort([int]$Port) {
    $client = [Net.Sockets.TcpClient]::new()
    try {
        return ($client.ConnectAsync('127.0.0.1', $Port).Wait(2000) -and $client.Connected)
    } catch { return $false }
    finally { $client.Dispose() }
}

Push-Location $PSScriptRoot
$oldIndexPassword = $env:DEVINTEL_PASSWORD
$oldReaderPassword = $env:TARGET_PASSWORD
$oldCode = $env:DEVINTEL_REGISTRATION_CODE
$oldJavaHome = $env:JAVA_HOME
try {
    $compiler = (Get-Command javac -CommandType Application -ErrorAction Stop).Source
    $version = & $compiler -version
    if ($version -notmatch '^javac 21(\.|$)') { throw 'Select a full JDK 21 on PATH.' }
    $env:JAVA_HOME = Split-Path (Split-Path $compiler)
    $java = Join-Path (Split-Path $compiler) 'java'
    if ($Build) {
        & mvn clean package
        if ($LASTEXITCODE -ne 0) { throw 'Build failed. The previous saved JAR is unchanged.' }
        New-Item -ItemType Directory -Path $folder -Force | Out-Null
        Copy-Item 'target/devintel-1.0.0.jar' $jar -Force
        (Get-FileHash $jar -Algorithm SHA256).Hash | Set-Content $checksum -Encoding ASCII
        Write-Host "Saved $jar"
    }
    if (!(Test-Path $jar) -or !(Test-Path $checksum)) {
        throw 'Saved build missing. Run .\Start-DevIntel.ps1 -Build once with Maven available.'
    }
    if ((Get-FileHash $jar -Algorithm SHA256).Hash -ne (Get-Content $checksum -Raw).Trim()) {
        throw 'The saved JAR changed. Restore the saved build or rebuild from trusted source.'
    }
    if (!(Test-DevIntelPort 5432)) { throw 'PostgreSQL is unreachable on 127.0.0.1 port 5432. Check Get-Service *postgres*.' }
    $port = if ($env:SERVER_PORT) { [int]$env:SERVER_PORT } else { 8080 }
    if (Test-DevIntelPort $port) { throw "Port $port is busy. Check for an existing DevIntel window." }
    $model = if ($env:CHAT_MODEL) { $env:CHAT_MODEL } else { 'qwen2.5-coder:3b' }
    try {
        $installed = (Invoke-RestMethod 'http://127.0.0.1:11434/api/tags' -TimeoutSec 5).models.name
    } catch { throw 'Start the Ollama desktop app or run ollama serve in another terminal.' }
    $models = @($model)
    if ($env:EMBEDDINGS -eq 'true') { $models += 'all-minilm' }
    foreach ($name in $models) {
        if ($installed -notcontains $name -and $installed -notcontains "${name}:latest") {
            throw "Model missing. Check OLLAMA_MODELS or run ollama pull $name"
        }
    }
    Write-Host "JDK 21, saved JAR, PostgreSQL port and Ollama model checks passed. Database access is checked at runtime."
    if ($CheckOnly) { return }
    if (!$env:DEVINTEL_PASSWORD) {
        $env:DEVINTEL_PASSWORD = [Net.NetworkCredential]::new('',(Read-Host 'devintel_app password' -AsSecureString)).Password
    }
    if (!$env:TARGET_PASSWORD) {
        $reader = if ($env:TARGET_USER) { $env:TARGET_USER } else { 'asset_reader' }
        $env:TARGET_PASSWORD = [Net.NetworkCredential]::new('',(Read-Host "$reader password" -AsSecureString)).Password
    }
    # Grant account creation only to people with access to this console or a shared code.
    if (!$oldCode) {
        $env:DEVINTEL_REGISTRATION_CODE = [Guid]::NewGuid().ToString('N').Substring(0, 16)
        Write-Host "New account code (valid until restart): $env:DEVINTEL_REGISTRATION_CODE"
    }
    Write-Host "Open http://localhost:$port after startup. Press Ctrl+C to stop."
    & $java -jar $jar
    if ($LASTEXITCODE -ne 0) { throw 'DevIntel stopped. Check the startup log above.' }
} finally {
    $env:DEVINTEL_PASSWORD = $oldIndexPassword
    $env:TARGET_PASSWORD = $oldReaderPassword
    $env:DEVINTEL_REGISTRATION_CODE = $oldCode
    $env:JAVA_HOME = $oldJavaHome
    Pop-Location
}
