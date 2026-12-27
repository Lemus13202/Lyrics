[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
Add-Type -AssemblyName System.Runtime.WindowsRuntime
$asTask = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object { $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' })[0]
function Await($op, $type) { $t = $asTask.MakeGenericMethod($type).Invoke($null, @($op)); $t.Wait(-1) | Out-Null; $t.Result }
[void][Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime]
[void][Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties, Windows.Media.Control, ContentType = WindowsRuntime]
[void][Windows.Storage.Streams.IRandomAccessStreamWithContentType, Windows.Storage.Streams, ContentType = WindowsRuntime]
function GetArt($props) {
  try {
    if ($props.Thumbnail -eq $null) { $script:artErr = 'player gave no cover'; return $null }
    $stream = Await ($props.Thumbnail.OpenReadAsync()) ([Windows.Storage.Streams.IRandomAccessStreamWithContentType])
    $net = [System.IO.WindowsRuntimeStreamExtensions]::AsStreamForRead($stream)
    $ms = New-Object System.IO.MemoryStream
    $net.CopyTo($ms)
    $net.Dispose()
    if ($ms.Length -le 0 -or $ms.Length -gt 4000000) { $script:artErr = 'cover empty or too big'; return $null }
    return [Convert]::ToBase64String($ms.ToArray())
  } catch {
    $script:artErr = ('' + $_.Exception.Message)
    if ($script:artErr.Length -gt 90) { $script:artErr = $script:artErr.Substring(0, 90) }
    return $null
  }
}
$artErr = ''
$artKey = ''
$artTries = 0
$mgr = Await ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])
while ($true) {
  try {
    $s = $mgr.GetCurrentSession()
    if ($s -ne $null) {
      $p = Await ($s.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
      $tl = $s.GetTimelineProperties()
      $playing = ($s.GetPlaybackInfo().PlaybackStatus.ToString() -eq 'Playing')
      $pos = $tl.Position.TotalMilliseconds
      if ($playing) { $pos += ([DateTimeOffset]::UtcNow - $tl.LastUpdatedTime).TotalMilliseconds }
      $o = @{ title = $p.Title; artist = $p.Artist; app = $s.SourceAppUserModelId; pos = [long]$pos; dur = [long]($tl.EndTime.TotalMilliseconds); playing = $playing }
      $key = "$($p.Title)|$($p.Artist)"
      if ($key -ne $artKey) {
        $artTries++
        $b64 = GetArt $p
        if ($b64) { $o['art'] = $b64; $artKey = $key; $artTries = 0 }
        else {
          $o['arterr'] = $artErr
          if ($artTries -ge 20) { $artKey = $key; $artTries = 0 }
        }
      }
      Write-Output ($o | ConvertTo-Json -Compress -Depth 3)
    } else { Write-Output '{"none":true}' }
  } catch { Write-Output '{"none":true}' }
  Start-Sleep -Milliseconds 500
}
