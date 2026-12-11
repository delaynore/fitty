#!/usr/bin/env bash
set -euo pipefail

case "$1" in
  stable)
    prerelease=false
    apk_pattern='^fitty-(?<code>[1-9][0-9]*)\.apk$'
    ;;
  prerelease)
    prerelease=true
    apk_pattern='^fitty-prerelease-(?<code>[1-9][0-9]*)\.apk$'
    ;;
  *)
    echo "Usage: $0 stable|prerelease" >&2
    exit 1
    ;;
esac

gh api --paginate --slurp "repos/$GITHUB_REPOSITORY/releases?per_page=100" |
  jq -e --argjson prerelease "$prerelease" --arg pattern "$apk_pattern" '
    [.[][] | select(.draft == false and .prerelease == $prerelease)
      | .assets[].name | capture($pattern).code | tonumber]
    | (max // 0)
    | if . >= 2147483647 then error("No Android versionCode is available after \(.)") else . + 1 end
  '
