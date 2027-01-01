param([Parameter(Mandatory)][string[]]$Terms)
$root = (Get-Location).Path
$files = Get-ChildItem -Path "app" -Recurse -File |
    Where-Object {
        $rel = $_.FullName.Substring($root.Length + 1)
        $rel -notmatch '^app\\build\\|(repomix-output|project)\.xml$' -and
        $_.Extension -in '.kt', '.java', '.xml', '.kts', '.pro' -and
        @($Terms | Where-Object { $rel -like "*$_*" }).Count -gt 0
    } | Sort-Object FullName

if ($files.Count -eq 0) { Write-Warning "No matching files found."; exit }

$out = [System.Text.StringBuilder]::new()
foreach ($f in $files) {
    $rel = $f.FullName.Substring($root.Length + 1)
    $text = Get-Content $f.FullName -Raw -Encoding UTF8
    if ($null -eq $text) { $text = "" }
    $text = $text -replace 'AIza[0-9A-Za-z_\-]{30,}', '[REDACTED_API_KEY]'
    [void]$out.AppendLine("===== BEGIN FILE: $rel =====")
    [void]$out.AppendLine($text)
    [void]$out.AppendLine("===== END FILE: $rel =====")
    [void]$out.AppendLine("")
}

$out.ToString() | Set-Content -Path "FOCUS_BUNDLE.md" -Encoding UTF8
$kb = [math]::Round((Get-Item "FOCUS_BUNDLE.md").Length / 1KB, 1)
Write-Host "Packed $($files.Count) files -> FOCUS_BUNDLE.md ($kb KB)"
$files | ForEach-Object { Write-Host "  - $($_.FullName.Substring($root.Length + 1))" }
