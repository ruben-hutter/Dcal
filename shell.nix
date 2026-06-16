# Classic `nix-shell` shim (no flakes required).
# Mirrors `flake.nix` default devShell.
# Use: `nix-shell` (instead of `nix develop`).
let
  pkgs = import <nixpkgs> {
    config = {
      allowUnfree = true;
      android_sdk.accept_license = true;
    };
  };
  jdk = pkgs.jdk21;
  androidSdk =
    (pkgs.androidenv.composeAndroidPackages {
      buildToolsVersions = [ "35.0.0" "34.0.0" ];
      platformVersions = [ "35" "34" ];
      includeNDK = false;
    }).androidsdk;
in
pkgs.mkShell {
  name = "dcal-dev";
  buildInputs = [
    jdk
    pkgs.gradle
    pkgs.git
    androidSdk
  ];
  JAVA_HOME = "${jdk}";
  ANDROID_HOME = "${androidSdk}/libexec/android-sdk";
  ANDROID_SDK_ROOT = "${androidSdk}/libexec/android-sdk";
  GRADLE_OPTS = "-Dorg.gradle.daemon=false -Dorg.gradle.java.installations.paths=${jdk}";
}
