#!/bin/sh
set -eu
launcher="$HOME/.local/bin/dsh-rescue-start.sh"
test -x "$launcher" || { printf 'Missing launcher: %s\n' "$launcher" >&2; exit 1; }

exec pm2 start "$launcher" --name dsh-rescue --interpreter none --time
