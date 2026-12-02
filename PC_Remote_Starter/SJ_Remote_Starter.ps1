# =========================================================================
#   SJ'S SERVER — LIGHTWEIGHT PC REMOTE STARTER AGENT (PORT 7621)
#   Is choti script ko PC startup me install karne ke baad aap apne Android
#   App se kabhi bhi SJ Server.ps1 ko Start / Restart / Stop kar sakte ho!
# =========================================================================
$starterPort = 7621
$remotePin   = "7620"
$targetPs1   = "F:\ALKA SAREE\SJ SERVER\SJ Server.ps1"

netsh advfirewall firewall show rule name="SJ_Remote_Starter_7621" 2>&1 | Out-Null
if ($LASTEXITCODE -ne 0) {
    netsh advfirewall firewall add rule name="SJ_Remote_Starter_7621" dir=in action=allow protocol=TCP localport=$starterPort | Out-Null
}

function Get-SJServerProcess {
    Get-WmiObject Win32_Process -Filter "Name='powershell.exe'" | Where-Object { $_.CommandLine -like "*SJ Server.ps1*" }
}

$listener = New-Object System.Net.HttpListener
$listener.Prefixes.Add("http://+:$starterPort/")
$listener.Start()

try {
    while ($listener.IsListening) {
        $ctx = $listener.GetContext()
        try {
            $req = $ctx.Request; $res = $ctx.Response
            $path = $req.Url.AbsolutePath.Trim('/').ToLower()
            $pin = ""
            if ($req.Url.Query) {
                foreach ($pair in $req.Url.Query.TrimStart('?').Split('&')) {
                    $kv = $pair.Split('=', 2)
                    if ($kv.Length -eq 2 -and $kv[0] -eq "pin") { $pin = $kv[1] }
                }
            }

            if ($pin -ne $remotePin) {
                $res.StatusCode = 403
                $msg = "Invalid PIN"
            } elseif ($path -eq "start") {
                $running = Get-SJServerProcess
                if ($running) {
                    $msg = "SJ Server.ps1 is already running!"
                } elseif (Test-Path $targetPs1) {
                    Start-Process powershell.exe -ArgumentList "-NoProfile -ExecutionPolicy Bypass -File `"$targetPs1`"" -WindowStyle Minimized
                    $msg = "SJ Server.ps1 Started on PC!"
                } else {
                    $res.StatusCode = 404
                    $msg = "File not found: $targetPs1"
                }
            } elseif ($path -eq "restart") {
                Get-SJServerProcess | ForEach-Object { Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue }
                Start-Sleep -Milliseconds 600
                if (Test-Path $targetPs1) {
                    Start-Process powershell.exe -ArgumentList "-NoProfile -ExecutionPolicy Bypass -File `"$targetPs1`"" -WindowStyle Minimized
                    $msg = "SJ Server.ps1 Restarted on PC!"
                } else {
                    $res.StatusCode = 404
                    $msg = "File not found: $targetPs1"
                }
            } elseif ($path -eq "status") {
                $running = Get-SJServerProcess
                $msg = if ($running) { "SJ Server.ps1 is RUNNING" } else { "SJ Server.ps1 is STOPPED" }
            } else {
                $msg = "SJ Remote Starter Online (Port $starterPort)"
            }

            $bytes = [System.Text.Encoding]::UTF8.GetBytes($msg)
            $res.ContentType = "text/plain; charset=utf-8"
            $res.ContentLength64 = $bytes.Length
            $res.OutputStream.Write($bytes, 0, $bytes.Length)
            $res.Close()
        } catch { try { $ctx.Response.Abort() } catch {} }
    }
} finally {
    $listener.Stop()
}
