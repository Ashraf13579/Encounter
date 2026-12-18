# Opens this project in IntelliJ IDEA Community 2024.1 with its own system (cache) folder.
# Why: on this PC the default IntelliJ cache folder holds a broken Windows socket file (.port, dated 2026-12-14) that makes a normal start
# fail with "SocketException: Invalid argument: bind". Windows refuses to delete that file (error 1920). Your settings and JDK list are
# unchanged: only the cache folder differs. Run:  powershell -File tools\open-in-intellij.ps1
$props = Join-Path $env:TEMP "idea-encounter.properties"
Set-Content -Path $props -Encoding ASCII -Value @(
  "idea.system.path=C:/Users/Ashraf/AppData/Local/JetBrains/IdeaIC2024.1-encounter",
  "idea.log.path=C:/Users/Ashraf/AppData/Local/JetBrains/IdeaIC2024.1-encounter/log")
$env:IDEA_PROPERTIES = $props
Start-Process -FilePath "C:\Program Files\JetBrains\IntelliJ IDEA Community Edition 2024.1.4\bin\idea64.exe" -ArgumentList (Resolve-Path "$PSScriptRoot\..").Path
