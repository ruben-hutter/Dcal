{
  description = "Dcal — self-contained Android calendar (Kotlin + Compose + CalDAV)";

  inputs = {
    nixpkgs.url = "github:NixOS/nixpkgs/nixos-unstable";
    flake-utils.url = "github:numtide/flake-utils";
  };

  outputs = { self, nixpkgs, flake-utils }:
    flake-utils.lib.eachDefaultSystem (system:
      let
        pkgs = import nixpkgs {
          inherit system;
          config = {
            allowUnfree = true;
            android_sdk.accept_license = true;
          };
        };

        # JDK with compiler (system openjdk is JRE-only on Fedora).
        jdk = pkgs.jdk21;

        # Common SDK builder — pass the list of packages you need.
        mkAndroidSdk = { includeEmulator ? false }:
          (pkgs.androidenv.composeAndroidPackages {
            # AGP 8.7 defaults to build-tools 34; we use 35 explicitly in
            # build.gradle.kts but include both so the read-only SDK has them.
            buildToolsVersions = [ "35.0.0" "34.0.0" ];
            platformVersions = [ "35" "34" ];
            includeNDK = false;
            inherit includeEmulator;
            includeSystemImages = includeEmulator;
            abiVersions = lib.optional includeEmulator "x86_64";
          }).androidsdk;

        inherit (pkgs) lib;

        # Common env vars wired into every dev shell variant.
        mkShell' = { androidSdk, extraPackages ? [ ] }: pkgs.mkShell {
          name = "dcal-dev";
          packages = [ jdk pkgs.gradle pkgs.git androidSdk ] ++ extraPackages;
          JAVA_HOME = "${jdk}";
          ANDROID_HOME = "${androidSdk}/libexec/android-sdk";
          ANDROID_SDK_ROOT = "${androidSdk}/libexec/android-sdk";
          # Tell Gradle which JDK to use regardless of what's on PATH.
          GRADLE_OPTS = "-Dorg.gradle.daemon=false -Dorg.gradle.java.installations.paths=${jdk}";
        };

      in
      {
        # Default: lightweight shell — JDK + Android SDK + gradle.
        # Enough to build APKs and run unit tests.
        devShells.default = mkShell' { androidSdk = mkAndroidSdk { }; };

        # Heavier variant: also pulls in the Android emulator + system image.
        # First-time eval will download ~1 GB.
        devShells.emulator = mkShell' {
          androidSdk = mkAndroidSdk { includeEmulator = true; };
        };

        # Variant that bundles Android Studio itself (use this if you don't
        # have AS installed system-wide).
        devShells.studio = mkShell' {
          androidSdk = mkAndroidSdk { };
          extraPackages = lib.optional (system == "x86_64-linux") pkgs.android-studio;
        };
      });
}
