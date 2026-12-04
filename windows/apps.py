import base64
import json
import os
import subprocess
from pathlib import Path


def _powershell_script():
    return r"""
$ErrorActionPreference = "SilentlyContinue"
[Console]::OutputEncoding = [Text.Encoding]::UTF8
Add-Type -AssemblyName System.Drawing
Add-Type @"
using System;
using System.Runtime.InteropServices;
public static class IconExtractor {
    [DllImport("user32.dll", CharSet = CharSet.Unicode)]
    public static extern uint PrivateExtractIcons(
        string lpszFile, int nIconIndex, int cxIcon, int cyIcon,
        IntPtr[] phicon, uint[] piconid, uint nIcons, uint flags);
    [DllImport("user32.dll")]
    public static extern bool DestroyIcon(IntPtr hIcon);
}
"@
$cache = $env:ISLAND_ICON_CACHE
New-Item -ItemType Directory -Force -Path $cache | Out-Null
$roots = @(
  (Join-Path $env:APPDATA "Microsoft\Windows\Start Menu\Programs"),
  (Join-Path $env:ProgramData "Microsoft\Windows\Start Menu\Programs"),
  [Environment]::GetFolderPath("Desktop"),
  [Environment]::GetFolderPath("CommonDesktopDirectory")
)
$shell = New-Object -ComObject WScript.Shell
$seen = @{}
$seenNames = @{}
$result = @()

foreach ($root in $roots) {
  if ([string]::IsNullOrWhiteSpace($root) -or -not (Test-Path -LiteralPath $root)) { continue }
  Get-ChildItem -LiteralPath $root -Filter *.lnk -File -Recurse |
    Sort-Object Name |
    ForEach-Object {
      if ($result.Count -ge 200) { return }
      $shortcut = $shell.CreateShortcut($_.FullName)
      $target = $shortcut.TargetPath
      if ([string]::IsNullOrWhiteSpace($target) -or -not (Test-Path -LiteralPath $target)) { return }
      if ([IO.Path]::GetExtension($target) -notmatch "^\.exe$") { return }

      $name = [IO.Path]::GetFileNameWithoutExtension($_.Name)
      if ($name -match "(?i)uninstall|setup|update|helper|crash|readme|manual|documentation|repair|remove") { return }
      if ($target -match "(?i)unins|uninstall|setup|update|crash|helper") { return }

      $key = $target.ToLowerInvariant()
      if ($seen.ContainsKey($key)) { return }
      $seen[$key] = $true
      $seenNames[$name.ToLowerInvariant()] = $true

      $iconLocation = $shortcut.IconLocation
      if ([string]::IsNullOrWhiteSpace($iconLocation)) { $iconLocation = $target }
      $parts = $iconLocation.Split(",")
      $iconPath = $parts[0].Trim('"')
      $iconIndex = 0
      if ($parts.Length -gt 1) { [int]::TryParse($parts[1].Trim(), [ref]$iconIndex) | Out-Null }
      if ([string]::IsNullOrWhiteSpace($iconPath) -or -not (Test-Path -LiteralPath $iconPath)) { $iconPath = $target; $iconIndex = 0 }

      $bytes = [Text.Encoding]::UTF8.GetBytes($target)
      $hash = [Convert]::ToBase64String($bytes).TrimEnd("=").Replace("/", "_").Replace("+", "-")
      $iconFile = Join-Path $cache ($hash + "-128.png")
      if (-not (Test-Path -LiteralPath $iconFile)) {
        try {
          $hIcons = New-Object IntPtr[] 1
          $ids = New-Object uint32[] 1
          $count = [IconExtractor]::PrivateExtractIcons($iconPath, $iconIndex, 128, 128, $hIcons, $ids, 1, 0)
          if ($count -gt 0 -and $hIcons[0] -ne [IntPtr]::Zero) {
            $icon = [Drawing.Icon]::FromHandle($hIcons[0])
            $bitmap = $icon.ToBitmap()
            $bitmap.Save($iconFile, [Drawing.Imaging.ImageFormat]::Png)
            $bitmap.Dispose()
            $icon.Dispose()
            [IconExtractor]::DestroyIcon($hIcons[0]) | Out-Null
          } else {
            $icon = [Drawing.Icon]::ExtractAssociatedIcon($iconPath)
            if ($icon) {
              $bitmap = $icon.ToBitmap()
              $bitmap.Save($iconFile, [Drawing.Imaging.ImageFormat]::Png)
              $bitmap.Dispose()
              $icon.Dispose()
            }
          }
        } catch {}
      }

      $result += [PSCustomObject]@{
        name = $name
        command = $target
        arguments = [string]$shortcut.Arguments
        icon = if (Test-Path -LiteralPath $iconFile) { $iconFile } else { "" }
      }
    }
}
Get-StartApps | Sort-Object Name | ForEach-Object {
  if ($result.Count -ge 400) { return }
  $appName = [string]$_.Name
  $appId = [string]$_.AppID
  if ([string]::IsNullOrWhiteSpace($appName) -or [string]::IsNullOrWhiteSpace($appId)) { return }
  if ($appName -match "(?i)uninstall|setup|readme|manual|documentation|help|support") { return }
  if ($seenNames.ContainsKey($appName.ToLowerInvariant())) { return }
  $cmd = if ($appId -match "^[a-zA-Z]+://") { $appId } elseif ($appId -match "!") { "shell:AppsFolder\$appId" } else { $appId }
  $seenNames[$appName.ToLowerInvariant()] = $true
  $result += [PSCustomObject]@{
    name = $appName
    command = $cmd
    arguments = ""
    icon = ""
  }
}
foreach ($regRoot in @("HKLM:\SOFTWARE\Microsoft\Windows\CurrentVersion\App Paths", "HKCU:\SOFTWARE\Microsoft\Windows\CurrentVersion\App Paths")) {
  if (-not (Test-Path $regRoot)) { continue }
  Get-ChildItem $regRoot -ErrorAction SilentlyContinue | ForEach-Object {
    if ($result.Count -ge 400) { return }
    $exe = (Get-ItemProperty $_.PSPath -ErrorAction SilentlyContinue)."(default)"
    if ([string]::IsNullOrWhiteSpace($exe)) { return }
    $exe = $exe.Trim('"')
    if (-not (Test-Path -LiteralPath $exe)) { return }
    $key = $exe.ToLowerInvariant()
    if ($seen.ContainsKey($key)) { return }
    $appName = [IO.Path]::GetFileNameWithoutExtension($_.PSChildName)
    if ([string]::IsNullOrWhiteSpace($appName) -or $seenNames.ContainsKey($appName.ToLowerInvariant())) { return }
    if ($appName -match "(?i)uninstall|setup|update|helper|crash") { return }
    $seen[$key] = $true
    $seenNames[$appName.ToLowerInvariant()] = $true
    $result += [PSCustomObject]@{
      name = $appName
      command = $exe
      arguments = ""
      icon = ""
    }
  }
}
$localProgs = Join-Path $env:LOCALAPPDATA "Programs"
if (Test-Path -LiteralPath $localProgs) {
  Get-ChildItem -LiteralPath $localProgs -Filter *.exe -File -Recurse -Depth 2 -ErrorAction SilentlyContinue | ForEach-Object {
    if ($result.Count -ge 400) { return }
    $exe = $_.FullName
    $key = $exe.ToLowerInvariant()
    if ($seen.ContainsKey($key)) { return }
    $appName = [IO.Path]::GetFileNameWithoutExtension($_.Name)
    if ($appName -match "(?i)uninstall|setup|update|helper|crash|elevate|squirrel") { return }
    if ($seenNames.ContainsKey($appName.ToLowerInvariant())) { return }
    $seen[$key] = $true
    $seenNames[$appName.ToLowerInvariant()] = $true
    $result += [PSCustomObject]@{
      name = $appName
      command = $exe
      arguments = ""
      icon = ""
    }
  }
}
if ($result.Count -eq 0) { "[]" } else { $result | ConvertTo-Json -Compress }
""".strip()


