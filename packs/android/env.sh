export ANDROID_HOME=/opt/android-sdk
export ANDROID_SDK_ROOT=/opt/android-sdk
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk
export GRADLE_HOME=/opt/gradle/gradle-9.9.1
export PATH=/opt/androc/bin:/opt/android-sdk/build-tools/36.0.0:/opt/android-sdk/platform-tools:/opt/platform-tools:$GRADLE_HOME/bin:$JAVA_HOME/bin:$PATH

# On Android the JVM needs the mprotect shim. In a plain Linux chroot
# (local build validation) /system is not mounted, so do not preload it there.
if [ -d /system ]; then
  export LD_PRELOAD=/usr/local/lib/fixexec.so
fi
