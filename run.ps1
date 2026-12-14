# Builds and starts Software Defect Tracker without Maven or an IDE (Windows PowerShell).
# Needs only JDK 17+. Run from any folder:
#   powershell -ExecutionPolicy Bypass -File "D:\defect-tracker\defect-tracker\run.ps1"
# Stop the app with Ctrl+C.

$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot

if (-not (Get-Command javac -ErrorAction SilentlyContinue)) {
    throw "javac not found. Install JDK 17+ and open a new terminal."
}

# 1. MySQL JDBC driver: downloaded once from Maven Central into target\lib (git-ignored)
$version = '8.4.0'
$lib = Join-Path $PSScriptRoot 'target\lib'
$driver = Join-Path $lib "mysql-connector-j-$version.jar"
if (-not (Test-Path $driver)) {
    New-Item -ItemType Directory -Force -Path $lib | Out-Null
    Write-Host "Downloading MySQL driver $version ..."
    [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
    Invoke-WebRequest -UseBasicParsing -OutFile $driver `
        -Uri "https://repo1.maven.org/maven2/com/mysql/mysql-connector-j/$version/mysql-connector-j-$version.jar"
}

# 2. Compile
$classes = Join-Path $PSScriptRoot 'target\run-classes'
if (Test-Path $classes) { Remove-Item -Recurse -Force $classes }
New-Item -ItemType Directory -Force -Path $classes | Out-Null
$sources = Get-ChildItem -Recurse -Filter *.java 'src\main\java' | ForEach-Object { $_.FullName }
Write-Host "Compiling ..."
& javac --release 17 -encoding UTF-8 -d $classes @sources
if ($LASTEXITCODE -ne 0) { throw "Compilation failed" }

# 3. Run (src\main\resources supplies schema.sql and the web pages)
$cp = "$classes;$PSScriptRoot\src\main\resources;$driver"
& java -cp $cp com.defecttracker.App
