#!/usr/bin/env bash
# Renames the base package and applicationId for a new project, e.g.
#   scripts/rename-package.sh com.example.myapp
# Moves every src/*/kotlin/<package path> tree, the Room schema folder and the screenshot references, and rewrites the
# package in Kotlin, Gradle, XML, ProGuard, properties, Markdown, Compose config, service-loader and baseline profile
# files.
# Run it on a clean working tree, then ./gradlew spotlessApply (imports sort by package) and
# ./gradlew clean test assembleDebug.
set -euo pipefail

OLD="androidshowcase.reflex"
NEW="${1:-}"
if [[ ! "$NEW" =~ ^[a-z][a-z0-9_]*(\.[a-z][a-z0-9_]*)+$ ]]; then
  echo "usage: $0 <new.package.name>   (lowercase segments, at least two, e.g. com.example.myapp)" >&2
  exit 1
fi
if [[ "$NEW" == "$OLD" ]]; then
  echo "Package is already $OLD" >&2
  exit 1
fi

cd "$(dirname "$0")/.."
OLD_PATH="${OLD//.//}"
NEW_PATH="${NEW//.//}"
PRUNE=(-name build -o -name .gradle -o -name .git -o -name .idea -o -name .kotlin)

# 1. Source trees. Move through a temp name so a new package nested in the old one also works.
while IFS= read -r -d '' dir; do
  root="${dir%/"$OLD_PATH"}"
  tmp="$root/.rename-package-tmp"
  mv "$dir" "$tmp"
  find "$root" -mindepth 1 -type d -empty -delete
  mkdir -p "$(dirname "$root/$NEW_PATH")"
  mv "$tmp" "$root/$NEW_PATH"
done < <(find . \( "${PRUNE[@]}" \) -prune -o -type d -path "*/src/*/kotlin/$OLD_PATH" -print0)

# 2. Room schema folders are named after the database class.
for schema in core/data/schemas/"$OLD".*; do
  [[ -e "$schema" ]] && mv "$schema" "core/data/schemas/$NEW${schema#core/data/schemas/"$OLD"}"
done

# 3. Screenshot references are named after the preview's class, package first.
while IFS= read -r -d '' reference; do
  name="$(basename "$reference")"
  mv "$reference" "$(dirname "$reference")/$NEW${name#"$OLD"}"
done < <(find . \( "${PRUNE[@]}" \) -prune -o -type f -path '*/src/test/screenshots/*' -name "$OLD.*.png" -print0)

# 4. Text references: with dots (package declarations, imports, namespaces, applicationId, socket names, docs) and with
# slashes (source paths in the docs, class descriptors in the baseline profiles).
while IFS= read -r -d '' file; do
  if grep -qF -e "$OLD" -e "$OLD_PATH" "$file"; then
    OLD="$OLD" NEW="$NEW" OLD_PATH="$OLD_PATH" NEW_PATH="$NEW_PATH" \
      perl -pi -e 's/\Q$ENV{OLD}\E/$ENV{NEW}/g; s/\Q$ENV{OLD_PATH}\E/$ENV{NEW_PATH}/g' "$file"
  fi
done < <(find . \( "${PRUNE[@]}" \) -prune -o -type f \( -name '*.kt' -o -name '*.kts' -o -name '*.xml' \
  -o -name '*.pro' -o -name '*.properties' -o -name '*.md' -o -name '*.conf' -o -path '*/META-INF/services/*' \
  -o -path '*/baselineProfiles/*.txt' \) \
  -print0)

# Keep this script reusable for a later rename.
OLD="$OLD" NEW="$NEW" perl -pi -e 's/^OLD="\Q$ENV{OLD}\E"/OLD="$ENV{NEW}"/' "$0"

echo "Renamed $OLD -> $NEW. Run ./gradlew spotlessApply. Also consider: rootProject.name, app_name, Theme.Reflex, launcher icons."
