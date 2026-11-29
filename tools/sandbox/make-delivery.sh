#!/usr/bin/env bash
# Build the delivery zip and the one-line PowerShell git command.  Usage:
#   bash tools/sandbox/make-delivery.sh <phase-id> "<conventional commit message>"
# Output: $OUT/ytdlp-android-<phase>.zip (repo contents, no wrapper folder, no build junk) + the git line to print to the owner.
set -u
[ $# -ge 2 ] || { echo "usage: make-delivery.sh <phase-id> \"<commit message>\""; exit 2; }
PHASE="$1"; MSG="${2//\"/\'}"
REPO="$(cd "$(dirname "$0")/../.." && pwd)"
OUT="${OUT:-/mnt/user-data/outputs}"
GIT=(git -c user.name=sandbox -c user.email=sandbox@local)
cd "$REPO"
python3 tools/check_repo.py || { echo "check_repo failed: fix before delivering"; exit 1; }
[ -d .git ] || { echo "no baseline (.git): run tools/sandbox/setup.sh first; deletions cannot be listed"; exit 1; }
"${GIT[@]}" add -A
mapfile -t DELETED < <(git diff --cached --no-renames --name-only --diff-filter=D HEAD)
mkdir -p "$OUT"
ZIP="$OUT/ytdlp-android-$PHASE.zip"
rm -f "$ZIP"
zip -qr "$ZIP" . -x '.git/*' '_ds/*' 'dist/*' 'build/*' '*/build/*' '.gradle/*' '.kotlin/*' 'toolchain/*' \
  'local.properties' '*.apk' '*.aab' '*/__pycache__/*' '__pycache__/*' '*.log'
LINE=""
if [ ${#DELETED[@]} -gt 0 ]; then
  LINE="git rm -q --ignore-unmatch --"
  for f in "${DELETED[@]}"; do LINE="$LINE \"$f\""; done
  LINE="$LINE; "
fi
LINE="${LINE}git add -A; git commit -m \"$MSG\"; git push"
"${GIT[@]}" commit -qm "delivered $PHASE" 2>/dev/null || true
echo "ZIP: $ZIP ($(du -h "$ZIP" | cut -f1)), deleted files: ${#DELETED[@]}"
echo "GIT (PowerShell 5.1 safe, run in the repo folder after extracting the zip over it):"
echo "$LINE"
