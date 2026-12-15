#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")/../.."
build="$(mktemp -d)"
trap 'rm -rf "$build"' EXIT
j="${JAVA_HOME:+$JAVA_HOME/bin/}"
p=BlackBox/Bcore/src/main/java/top/niunaijun/blackbox
src=( "$p/app/WebViewStorageIdentity.java" "$p/app/PlatformWebView.java" )
if [[ -n "${ANDROID_JAR:-}" ]]; then
  mkdir -p "$build/sdk"
  "${j}javac" --release 17 -classpath "$ANDROID_JAR" -d "$build/sdk" "${src[@]}"
  echo 'PASS: public Android SDK compilation of the two new classes'
fi
"${j}javac" --release 17 -d "$build" "${src[@]}" tools/webview-tests/WebViewRegression.java tools/webview-tests/android/{os/Build,webkit/WebView}.java
"${j}java" -XX:-UsePerfData -cp "$build" top.niunaijun.blackbox.app.WebViewRegression
if grep -Eq 'addInjector\(new (IWebViewUpdateServiceProxy|WebViewProxy|WebViewFactoryProxy)\(' "$p/fake/hook/HookManager.java"; then
  echo 'FAIL: unsupported WebView interception is active'; exit 1
fi
for unsafe in IWebViewUpdateServiceProxy WebViewProxy WebViewFactoryProxy; do
  if [[ -e "$p/fake/service/$unsafe.java" ]]; then
    echo "FAIL: legacy WebView override still present ($unsafe)"; exit 1
  fi
done
echo 'PASS: legacy WebView override classes removed and no longer wired'
"${j}javac" --release 17 -d "$build" "$p/fake/service/OwnInternetPermission.java" tools/webview-tests/OwnInternetPermissionRegression.java
"${j}java" -XX:-UsePerfData -cp "$build" top.niunaijun.blackbox.fake.service.OwnInternetPermissionRegression
