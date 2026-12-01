<# Полная генерация семи ретро-тем. Нужны PowerShell 7, Python с numpy 2.3.5 и закреплённый FFmpeg. #>
param([string]$Python = 'python')
$ErrorActionPreference = 'Stop'
$report = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '../app/build/reports/audio'))
New-Item -ItemType Directory -Force $report | Out-Null
& $Python (Join-Path $PSScriptRoot 'music/render_playlist.py')
if ($LASTEXITCODE -ne 0) { throw 'Не удалось создать плейлист' }
