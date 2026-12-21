#!/usr/bin/env bash
# Prose lint of the German UI texts with Vale (.vale-ui.ini, rules in .vale/styles/HarnessUi).
# Vale does not read JSX, so the texts are cut out of the components first: attribute values
# (placeholder, aria-label, title, alt), quoted strings that start with a capital letter and JSX
# text lines. Tests and comments are left out. Needs vale (.devcontainer/install-vale.sh).
#   ui-prose.sh            lint the texts of frontend/src and frontend/index.html
#   ui-prose.sh --extract  print the texts only (what the lint reads)
set -euo pipefail
cd "$(dirname "$0")/.."

extract() {
  local tsx
  mapfile -t tsx < <(git ls-files 'frontend/src/*.tsx' | grep -v '\.test\.tsx$')
  perl -CSD -ne '
    next if m{^\s*(//|\*|/\*)};
    my @t;
    push @t, $1 while /\b(?:placeholder|aria-label|title|alt)="([^"]+)"/g;
    push @t, $1 while /\x27([ \x{2013}]*[A-ZÄÖÜ][^\x27`\$]*)\x27/g;
    push @t, $1 while /(?<!=)>([^<>{}=;()`]*[A-Za-zÄÖÜäöü][^<>{}=;()`]*)(?=<|\{)/g;
    push @t, $1 if $ARGV !~ /\.html$/ && /^\s*([A-ZÄÖÜ][^<>{}=;()`]*?)\s*(?:\{.*)?$/;
    push @t, $1 if $ARGV =~ /\.html$/ && /<title>([^<]+)<\/title>/;
    # Not texts: HTTP verbs, header names, the error of main.tsx.
    print "$_\n\n" for grep { /[a-zäöü]/ && !/#|^[A-Z][a-z]+-[A-Z]/ } @t;
  ' frontend/index.html "${tsx[@]}"
}

if [ "${1:-}" = "--extract" ]; then
  extract
  exit 0
fi
dir="$(mktemp -d)"
trap 'rm -rf "$dir"' EXIT
extract > "$dir/ui.txt"
vale --config .vale-ui.ini --no-wrap "$dir/ui.txt"
