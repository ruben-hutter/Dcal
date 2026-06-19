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
          # Reproducible headless toolchain: JDK + Gradle.
          #
          # `pass` and `git` are intentionally NOT provided here:
          #   - `pass` shells out to ssh for git-backed store operations,
          #     and Nix's openssh collides with Fedora's system
          #     crypto-policies (GSSAPIKexAlgorithms). Since `pass` already
          #     depends on host state (the user's GPG keyring) the flake
          #     cannot provide, it is a host prerequisite alongside GPG.
          #   - `git` is already required to clone this repo in the first
          #     place, is not shelled out to by the build, and pinning it
          #     adds zero reproducibility benefit (host versions match
          #     nixpkgs at time of writing).
          # See README §Secrets and §Prerequisites.
          packages = [ jdk pkgs.gradle ];
          JAVA_HOME = "${jdk}";
          # Pin the JDK Gradle uses regardless of what's on PATH.
          GRADLE_OPTS = "-Dorg.gradle.daemon=false -Dorg.gradle.java.installations.paths=${jdk}";
        };
      });
}
