<#
.SYNOPSIS
  Builds the offline toolchain for the Claude web sandbox as upload-ready zip parts (each <= 30 MB).
.DESCRIPTION
  Run on your Windows PC (internet needed, about 10-20 minutes). Steps:
   1. clean Gradle home -> real build (tests, lint, debug + release) so ONLY this project's dependencies get cached
   2. fetch the Linux variants of Windows-only artifacts (AGP's aapt2) into the same cache
   3. Android SDK: platform from your local SDK + LINUX build-tools downloaded from Google
   4. stage only what the sandbox needs (no transforms, no daemon, no Gradle zip, no sources) and pack it
  Output: <WorkDir>\parts\toolchain-01.zip, toolchain-02.zip, ...  Upload ALL of them to the new chat with the repo zip.
  Re-run it after every "dependency wave" (docs/WORKFLOW-CLAUDE-WEB.md section 5). Every run starts by deleting the old work folder, old parts and leftover Gradle/java processes of earlier runs.
.PARAMETER RepoPath   repo folder (default: the repo this script lives in)
.PARAMETER WorkDir    scratch + output folder, default %USERPROFILE%\ytdlp-toolchain (keep it OUTSIDE the repo)
.PARAMETER BuildTools build-tools revision to ship, default 37.0.0
.PARAMETER PartMB     max part size, default 28 (limit is 30)
.PARAMETER Keep       do NOT wipe the Gradle download cache and downloads from the previous run (faster re-run). Default: everything old is deleted first
.PARAMETER ExtraTasks  extra Gradle tasks to run so their dependencies get cached (a dependency wave names them, e.g. -ExtraTasks spotlessCheck,detekt)
.PARAMETER WithLint, WithRelease   also cache lint / R8+release dependencies (large; off by default, the sandbox only compiles and runs unit tests)
.PARAMETER FullBuildTools   keep the whole Linux build-tools (default drops renderscript and linkers; AGP needs dexdump and split-select)
#>
param(
  [string]$RepoPath = "",
  [string]$WorkDir = (Join-Path $env:USERPROFILE "ytdlp-toolchain"),
  [string]$BuildTools = "37.0.0",
  [int]$PartMB = 28,
  [switch]$Keep,
  [switch]$WithLint,
  [switch]$WithRelease,
  [switch]$FullBuildTools,
  [string[]]$ExtraTasks = @()
)
$ErrorActionPreference = "Stop"
# "powershell -File" passes "-ExtraTasks a,b" as one string, so split it here
$ExtraTasks = @($ExtraTasks | ForEach-Object { $_ -split ',' } | Where-Object { $_ })
$ProgressPreference = "SilentlyContinue"
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem

function Step([string]$m) { Write-Host ""; Write-Host "== $m" -ForegroundColor Cyan }
function Warn([string]$m) { Write-Host "WARNING: $m" -ForegroundColor Yellow }
function MB([long]$b) { return [math]::Round($b / 1MB, 1) }

# ---------- 0. preflight ----------
Step "Preflight"
if (-not $RepoPath) {
  $cand = Join-Path $PSScriptRoot "..\.."
  if (Test-Path (Join-Path $cand "gradlew.bat")) { $RepoPath = $cand }
}
if (-not $RepoPath) { $RepoPath = Read-Host "Path of the repo folder (the one containing gradlew.bat)" }
$RepoPath = (Resolve-Path $RepoPath).Path
if (-not (Test-Path (Join-Path $RepoPath "gradlew.bat"))) { throw "gradlew.bat not found in $RepoPath" }

$toml = Get-Content (Join-Path $RepoPath "gradle\libs.versions.toml") -Raw
$m = [regex]::Match($toml, '(?m)^\s*compileSdk\s*=\s*"(\d+)"')
if (-not $m.Success) { throw "compileSdk not found in gradle\libs.versions.toml" }
$compileSdk = $m.Groups[1].Value

$sdk = $null
$lp = Join-Path $RepoPath "local.properties"
if (Test-Path $lp) {
  $line = Select-String -Path $lp -Pattern '^\s*sdk\.dir\s*=\s*(.+)$' | Select-Object -First 1
  if ($line) { $sdk = $line.Matches[0].Groups[1].Value.Trim().Replace('\:', ':').Replace('\\', '\') }
}
foreach ($c in @($env:ANDROID_HOME, $env:ANDROID_SDK_ROOT, (Join-Path $env:LOCALAPPDATA "Android\Sdk"))) {
  if (-not $sdk -and $c -and (Test-Path $c)) { $sdk = $c }
}
if (-not $sdk -or -not (Test-Path $sdk)) { throw "Android SDK not found (local.properties sdk.dir / ANDROID_HOME)" }
$platSrc = $null
foreach ($n in @("android-$compileSdk", "android-$compileSdk.0")) {
  if (-not $platSrc -and (Test-Path (Join-Path $sdk "platforms\$n"))) { $platSrc = Join-Path $sdk "platforms\$n" }
}
if (-not $platSrc) { throw "SDK platform $compileSdk not installed in $sdk (install it with the SDK Manager)" }
$btSrc = Join-Path $sdk "build-tools\$BuildTools"
if (-not (Test-Path (Join-Path $btSrc "package.xml"))) { throw "build-tools $BuildTools not installed locally in $sdk (needed for its package.xml)" }
if (-not $env:JAVA_HOME -and -not (Get-Command java -ErrorAction SilentlyContinue)) { throw "No JDK found: set JAVA_HOME" }
Write-Host "repo: $RepoPath"
Write-Host "sdk:  $sdk  (platform $compileSdk, build-tools $BuildTools)"
Write-Host "work: $WorkDir"

$gradleHome = Join-Path $WorkDir "gradle-home"
$stage = Join-Path $WorkDir "stage"
$partsDir = Join-Path $WorkDir "parts"
$dlDir = Join-Path $WorkDir "dl"
$extrasDir = Join-Path $WorkDir "extras"

# ---------- 0b. cleanup of everything left by earlier (good or failed) runs ----------
Step "Cleanup of old runs"
try { & (Join-Path $RepoPath "gradlew.bat") "--stop" | Out-Null } catch { }
$global:LASTEXITCODE = 0
try {
  Get-CimInstance Win32_Process -Filter "Name = 'java.exe'" -ErrorAction Stop |
    Where-Object { $_.CommandLine -and $_.CommandLine -like "*ytdlp-toolchain*" -and $_.ProcessId -ne $PID } |
    ForEach-Object { Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue; Write-Host "stopped leftover java process $($_.ProcessId)" }
} catch { }
function Remove-Tree([string]$path) {
  if (-not (Test-Path $path)) { return }
  try { Remove-Item -Recurse -Force $path -ErrorAction Stop } catch { cmd /c rmdir /s /q "`"$path`"" 2>$null }
  if (Test-Path $path) { throw "Could not delete $path. Close programs using it (Explorer window, antivirus scan) and re-run." }
}
if ($Keep) {
  foreach ($d in @($stage, $partsDir, $extrasDir, (Join-Path $dlDir "bt-extract"))) { Remove-Tree $d }
  Write-Host "kept the Gradle download cache and downloads; removed old stage, parts and extras"
} else {
  Remove-Tree $WorkDir
  Write-Host "removed the whole old work folder: $WorkDir"
}
foreach ($d in @($gradleHome, $dlDir)) { New-Item -ItemType Directory -Force $d | Out-Null }

# ---------- 1. real build with a clean Gradle home ----------
Step "Gradle build (downloads Gradle + every dependency into a clean cache)"
$env:GRADLE_USER_HOME = $gradleHome
$tasks = @("testDebugUnitTest")
if ($WithLint) { $tasks += "lintDebug" }
if ($WithRelease) { $tasks += "assembleRelease" }
if ($ExtraTasks.Count -gt 0) { $tasks += $ExtraTasks }
Write-Host ("tasks: " + ($tasks -join " "))
Push-Location $RepoPath
try {
  & .\gradlew.bat @tasks "--continue" "--no-daemon" "--console=plain"
  $gradleExit = $LASTEXITCODE
} finally { Pop-Location }
if ($gradleExit -ne 0) { Warn "Gradle exited with $gradleExit. The dependency cache may still be complete (tests failing does not matter here). Read the output above." }
$files21 = Join-Path $gradleHome "caches\modules-2\files-2.1"
if (-not (Test-Path $files21)) { throw "No dependency cache was produced. Fix the Gradle error above and re-run." }

# ---------- 2. Linux variants of Windows-only artifacts ----------
Step "Linux variants of Windows-only artifacts (aapt2 and friends)"
$extras = New-Object System.Collections.Generic.List[string]
foreach ($f in (Get-ChildItem -Path $files21 -Recurse -File -Include *.jar, *.aar)) {
  $rel = $f.FullName.Substring($files21.Length + 1).Split('\')
  if ($rel.Length -ne 5) { continue }
  $group = $rel[0]; $art = $rel[1]; $ver = $rel[2]
  $base = [IO.Path]::GetFileNameWithoutExtension($f.Name)
  $prefix = "$art-$ver-"
  if (-not $base.StartsWith($prefix)) { continue }
  $cls = $base.Substring($prefix.Length)
  $mm = [regex]::Match($cls, '^(windows|win32|win)(-.+)?$')
  if (-not $mm.Success) { continue }
  $lin = "linux" + $mm.Groups[2].Value
  $n = "{0}:{1}:{2}:{3}@{4}" -f $group, $art, $ver, $lin, $f.Extension.TrimStart('.')
  if (-not $extras.Contains($n)) { $extras.Add($n) }
}
$extrasLog = @()
if ($extras.Count -eq 0) {
  Warn "No Windows-only artifacts found. Expected AGP's aapt2. The sandbox build may fail offline; tell Claude."
} else {
  $extrasDir = Join-Path $WorkDir "extras"
  New-Item -ItemType Directory -Force $extrasDir | Out-Null
  Set-Content -Path (Join-Path $extrasDir "settings.gradle") -Value "rootProject.name = 'extras'" -Encoding Ascii
  Set-Content -Path (Join-Path $extrasDir "extras.txt") -Value $extras -Encoding Ascii
  $groovy = @'
repositories {
    google()
    mavenCentral()
}
tasks.register('fetchExtras') {
    doLast {
        def notations = file('extras.txt').readLines().collect { it.trim() }.findAll { it }
        def failed = 0
        notations.each { n ->
            try {
                def cfg = configurations.detachedConfiguration(dependencies.create(n))
                cfg.transitive = false
                def got = cfg.incoming.files.files
                println "EXTRA OK   ${n} -> ${got*.name}"
            } catch (Exception e) {
                failed++
                println "EXTRA FAIL ${n}: ${e.message}"
            }
        }
        if (failed > 0) { throw new GradleException("${failed} Linux artifact(s) could not be fetched") }
    }
}
'@
  Set-Content -Path (Join-Path $extrasDir "build.gradle") -Value $groovy -Encoding Ascii
  & (Join-Path $RepoPath "gradlew.bat") "-p" $extrasDir "fetchExtras" "--no-daemon" "--console=plain"
  if ($LASTEXITCODE -ne 0) { Warn "Some Linux artifacts could not be fetched (see EXTRA FAIL above). The sandbox's first offline build will show if it matters." }
  $extrasLog = $extras
}

# ---------- 3. Android SDK for Linux ----------
Step "Android SDK (platform from your SDK, Linux build-tools from Google)"
if (Test-Path $stage) { Remove-Item -Recurse -Force $stage }
$sdkOut = Join-Path $stage "android-sdk"
New-Item -ItemType Directory -Force (Join-Path $sdkOut "platforms") | Out-Null
robocopy $platSrc (Join-Path $sdkOut "platforms\android-$compileSdk") /E /XD skins templates /NFL /NDL /NJH /NJS /NP | Out-Null
if ($LASTEXITCODE -ge 8) { throw "robocopy of the platform failed ($LASTEXITCODE)" }
if (Test-Path (Join-Path $sdk "licenses")) {
  robocopy (Join-Path $sdk "licenses") (Join-Path $sdkOut "licenses") /E /NFL /NDL /NJH /NJS /NP | Out-Null
}

$repoXml = $null
foreach ($n in 6, 5, 4, 3, 2, 1) {
  if (-not $repoXml) {
    try {
      $raw = (Invoke-WebRequest -UseBasicParsing -Uri "https://dl.google.com/android/repository/repository2-$n.xml").Content
      if ($raw -is [byte[]]) { $raw = [Text.Encoding]::UTF8.GetString($raw) }
      $repoXml = [xml]($raw.TrimStart([char]0xFEFF))
    } catch { $repoXml = $null }
  }
}
if (-not $repoXml) { throw "Could not download the Android SDK repository index from dl.google.com" }
$allPkgs = @($repoXml.SelectNodes("//*[local-name()='remotePackage']"))
$pkg = $allPkgs | Where-Object { $_.GetAttribute("path") -eq "build-tools;$BuildTools" } | Select-Object -First 1
if (-not $pkg) {
  $avail = ($allPkgs | ForEach-Object { $_.GetAttribute("path") } | Where-Object { $_ -like "build-tools;*" }) -join ", "
  throw "build-tools;$BuildTools not in the index. Available: $avail"
}
$arc = $null
foreach ($a in $pkg.GetElementsByTagName("archive")) {
  $hos = $a.GetElementsByTagName("host-os")
  if ($hos.Count -gt 0 -and $hos[0].InnerText -eq "linux") { $arc = $a.GetElementsByTagName("complete")[0] }
}
if (-not $arc) { throw "No Linux archive for build-tools $BuildTools" }
$btName = $arc.GetElementsByTagName("url")[0].InnerText
$btSha1 = $arc.GetElementsByTagName("checksum")[0].InnerText
$btZip = Join-Path $dlDir $btName
if (-not (Test-Path $btZip) -or (Get-FileHash $btZip -Algorithm SHA1).Hash -ne $btSha1.ToUpper()) {
  Write-Host "downloading $btName ..."
  Invoke-WebRequest -UseBasicParsing -Uri "https://dl.google.com/android/repository/$btName" -OutFile $btZip
}
if ((Get-FileHash $btZip -Algorithm SHA1).Hash -ne $btSha1.ToUpper()) { throw "SHA-1 mismatch for $btName" }
$btTmp = Join-Path $dlDir "bt-extract"
if (Test-Path $btTmp) { Remove-Item -Recurse -Force $btTmp }
[IO.Compression.ZipFile]::ExtractToDirectory($btZip, $btTmp)
$sp = Get-ChildItem $btTmp -Recurse -Filter source.properties | Select-Object -First 1
if (-not $sp) { throw "source.properties not found inside $btName" }
$btDest = Join-Path $sdkOut "build-tools\$BuildTools"
New-Item -ItemType Directory -Force (Split-Path $btDest) | Out-Null
Move-Item $sp.Directory.FullName $btDest
Copy-Item (Join-Path $btSrc "package.xml") (Join-Path $btDest "package.xml") -Force
Remove-Item -Recurse -Force (Join-Path $btDest "renderscript") -ErrorAction SilentlyContinue
if (-not $FullBuildTools) {
  foreach ($pat in @("llvm-rs-cc", "bcc_compat", "*-linux-android*-ld", "*-linux-androideabi-ld")) {
    Get-ChildItem $btDest -Filter $pat -Force -ErrorAction SilentlyContinue | Remove-Item -Recurse -Force -ErrorAction SilentlyContinue
  }
}

# ---------- 4. stage only what is needed from the Gradle home ----------
Step "Staging (no transforms, daemon, locks, Gradle zip, build cache)"
$ghOut = Join-Path $stage "gradle-home"
robocopy (Join-Path $gradleHome "caches\modules-2") (Join-Path $ghOut "caches\modules-2") /E /XF *.lock gc.properties /NFL /NDL /NJH /NJS /NP | Out-Null
if ($LASTEXITCODE -ge 8) { throw "robocopy of modules-2 failed ($LASTEXITCODE)" }
robocopy (Join-Path $gradleHome "wrapper\dists") (Join-Path $ghOut "wrapper\dists") /E /XF *.zip *.lck /NFL /NDL /NJH /NJS /NP | Out-Null
if ($LASTEXITCODE -ge 8) { throw "robocopy of wrapper\dists failed ($LASTEXITCODE)" }
$global:LASTEXITCODE = 0
# free scratch space: keep only the download cache (modules-2) and the Gradle distribution for the next run
Get-ChildItem (Join-Path $gradleHome "caches") -Directory -ErrorAction SilentlyContinue | Where-Object { $_.Name -ne "modules-2" } | Remove-Item -Recurse -Force -ErrorAction SilentlyContinue
foreach ($d in @("daemon", "native", ".tmp", "notifications")) { Remove-Item -Recurse -Force (Join-Path $gradleHome $d) -ErrorAction SilentlyContinue }
if (-not (Get-ChildItem (Join-Path $ghOut "wrapper\dists") -Recurse -Filter "*.ok" -ErrorAction SilentlyContinue)) {
  Warn "Gradle distribution marker (.ok) not found; the sandbox may try to download Gradle."
}

# ---------- 5. manifest, info, pack ----------
Step "Packing into parts of at most $PartMB MB"
$chunk = 25MB
$limit = [long]$PartMB * 1MB
$manifest = New-Object System.Collections.Generic.List[string]
foreach ($f in (Get-ChildItem $stage -Recurse -File | Where-Object { $_.Length -gt $chunk })) {
  $rel = $f.FullName.Substring($stage.Length + 1).Replace('\', '/')
  $manifest.Add(("{0}  {1}" -f (Get-FileHash $f.FullName -Algorithm SHA256).Hash.ToLower(), $rel))
}
Set-Content -Path (Join-Path $stage "MANIFEST.sha256") -Value $manifest -Encoding Ascii
$head = "unknown"
try { $head = (& git -C $RepoPath rev-parse --short HEAD 2>$null) } catch { $head = "unknown" }
$info = @(
  "generated: $(Get-Date -Format s)",
  "repo HEAD: $head",
  "compileSdk: $compileSdk   build-tools: $BuildTools (Linux)",
  "gradle tasks run: $($tasks -join ' ')   gradle exit: $gradleExit",
  "linux artifacts: $($extrasLog -join '; ')",
  "NOT included: jdk (sandbox has JDK 21), Gradle zip, transforms, daemon, sources/javadoc"
)
Set-Content -Path (Join-Path $stage "TOOLCHAIN-INFO.txt") -Value $info -Encoding Ascii

if (Test-Path $partsDir) { Remove-Item (Join-Path $partsDir "*") -Force -ErrorAction SilentlyContinue }
New-Item -ItemType Directory -Force $partsDir | Out-Null
$script:partIndex = 0
$script:zip = $null
$script:fs = $null
$script:entries = 0

function Open-Part {
  $script:partIndex++
  $path = Join-Path $partsDir ("toolchain-{0:D2}.zip" -f $script:partIndex)
  $script:fs = [IO.File]::Open($path, [IO.FileMode]::Create, [IO.FileAccess]::ReadWrite)
  $script:zip = New-Object System.IO.Compression.ZipArchive($script:fs, [System.IO.Compression.ZipArchiveMode]::Create)
  $script:entries = 0
}
function Close-Part {
  if ($null -ne $script:zip) { $script:zip.Dispose(); $script:fs.Dispose(); $script:zip = $null; $script:fs = $null }
}
function Add-Entry([string]$name, [byte[]]$bytes, [int]$count) {
  if ($null -ne $script:zip) {
    $projected = $script:fs.Position + $count + 200 + ($script:entries * 120)
    if ($projected -gt $limit -and $script:entries -gt 0) { Close-Part }
  }
  if ($null -eq $script:zip) { Open-Part }
  $e = $script:zip.CreateEntry($name, [System.IO.Compression.CompressionLevel]::Fastest)
  $s = $e.Open()
  try { $s.Write($bytes, 0, $count) } finally { $s.Dispose() }
  $script:entries++
}

$ordered = Get-ChildItem $stage -Recurse -File | Sort-Object @{ Expression = { if ($_.DirectoryName -eq $stage) { 0 } else { 1 } } }, FullName
$buf = New-Object byte[] $chunk
foreach ($f in $ordered) {
  $rel = $f.FullName.Substring($stage.Length + 1).Replace('\', '/')
  if ($f.Length -le $chunk) {
    $b = [IO.File]::ReadAllBytes($f.FullName)
    Add-Entry $rel $b $b.Length
  } else {
    $in = [IO.File]::OpenRead($f.FullName)
    try {
      $idx = 0
      while ($true) {
        $filled = 0
        while ($filled -lt $chunk) {
          $r = $in.Read($buf, $filled, $chunk - $filled)
          if ($r -le 0) { break }
          $filled += $r
        }
        if ($filled -eq 0) { break }
        $idx++
        Add-Entry ("{0}.chunk{1:D3}" -f $rel, $idx) $buf $filled
        if ($filled -lt $chunk) { break }
      }
    } finally { $in.Dispose() }
  }
}
Close-Part

# ---------- 6. report ----------
Step "Done"
$parts = Get-ChildItem $partsDir -Filter "toolchain-*.zip" | Sort-Object Name
$total = ($parts | Measure-Object Length -Sum).Sum
foreach ($p in $parts) {
  $flag = ""
  if ($p.Length -gt 30MB) { $flag = "   <-- OVER 30 MB" }
  Write-Host ("{0}  {1} MB{2}" -f $p.Name, (MB $p.Length), $flag)
}
Write-Host ""
Write-Host ("{0} parts, {1} MB total in {2}" -f $parts.Count, (MB $total), $partsDir) -ForegroundColor Green
Write-Host "Heaviest staged items:"
Get-ChildItem $stage -Recurse -File | Sort-Object Length -Descending | Select-Object -First 8 | ForEach-Object {
  Write-Host ("  {0} MB  {1}" -f (MB $_.Length), $_.FullName.Substring($stage.Length + 1))
}
if ($parts.Count -gt 20) { Warn "$($parts.Count) parts. If the chat refuses that many uploads, tell me the number and the heaviest items above; we will trim further." }
Write-Host ""
Write-Host "Next: upload ALL toolchain-*.zip from $partsDir plus the repo zip to a new Claude chat." -ForegroundColor Green
try { Start-Process explorer.exe $partsDir } catch { }
