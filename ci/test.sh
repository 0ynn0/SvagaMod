#!/usr/bin/env bash
set -euo pipefail
CI_DIR=$(cd "$(dirname "$0")" && pwd)
K=$(cd "$1/kitchen" && pwd)
R=$(mktemp -d)
central=https://repo.maven.apache.org/maven2
fetch() {
  curl --fail --location --silent --show-error --retry 3 "$1" -o "$R/$2"
  echo "$3  $R/$2" | sha256sum --check
}
fetch "$central/org/json/json/20250517/json-20250517.jar" json.jar 3ea61b2a06e31edf1c91134fe9106b0ebb16628be169f3db75bc7a2b06b45796
android=android-all-instrumented-15-robolectric-12650502-i7.jar
fetch "$central/org/robolectric/android-all-instrumented/15-robolectric-12650502-i7/$android" "$android" 33c2d7cc4186d4605269d5d411fa1818972c5b30a9f70bfbbd3d430b076af52f
mvn -B -ntp -f "$CI_DIR/pom.xml" org.apache.maven.plugins:maven-dependency-plugin:3.8.1:build-classpath "-Dmdep.outputFile=$R/cp"
IFS=: read -r -a deps < <(cat "$R/cp"; echo)
for file in "${deps[@]}"; do
  if [[ "$file" == *.aar ]]; then
    unzip -p "$file" classes.jar > "$R/$(basename "$file").jar"
  fi
done
cd "$K"
T=$(mktemp -d "$K/work/test.XXXXXX")
CP="$R/json.jar:work/mod_build/classes:$T:libs/*:$RETWITCH_ANDROID_JAR"
mapfile -t sources < <(find mod/test -name '*.java' -type f | sort)
javac -proc:none -encoding UTF-8 -cp "$CP" -d "$T" "${sources[@]}"
java -ea -cp "$CP" tv.retwitch.mod.emotes.SvagaSelfCheck
java -cp "$CP" tv.retwitch.mod.TributeGiftLinksSelfCheck script | node --experimental-vm-modules "$CI_DIR/tribute.cjs"
for file in "${sources[@]}"; do
  case "$file" in
    *SvagaSelfCheck.java|*SvagaSpanSelfCheck.java|*EmoteSpanSelfCheck.java|*ChannelTrackerSelfCheck.java) continue ;;
    *SelfCheck.java) ;;
    *) continue ;;
  esac
  class=${file#mod/test/}
  class=${class%.java}
  echo "Running $class"
  timeout 120 java -ea -cp "$CP" "${class//\//.}"
done
CP="$K/work/mod_build/classes:$T:$K/libs/*:$(cat "$R/cp"):$R/*"
javac -cp "$RETWITCH_ANDROID_JAR:$CP" -proc:none -d "$T" mod/robolectric/*.java
java -ea -cp "$CP" -Drobolectric.offline=true -Drobolectric.dependency.dir="$R" org.junit.runner.JUnitCore tv.retwitch.mod.AndroidCheck tv.retwitch.mod.emotes.StylePriorityCheck tv.retwitch.mod.Actions tv.retwitch.mod.RewardCheck tv.retwitch.mod.VodCheck tv.retwitch.mod.PlayerModeCheck tv.retwitch.mod.TributeCheck
