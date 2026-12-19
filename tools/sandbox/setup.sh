#!/usr/bin/env bash
# Run once at the start of every Claude web chat, from anywhere:  bash tools/sandbox/setup.sh
# 1) takes a baseline git snapshot (so make-delivery.sh can list deleted files later)
# 2) reassembles the owner's toolchain zip parts (toolchain-*.zip in uploads) and writes toolchain/env.sh
# Layout the owner's prefetch script must produce (docs/WORKFLOW-CLAUDE-WEB.md section 4):
#   android-sdk/  gradle-home/  MANIFEST.sha256  (+ jdk17/ optional)   (big files split as <name>.chunk001, .chunk002, ...)
set -u
REPO="$(cd "$(dirname "$0")/../.." && pwd)"
UP="${UPLOADS:-/mnt/user-data/uploads}"
TC="${TOOLCHAIN_DIR:-$HOME/toolchain}"
GIT=(git -c user.name=sandbox -c user.email=sandbox@local)
cd "$REPO"

if [ ! -d .git ]; then
  git init -q && "${GIT[@]}" add -A && "${GIT[@]}" commit -qm baseline && echo "baseline snapshot created"
else
  echo "git repo present; baseline = HEAD"
fi

shopt -s nullglob
parts=("$UP"/toolchain-*.zip)
if [ ${#parts[@]} -eq 0 ]; then
  echo "NO TOOLCHAIN PARTS in $UP: only slices with needs=none are possible; everything else is untested."
  exit 0
fi
mkdir -p "$TC"
for z in "${parts[@]}"; do unzip -q -o "$z" -d "$TC" || { echo "FAILED to unzip $z"; exit 1; }; done
# join split files: name.chunk001 name.chunk002 ... -> name
for first in $(find "$TC" -name '*.chunk001' | sort); do
  base="${first%.chunk001}"
  cat "$base".chunk[0-9][0-9][0-9] > "$base" && rm -f "$base".chunk[0-9][0-9][0-9]
done
if [ -f "$TC/MANIFEST.sha256" ]; then
  (cd "$TC" && sha256sum -c --quiet MANIFEST.sha256) && echo "toolchain checksums OK" || { echo "CHECKSUM MISMATCH: ask the owner to re-send the parts"; exit 1; }
else
  echo "warning: no MANIFEST.sha256, parts not verified"
fi
# some sandboxes ship only a Java runtime; Gradle needs javac
if [ ! -d "$TC/jdk17" ] && ! command -v javac >/dev/null; then
  echo "no javac: installing openjdk-21-jdk-headless from the Ubuntu mirror"
  { apt-get update -qq && DEBIAN_FRONTEND=noninteractive apt-get install -y -qq openjdk-21-jdk-headless; } >/tmp/jdk-install.log 2>&1 \
    || echo "WARNING: JDK install failed (see /tmp/jdk-install.log); ask the owner for the jdk17 part"
fi
chmod -R u+x "$TC/jdk17/bin" "$TC/android-sdk" 2>/dev/null || true
chmod +x "$REPO/gradlew" 2>/dev/null
{
  if [ -d "$TC/jdk17" ]; then echo "export JAVA_HOME=\"$TC/jdk17\""; echo 'export PATH="$JAVA_HOME/bin:$PATH"'; fi   # jdk17 part is optional: the sandbox JDK 21 also builds this project (Java target 17)
  echo "export ANDROID_HOME=\"$TC/android-sdk\""
  echo 'export ANDROID_SDK_ROOT="$ANDROID_HOME"'
  echo "export GRADLE_USER_HOME=\"$TC/gradle-home\""
  echo 'export GRADLE_OPTS="-Dorg.gradle.daemon=false -Dorg.gradle.offline=true"'
} > "$TC/env.sh"
# fallback if ./gradlew insists on downloading Gradle: the unpacked distribution is shipped, call `gradle --offline ...`
GBIN=$(find "$TC/gradle-home/wrapper/dists" -maxdepth 4 -type d -path '*/gradle-*/bin' 2>/dev/null | head -1)
if [ -n "$GBIN" ]; then chmod u+x "$GBIN"/* 2>/dev/null || true; echo "export PATH=\"$GBIN:\$PATH\"" >> "$TC/env.sh"; fi
# sandbox only: AGP defaults to a build-tools revision the parts may not ship, so point it at the shipped one
BT=$(ls "$TC/android-sdk/build-tools" | sort -V | tail -1)
# older parts dropped tools AGP only checks for; unit tests never run them, so a stub that fails loudly is enough
for t in dexdump split-select; do
  f="$TC/android-sdk/build-tools/$BT/$t"
  if [ ! -e "$f" ]; then
    printf '#!/bin/sh\necho "sandbox stub: %s is not shipped" >&2\nexit 1\n' "$t" > "$f"; chmod +x "$f"
    echo "stubbed build-tools/$BT/$t (not in the toolchain parts)"
  fi
done
mkdir -p "$TC/gradle-home/init.d"
cat > "$TC/gradle-home/init.d/sandbox-build-tools.gradle" <<EOF
allprojects {
  pluginManager.withPlugin('com.android.application') { android.buildToolsVersion = '$BT' }
}
EOF
# the sandbox has about 3 GB of RAM: a 2 GB Gradle daemon plus test workers gets OOM-killed ("daemon disappeared")
printf 'org.gradle.jvmargs=-Xmx1100m -XX:MaxMetaspaceSize=400m -Dfile.encoding=UTF-8\norg.gradle.workers.max=1\n' > "$TC/gradle-home/gradle.properties"
echo "sdk.dir=$TC/android-sdk" > "$REPO/local.properties"
echo "toolchain ready. Next: source $TC/env.sh && ./gradlew --offline testDebugUnitTest lintDebug --console=plain   (if it tries to download Gradle: use \`gradle --offline ...\` instead)"
