{
  description = "Dcal — self-contained Android calendar (Kotlin + Compose + CalDAV)";

  inputs = {
    nixpkgs.url = "github:NixOS/nixpkgs/nixos-unstable";
    flake-utils.url = "github:numtide/flake-utils";
  };

  outputs = { self, nixpkgs, flake-utils }:
    flake-utils.lib.eachDefaultSystem (system:
      let
        pkgs = import nixpkgs { inherit system; };

        # JDK with compiler (system openjdk is JRE-only on Fedora).
        jdk = pkgs.jdk21;
      in
      {
        # Reproducible headless toolchain: JDK + Gradle + git.
        #
        # The Android SDK is NOT provided by Nix. Android Studio owns the SDK
        # at ~/Android/Sdk (see local.properties `sdk.dir`); CLI gradle uses the
        # same one. ANDROID_HOME / ANDROID_SDK_ROOT are exported from .envrc to
        # point there, so AS-builds and CLI-builds share a single SDK + AVDs.
        devShells.default = pkgs.mkShell {
          name = "dcal-dev";
          # pass: pull dev-only secrets at runtime via GPG, replacing
          # .envrc.local. See .envrc for the lookup convention and the
          # README for one-time `pass init` / `pass insert` setup.
          packages = [ jdk pkgs.gradle pkgs.git pkgs.pass ];
          JAVA_HOME = "${jdk}";
          # Pin the JDK Gradle uses regardless of what's on PATH.
          GRADLE_OPTS = "-Dorg.gradle.daemon=false -Dorg.gradle.java.installations.paths=${jdk}";
        };
      });
}