def discover_apps():
    if os.name != "nt":
        return []

    cache = Path(os.environ.get("LOCALAPPDATA", Path.home())) /         "Rafa Stuff Rooms" / "Island" / "app-icons"
    cache.mkdir(parents=True, exist_ok=True)

    encoded = base64.b64encode(
        _powershell_script().encode("utf-16-le")
    ).decode("ascii")
    env = os.environ.copy()
    env["ISLAND_ICON_CACHE"] = str(cache)

    try:
        result = subprocess.run(
            [
                "powershell.exe",
                "-NoProfile",
                "-NonInteractive",
                "-ExecutionPolicy",
                "Bypass",
                "-EncodedCommand",
                encoded,
            ],
            capture_output=True,
            text=True,
            encoding="utf-8",
            errors="replace",
            timeout=15,
            env=env,
            creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0),
        )
        raw = result.stdout.strip()
        data = json.loads(raw or "[]")
    except (OSError, ValueError, subprocess.TimeoutExpired):
        return []

    if isinstance(data, dict):
        data = [data]

    apps = []
    seen = set()
    for item in data:
        command = str(item.get("command", "")).strip()
        if not command or command.lower() in seen:
            continue
        seen.add(command.lower())
        icon = str(item.get("icon", "")).strip()
        apps.append({
            "name": str(item.get("name", "Aplicativo")).strip() or "Aplicativo",
            "command": command,
            "arguments": str(item.get("arguments", "")),
            "icon": Path(icon).as_uri() if icon else "",
        })
    return apps[:400]
