#!/usr/bin/env bash
set -euo pipefail
CI_DIR=$(cd "$(dirname "$0")" && pwd)
K=$(cd "$1/kitchen" && pwd)
R=$(mktemp -d)
central=https://repo.maven.apache.org/maven2
mirror=https://maven-central.storage-download.googleapis.com/maven2
fetch() {
  local path=$1 output=$2 digest=$3
  # Large Robolectric downloads can hit a multi-hour Retry-After on shared runners.
  if ! curl -fsSL --connect-timeout 15 --max-time 180 "$central/$path" -o "$output"; then
    echo "Trying the Google mirror of Maven Central for $path"
    curl -fsSL --connect-timeout 15 --max-time 180 --retry 2 --retry-max-time 240 "$mirror/$path" -o "$output"
  fi
  echo "$digest  $output" | sha256sum --check
}
fetch org/json/json/20250517/json-20250517.jar "$R/json.jar" 3ea61b2a06e31edf1c91134fe9106b0ebb16628be169f3db75bc7a2b06b45796
android=android-all-instrumented-15-robolectric-12650502-i7.jar
fetch "org/robolectric/android-all-instrumented/15-robolectric-12650502-i7/$android" "$R/$android" 33c2d7cc4186d4605269d5d411fa1818972c5b30a9f70bfbbd3d430b076af52f
# Stage the other large JAR in the job's temporary Maven repository.
native=org/robolectric/nativeruntime-dist-compat/1.0.16/nativeruntime-dist-compat-1.0.16.jar
mkdir -p "$(dirname "$R/m2/$native")"
fetch "$native" "$R/m2/$native" 2f4e879b00eed634d0e43353ecff80db4d5ce24b3b213d1e6053cb21b0ced10f
mvn -B -ntp "-Dmaven.repo.local=$R/m2" -f "$CI_DIR/pom.xml" org.apache.maven.plugins:maven-dependency-plugin:3.8.1:build-classpath "-Dmdep.outputFile=$R/cp"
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
    *SvagaSelfCheck.java|*SvagaSpanSelfCheck.java|*EmoteSpanSelfCheck.java|*ChannelTrackerSelfCheck.java|*RnTheatreHookSelfCheck.java) continue ;;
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
