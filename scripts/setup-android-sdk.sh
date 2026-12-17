#!/usr/bin/env bash
# Setup Android SDK untuk local build
set -euo pipefail

export JAVA_HOME=/tmp/jdk-17.0.11+9
export ANDROID_HOME=~/Android/sdk
export PATH=$JAVA_HOME/bin:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH

echo "=== Setup Android SDK di $ANDROID_HOME ==="

# 1. Extract cmdline-tools
if [ ! -f "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" ]; then
    echo "Extracting cmdline-tools..."
    mkdir -p "$ANDROID_HOME/cmdline-tools"
    unzip -q "$ANDROID_HOME/cmdline-tools.zip" -d "$ANDROID_HOME/cmdline-tools/"
    mv "$ANDROID_HOME/cmdline-tools/cmdline-tools" "$ANDROID_HOME/cmdline-tools/latest"
fi

# 2. Accept licenses
echo "Accepting licenses..."
yes | sdkmanager --licenses > /dev/null 2>&1 || true

# 3. Download SDK components
echo "Downloading SDK components..."
sdkmanager --no_https "platform-tools" "platforms;android-35" "build-tools;35.0.0" --verbose

# 4. Create local.properties
echo "Creating local.properties..."
cat > local.properties <<EOF
sdk.dir=$ANDROID_HOME
EOF

echo "=== Android SDK setup complete ==="
echo "ANDROID_HOME=$ANDROID_HOME"
ls -la "$ANDROID_HOME/platforms" "$ANDROID_HOME/build-tools" 2>/dev/null | head -5
