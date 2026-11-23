#!/usr/bin/env bash
# Stop hook: if code/build files changed (uncommitted) but REQUIREMENTS.md did not,
# ask the agent once to check whether REQUIREMENTS.md needs an update (see AGENTS.md).
input="$(cat)"

# Avoid loops: if we already blocked once in this stop cycle, let it stop.
if [ "$(printf '%s' "$input" | jq -r '.stop_hook_active // false')" = "true" ]; then
  exit 0
fi

cd "${CLAUDE_PROJECT_DIR:-$(dirname "$0")/../..}" || exit 0
git rev-parse --is-inside-work-tree >/dev/null 2>&1 || exit 0

changed="$(git status --porcelain --untracked-files=all | cut -c4-)"
[ -z "$changed" ] && exit 0

code_changed="$(printf '%s\n' "$changed" | grep -E '\.(kt|kts|java|xml|toml|pro)$' | head -n 10)"
req_changed="$(printf '%s\n' "$changed" | grep -x 'REQUIREMENTS.md')"

if [ -n "$code_changed" ] && [ -z "$req_changed" ]; then
  files="$(printf '%s' "$code_changed" | tr '\n' ' ')"
  jq -n --arg files "$files" '{
    decision: "block",
    reason: ("Code changed (" + $files + ") but REQUIREMENTS.md did not. Per AGENTS.md: if this work changed, added, dropped or deviated from any requirement, or the user decided something, update REQUIREMENTS.md (requirement in place + Decision Log entry) now. If no requirement is affected, just say so briefly and stop.")
  }'
fi
exit 0
