# XAMPP MariaDB startup repair
# What it does: full backup of data dir -> move replication leftovers out (no delete, no content change) -> hint to start
# HOW TO RUN: right-click this file -> "Run with PowerShell" as ADMINISTRATOR, or
#   open an elevated PowerShell and run:
#   powershell -ExecutionPolicy Bypass -File "<full path to this file>"

$ErrorActionPreference = 'Stop'

$isAdmin = ([Security.Principal.WindowsPrincipal][Security.Principal.WindowsIdentity]::GetCurrent()).IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)
if (-not $isAdmin) {
    Write-Host "[ABORT] Not running as Administrator. Right-click -> Run as administrator." -ForegroundColor Red
    exit 1
}

$data = 'D:\xampp\mysql\data'
if (-not (Test-Path $data)) {
    Write-Host "[ABORT] Data directory not found: $data" -ForegroundColor Red
    exit 1
}

Write-Host "[1/4] Checking whether mysqld is stopped ..." -ForegroundColor Cyan
if (Get-Process mysqld -ErrorAction SilentlyContinue) {
    Write-Host "  mysqld is still running." -ForegroundColor Yellow
    Write-Host "  Stop MySQL in the XAMPP control panel first, then run this script again." -ForegroundColor Yellow
    exit 1
}
Write-Host "  OK, mysqld is not running."

$stamp = Get-Date -Format 'yyyyMMdd_HHmmss'
$backup = "D:\xampp\mysql\data_backup_$stamp"

Write-Host "[2/4] Full backup: $data" -ForegroundColor Cyan
Write-Host "      -> $backup"
robocopy $data $backup /E /NFL /NDL /NJH /NJS /R:1 /W:1 | Out-Null
if ($LASTEXITCODE -gt 7) { throw "Backup failed, robocopy exit code $LASTEXITCODE" }
Write-Host "  Backup done."

Write-Host "[3/4] Moving replication leftovers to quarantine (move only, no delete, no edit) ..." -ForegroundColor Cyan
$quarantine = Join-Path $backup 'quarantine'
New-Item -ItemType Directory -Path $quarantine -Force | Out-Null

# Only replication / crash leftovers.
# NEVER touches ibdata1, ib_logfile*, aria_log*, ib_buffer_pool, or any database folder.
$patterns = @('multi-master.info', 'master-*', 'relay-log-*', 'mysql-relay-bin-*', 'mysqld.dmp')
$moved = New-Object System.Collections.ArrayList
foreach ($p in $patterns) {
    Get-ChildItem -Path $data -Filter $p -File -ErrorAction SilentlyContinue | ForEach-Object {
        Move-Item -LiteralPath $_.FullName -Destination (Join-Path $quarantine $_.Name) -Force
        [void]$moved.Add($_.Name)
    }
}

if ($moved.Count -eq 0) {
    Write-Host "  Nothing to move (maybe already cleaned)."
} else {
    Write-Host "  Moved $($moved.Count) file(s):"
    $moved | ForEach-Object { Write-Host "    - $_" }
}

Write-Host ""
Write-Host "[4/4] Done. No table data was modified." -ForegroundColor Green
Write-Host ""
Write-Host "Next steps:"
Write-Host "  1. Open XAMPP control panel and click Start for MySQL"
Write-Host "  2. Connect Navicat to 127.0.0.1:3306 as usual; databases and tables are unchanged"
Write-Host ""
Write-Host "Restore: move the files back from" -ForegroundColor DarkGray
Write-Host "  $quarantine" -ForegroundColor DarkGray
Write-Host "to" -ForegroundColor DarkGray
Write-Host "  $data" -ForegroundColor DarkGray
Write-Host "Full backup: $backup" -ForegroundColor DarkGray
