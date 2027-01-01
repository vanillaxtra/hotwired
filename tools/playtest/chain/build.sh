#!/bin/sh
# Usage: build.sh <paper server folder> <output folder>
# Alpha <- Beta <- Delta. Alpha 1 and 4 are fine, 2 drops a method Beta needs, 3 fails to start.
set -e
mkdir -p "$2" && cd "$2"
cp=$(find "$1/libraries" -name '*.jar' | tr '\n' ';')
make() { # name version depend body classpath
  mkdir -p "c/$1"
  printf 'import org.bukkit.plugin.java.JavaPlugin;\npublic final class %s extends JavaPlugin {\n%s\n}\n' "$1" "$4" > "c/$1.java"
  javac --release 21 -nowarn -cp "$cp;$5" -d "c/$1" "c/$1.java"
  printf 'name: %s\nversion: "%s"\nmain: %s\napi-version: "1.21"\ndepend: [%s]\n' "$1" "$2" "$1" "$3" > "c/$1/plugin.yml"
  jar cf "$1-$2.jar" -C "c/$1" .
}
hello='public static String hello() { return "Alpha %s"; }'
make Alpha 1 "" "$(printf "$hello" 1)" ""
make Beta 1 Alpha 'public void onEnable() { getLogger().info("Beta sees " + Alpha.hello()); }' "c/Alpha"
make Delta 1 Beta 'public void onEnable() { getLogger().info("Delta sees " + Beta.class.getSimpleName()); }' "c/Beta"
make Alpha 4 "" "$(printf "$hello" 4)" ""
rm -r c/Alpha
make Alpha 2 "" 'public static String other() { return "no hello"; }' ""
make Alpha 3 "" "$(printf "$hello" 3) public void onEnable() { throw new IllegalStateException(\"broken on purpose\"); }" ""
rm -r c
