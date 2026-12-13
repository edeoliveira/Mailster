#!/bin/sh

set -eu

BASE_DIR=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)

if [ -n "${JAVA_HOME:-}" ]; then
    if [ -x "$JAVA_HOME/bin/java" ]; then
        JAVA_EXE="$JAVA_HOME/bin/java"
    elif [ -x "$JAVA_HOME/java" ]; then
        JAVA_EXE="$JAVA_HOME/java"
    else
        echo "JAVA_HOME does not point to a Java installation: $JAVA_HOME" >&2
        exit 1
    fi
else
    JAVA_EXE=$(command -v java || true)
    if [ -z "$JAVA_EXE" ]; then
        echo "Java 8 or later was not found. Set JAVA_HOME or add java to PATH." >&2
        exit 1
    fi
fi

JAVA_PROPERTIES=$("$JAVA_EXE" -XshowSettings:properties -version 2>&1) || {
    echo "Unable to run Java: $JAVA_EXE" >&2
    exit 1
}
JAVA_ARCH=$(printf '%s\n' "$JAVA_PROPERTIES" | awk -F= '/^[[:space:]]*os.arch[[:space:]]*=/ {gsub(/[[:space:]]/, "", $2); print $2; exit}')

case "$JAVA_ARCH" in
    x86|i386|i486|i586|i686)
        SWT_ARCH=x86
        ;;
    amd64|x86_64)
        SWT_ARCH=x86_64
        ;;
    *)
        echo "Unsupported Java architecture '$JAVA_ARCH'. Mailster supports 32-bit and 64-bit x86 Java." >&2
        exit 1
        ;;
esac

case "$(uname -s)" in
    Linux)
        SWT_JAR="$BASE_DIR/target/swt/swt-linux-$SWT_ARCH.jar"
        ;;
    Darwin)
        if [ "$SWT_ARCH" != x86_64 ]; then
            echo "Mailster supports only 64-bit Intel Java on macOS." >&2
            exit 1
        fi
        SWT_JAR="$BASE_DIR/target/swt/swt-macos-x86_64.jar"
        ;;
    *)
        echo "Unsupported operating system: $(uname -s)" >&2
        exit 1
        ;;
esac

APP_JAR="$BASE_DIR/target/Mailster-1.0.0-beta.jar"
if [ ! -f "$APP_JAR" ]; then
    echo "Mailster has not been built. Run Maven package with -DskipTests first." >&2
    exit 1
fi
if [ ! -f "$SWT_JAR" ]; then
    echo "SWT runtime not found: $SWT_JAR" >&2
    echo "Run Maven package with -DskipTests to download the platform runtimes." >&2
    exit 1
fi

JAVA_OPTIONS=${JAVA_OPTIONS:--Xms256m -Xmx256m -da:ca.odell.glazedlists...}
exec "$JAVA_EXE" $JAVA_OPTIONS -cp "$APP_JAR:$SWT_JAR:$BASE_DIR/lib/*" org.mailster.MailsterSWT
