# ==========================================================
#   SJ SERVER REMOTE PC SCRIPT LAUNCHER AGENT (Port 7621)
#   Run once on PC (or add to Windows Startup) so your phone
#   can list & start any .bat, .ps1, .py, .cmd file remotely!
# ==========================================================
$agentPort   = 7621
$agentPin    = "7620"
$scriptDirs  = @(
    "F:\ALKA SAREE\SJ SERVER",
    "C:\Users\$env:USERNAME\Desktop"
)

netsh advfirewall firewall show rule name="SJ_Remote_Agent_$agentPort" 2>&1 | Out-Null
if ($LASTEXITCODE -ne 0) {
    netsh advfirewall firewall add rule name="SJ_Remote_Agent_$agentPort" dir=in action=allow protocol=TCP localport=$agentPort | Out-Null
}

function Get-QParam($q, $k) {
    if ([string]::IsNullOrEmpty($q)) { return "" }
    foreach ($p in $q.TrimStart('?').Split('&')) {
        $kv = $p.Split('=', 2)
        if ($kv.Length -eq 2 -and $kv[0] -eq $k) { return [System.Uri]::UnescapeDataString($kv[1].Replace('+',' ')) }
    }
    return ""
}

$listener = New-Object System.Net.HttpListener
$listener.Prefixes.Add("http://+:$agentPort/")
$listener.Start()
Write-Host "SJ Remote PC Script Agent running on Port $agentPort (PIN: $agentPin)..." -ForegroundColor Green

try {
    while ($listener.IsListening) {
        $ctx = $listener.GetContext()
        try {
            $req = $ctx.Request; $res = $ctx.Response
            $path = $req.Url.AbsolutePath; $q = $req.Url.Query
            $pin = Get-QParam $q "pin"

            if ($pin -ne $agentPin) {
                $res.StatusCode = 403
            }
            elseif ($path -eq "/api/scripts") {
                $found = @()
                foreach ($d in $scriptDirs) {
                    if (Test-Path $d) {
                        Get-ChildItem $d -File | Where-Object { $_.Extension -match '\.(bat|ps1|py|cmd)$' } | ForEach-Object {
                            if ($found -notcontains $_.Name) { $found += $_.Name }
                        }
                    }
                }
                $items = ($found | ForEach-Object { '"' + $_.Replace('\','\\').Replace('"','\"') + '"' }) -join ','
                $json = '{"scripts":[' + $items + ']}'
                $b = [System.Text.Encoding]::UTF8.GetBytes($json)
                $res.ContentType = "application/json; charset=utf-8"
                $res.ContentLength64 = $b.Length
                $res.OutputStream.Write($b, 0, $b.Length)
            }
            elseif ($path -eq "/api/run") {
                $fn = Get-QParam $q "file"
                $targetPath = $null
                if (Test-Path $fn) { $targetPath = $fn }
                else {
                    foreach ($d in $scriptDirs) {
                        $cand = Join-Path $d $fn
                        if (Test-Path $cand) { $targetPath = $cand; break }
                    }
                }
                if ($null -ne $targetPath) {
                    $ext = [System.IO.Path]::GetExtension($targetPath).ToLower()
                    $workDir = Split-Path $targetPath -Parent
                    if ($ext -eq ".ps1") {
                        Start-Process powershell.exe -ArgumentList "-NoProfile -ExecutionPolicy Bypass -File `"$targetPath`"" -WorkingDirectory $workDir
                    } elseif ($ext -eq ".py") {
                        Start-Process python.exe -ArgumentList "`"$targetPath`"" -WorkingDirectory $workDir
                    } else {
                        Start-Process cmd.exe -ArgumentList "/c `"$targetPath`"" -WorkingDirectory $workDir
                    }
                    $b = [System.Text.Encoding]::UTF8.GetBytes("Launched: $targetPath")
                    $res.StatusCode = 200; $res.ContentLength64 = $b.Length; $res.OutputStream.Write($b, 0, $b.Length)
                    Write-Host "[$(Get-Date -Format 'HH:mm:ss')] Remotely Launched: $targetPath" -ForegroundColor Cyan
                } else {
                    $res.StatusCode = 404
                }
            } else { $res.StatusCode = 404 }
            $res.Close()
        } catch { try { $ctx.Response.Abort() } catch {} }
    }
} finally { $listener.Stop() }
