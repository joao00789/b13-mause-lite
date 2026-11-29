#!/data/data/com.termux/files/usr/bin/bash
# Build local no Termux (JDK 21 + Android SDK 35 + Gradle 8.9).
set -o pipefail
export JAVA_HOME=/data/data/com.termux/files/usr/lib/jvm/java-21-openjdk
export ANDROID_HOME=/data/data/com.termux/files/home/android-sdk
export ANDROID_SDK_ROOT="$ANDROID_HOME"
export GRADLE_USER_HOME=/data/data/com.termux/files/home/.gradle
cd /data/data/com.termux/files/home/b13-mause-lite || exit 1
bash /data/data/com.termux/files/home/gradle-8.9/bin/gradle \
  --no-daemon --max-workers=1 \
  -Dorg.gradle.jvmargs="-Xmx1200m -XX:MaxMetaspaceSize=512m" \
  -Pkotlin.compiler.execution.strategy=in-process \
  -Pandroid.aapt2FromMavenOverride="$(command -v aapt2)" \
  :app:assembleDebug 2>&1 | tee build-local.log
