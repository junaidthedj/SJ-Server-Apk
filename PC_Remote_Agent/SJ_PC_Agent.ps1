# ==============================================================================
#   SJ's SERVER — PC REMOTE SCRIPT AGENT (Port 7621)
#   Created by Junaid
#   Mobile App se PC ke .bat / .ps1 / .py / .cmd server scripts list aur start
#   karne ke liye halka background agent (Windows 7 / 10 / 11 Compatible).
# ==============================================================================

$agentPort     = 7621
$agentPin      = "7620"
$defaultFolder = "F:\ALKA SAREE\SJ SERVER"

netsh advfirewall firewall show rule name="SJ_PC_Agent_$agentPort" 2>&1 | Out-Null
if ($LASTEXITCODE -ne 0) {
    netsh advfirewall firewall add rule name="SJ_PC_Agent_$agentPort" dir=in action=allow protocol=TCP localport=$agentPort | Out-Null
}

function Get-Q($q, $k) {
    if ([string]::IsNullOrEmpty($q)) { return "" }
    foreach ($p in $q.TrimStart('?').Split('&')) {
        $kv = $p.Split('=', 2)
        if ($kv.Length -eq 2 -and $kv[0] -eq $k) { return [System.Uri]::UnescapeDataString($kv[1].Replace('+', ' ')) }
    }
    return ""
}
function Esc-J($s) {
    if ($null -eq $s) { return "" }
    return ([string]$s).Replace('\','\\').Replace('"','\"').Replace("`r",'').Replace("`n",' ')
}

$listener = New-Object System.Net.HttpListener
$listener.Prefixes.Add("http://+:$agentPort/")
$listener.Start()
Write-Host "SJ PC Remote Agent listening on Port $agentPort (PIN: $agentPin)..." -ForegroundColor Cyan

try {
    while ($listener.IsListening) {
        $ctx = $listener.GetContext()
        try {
            $req = $ctx.Request; $res = $ctx.Response
            $path = $req.Url.AbsolutePath; $q = $req.Url.Query
            $pin = Get-Q $q "pin"
            if ($pin -ne $agentPin) {
                $b = [System.Text.Encoding]::UTF8.GetBytes("Invalid PIN")
                $res.StatusCode = 403; $res.ContentLength64 = $b.Length; $res.OutputStream.Write($b, 0, $b.Length)
            }
            elseif ($path -eq "/api/scripts") {
                $dir = Get-Q $q "dir"
                if ([string]::IsNullOrEmpty($dir) -or !(Test-Path $dir)) { $dir = $defaultFolder }
                $items = @()
                if (Test-Path $dir) {
                    $allowed = @(".bat", ".ps1", ".py", ".cmd", ".vbs", ".exe")
                    Get-ChildItem -Path $dir -File -ErrorAction SilentlyContinue | Where-Object { $allowed -contains $_.Extension.ToLower() } | ForEach-Object {
                        $items += ('{"name":"' + (Esc-J $_.Name) + '","path":"' + (Esc-J $_.FullName) + '","ext":"' + (Esc-J $_.Extension.ToUpper()) + '"}')
                    }
                }
                $json = '{"dir":"' + (Esc-J $dir) + '","files":[' + ($items -join ',') + ']}'
                $b = [System.Text.Encoding]::UTF8.GetBytes($json)
                $res.ContentType = "application/json; charset=utf-8"; $res.StatusCode = 200
                $res.ContentLength64 = $b.Length; $res.OutputStream.Write($b, 0, $b.Length)
            }
            elseif ($path -eq "/api/run") {
                $file = Get-Q $q "file"
                $dir = Get-Q $q "dir"
                if ([string]::IsNullOrEmpty($dir)) { $dir = $defaultFolder }
                $target = if (Test-Path $file) { $file } else { Join-Path $dir $file }
                if (Test-Path $target) {
                    $ext = [System.IO.Path]::GetExtension($target).ToLower()
                    $workDir = Split-Path $target -Parent
                    if ($ext -eq ".ps1") {
                        Start-Process powershell.exe -ArgumentList "-NoProfile -ExecutionPolicy Bypass -File `"$target`"" -WorkingDirectory $workDir
                    } elseif ($ext -eq ".py") {
                        Start-Process python.exe -ArgumentList "`"$target`"" -WorkingDirectory $workDir
                    } else {
                        Start-Process cmd.exe -ArgumentList "/c `"$target`"" -WorkingDirectory $workDir
                    }
                    Write-Host "[$(Get-Date -Format 'HH:mm:ss')] Remote Started: $target" -ForegroundColor Green
                    $b = [System.Text.Encoding]::UTF8.GetBytes("Started: $(Split-Path $target -Leaf)")
                    $res.StatusCode = 200; $res.ContentLength64 = $b.Length; $res.OutputStream.Write($b, 0, $b.Length)
                } else {
                    $b = [System.Text.Encoding]::UTF8.GetBytes("File not found: $target")
                    $res.StatusCode = 404; $res.ContentLength64 = $b.Length; $res.OutputStream.Write($b, 0, $b.Length)
                }
            }
            else { $res.StatusCode = 404 }
            $res.Close()
        } catch {
            try { $ctx.Response.Abort() } catch {}
        }
    }
} finally {
    $listener.Stop()
}
