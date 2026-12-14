# One-time database setup for Software Defect Tracker (Windows PowerShell).
# Run from the project folder:
#   powershell -ExecutionPolicy Bypass -File .\setup-database.ps1
#
# It creates the defect_tracker database and the app's MySQL user (from application-local.properties),
# creates the tables and loads the demo data. Safe to run more than once.
# You will be asked for your MySQL ROOT password once.

$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot

# 1. Find mysql.exe (on PATH, or in the default install folder)
$mysql = (Get-Command mysql -ErrorAction SilentlyContinue).Source
if (-not $mysql) {
    $mysql = Get-ChildItem 'C:\Program Files\MySQL', 'C:\Program Files (x86)\MySQL' -Recurse -Filter mysql.exe -ErrorAction SilentlyContinue |
        Where-Object { $_.DirectoryName -like '*\bin' } |
        Sort-Object FullName -Descending |
        Select-Object -First 1 -ExpandProperty FullName
}
if (-not $mysql) {
    throw "Could not find mysql.exe. Is MySQL Server installed under C:\Program Files\MySQL?"
}
Write-Host "Using $mysql"

# 2. Read the app's database user and password from application-local.properties (or .env)
$settings = @('application-local.properties', '.env') | Where-Object { Test-Path $_ } | Select-Object -First 1
if (-not $settings) {
    throw "application-local.properties not found in $PSScriptRoot. Copy application-local.properties.example to application-local.properties and set a password first."
}
$cfg = @{}
Get-Content $settings | ForEach-Object {
    if ($_ -match '^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=\s*(.*?)\s*$') { $cfg[$matches[1]] = $matches[2] }
}
$user = $cfg['DT_DB_USER']
$pw = $cfg['DT_DB_PASSWORD']
if (-not $user -or -not $pw) { throw "$settings must set DT_DB_USER and DT_DB_PASSWORD" }

# 3. Create the database and user (needs root)
$sql = "CREATE DATABASE IF NOT EXISTS defect_tracker CHARACTER SET utf8mb4; " +
       "CREATE USER IF NOT EXISTS '$user'@'localhost' IDENTIFIED BY '$pw'; " +
       "ALTER USER '$user'@'localhost' IDENTIFIED BY '$pw'; " +
       "GRANT ALL PRIVILEGES ON defect_tracker.* TO '$user'@'localhost';"
Write-Host ""
Write-Host "Enter your MySQL ROOT password (the one you chose when installing MySQL):"
& $mysql -u root -p -e $sql
if ($LASTEXITCODE -ne 0) { throw "Creating the database failed (wrong root password, or MySQL is not running?)" }

# 4. Create the tables and load the demo data, as the app user
$env:MYSQL_PWD = $pw
try {
    Get-Content src\main\resources\schema.sql -Raw | & $mysql -u $user defect_tracker
    if ($LASTEXITCODE -ne 0) { throw "Creating the tables failed" }
    Get-Content sql\sample-data.sql -Raw | & $mysql -u $user defect_tracker
    if ($LASTEXITCODE -ne 0) { throw "Loading the demo data failed" }
} finally {
    Remove-Item Env:MYSQL_PWD -ErrorAction SilentlyContinue
}

Write-Host ""
Write-Host "Done. Now run the app: in VS Code open src\main\java\com\defecttracker\App.java and press F5 (or click 'Run' above main)."
Write-Host "Then open http://localhost:8080"
