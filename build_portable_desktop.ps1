$ErrorActionPreference = "Stop"

# Arabic strings via Unicode escapes for PowerShell 5.1 compatibility
$appNameAr = [regex]::Unescape("\u0633\u0628\u062D \u0628\u062E\u0634\u0648\u0639") # سبح بخشوع
$folderNameAr = [regex]::Unescape("\u0633\u0628\u062D \u0628\u062E\u0634\u0648\u0639 - \u0646\u0633\u062E\u0629 \u0645\u062D\u0645\u0648\u0644\u0629") # سبح بخشوع - نسخة محمولة

$zipPath = "C:\Users\vcol4\AppData\Local\electron\Cache\22d56d299f4f77de1115861f5b3e62ea6619e519a26019920dab91957adb6b86\electron-v34.2.0-win32-x64.zip"
$desktopDir = [Environment]::GetFolderPath('Desktop')
$portableDir = Join-Path $desktopDir $folderNameAr
$localPortableDir = "e:\quran.master\Sabbeh_Portable"

Write-Host "1. Preparing portable directory at: $localPortableDir"
if (Test-Path $localPortableDir) {
    Remove-Item $localPortableDir -Recurse -Force
}
New-Item -ItemType Directory -Path $localPortableDir -Force | Out-Null

Write-Host "2. Extracting Electron runtime..."
Expand-Archive -Path $zipPath -DestinationPath $localPortableDir -Force

$defaultAsar = Join-Path $localPortableDir "resources\default_app.asar"
if (Test-Path $defaultAsar) {
    Remove-Item $defaultAsar -Force
}

$appResDir = Join-Path $localPortableDir "resources\app"
New-Item -ItemType Directory -Path $appResDir -Force | Out-Null

Write-Host "3. Copying application files..."
Copy-Item "e:\quran.master\desktop\main.js" -Destination $appResDir -Force
Copy-Item "e:\quran.master\desktop\preload.js" -Destination $appResDir -Force
Copy-Item "e:\quran.master\desktop\package.json" -Destination $appResDir -Force
Copy-Item "e:\quran.master\desktop\src" -Destination (Join-Path $appResDir "src") -Recurse -Force
Copy-Item "e:\quran.master\desktop\assets" -Destination (Join-Path $appResDir "assets") -Recurse -Force

$electronExe = Join-Path $localPortableDir "electron.exe"
$exeNameAr = "$appNameAr.exe"
if (Test-Path $electronExe) {
    Copy-Item -Path $electronExe -Destination (Join-Path $localPortableDir "SabbehBiKhushue.exe") -Force
    Rename-Item -Path $electronExe -NewName $exeNameAr -Force
}

Write-Host "4. Copying portable folder to Desktop: $portableDir"
if (Test-Path $portableDir) {
    Remove-Item $portableDir -Recurse -Force
}
Copy-Item $localPortableDir -Destination $portableDir -Recurse -Force

Write-Host "5. Creating direct Desktop shortcut..."
$WshShell = New-Object -ComObject WScript.Shell
$tempLnk = "e:\quran.master\Sabbeh_Shortcut.lnk"
$Shortcut = $WshShell.CreateShortcut($tempLnk)
$Shortcut.TargetPath = "e:\quran.master\Sabbeh_Portable\SabbehBiKhushue.exe"
$Shortcut.WorkingDirectory = "e:\quran.master\Sabbeh_Portable"
$Shortcut.IconLocation = "e:\quran.master\desktop\assets\icons\icon.ico"
$Shortcut.Save()

Copy-Item $tempLnk -Destination (Join-Path $desktopDir "$appNameAr.lnk") -Force
Copy-Item $tempLnk -Destination (Join-Path $desktopDir "Sabbeh_BiKhushue.lnk") -Force
Remove-Item $tempLnk -Force

Write-Host "SUCCESS! Portable app created on Desktop."

