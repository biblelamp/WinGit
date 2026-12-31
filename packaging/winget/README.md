# winget manifests

Manifests for the [Windows Package Manager](https://learn.microsoft.com/windows/package-manager/)
community repository [microsoft/winget-pkgs](https://github.com/microsoft/winget-pkgs).
The folder layout under `manifests/` mirrors that repository.

Package identifier: `biblelamp.WinGit`. Users install with:

```
winget install biblelamp.WinGit
```

Git for Windows (`Git.Git`) is declared as a dependency, so winget installs it too.

Status: accepted. The first version, 0.7.0, was merged on 2026-12-31
([microsoft/winget-pkgs#485794](https://github.com/microsoft/winget-pkgs/pull/485794));
every later version needs its own pull request. Published manifests:
[manifests/b/biblelamp/WinGit](https://github.com/microsoft/winget-pkgs/tree/master/manifests/b/biblelamp/WinGit).

The community repository requires `ManifestVersion` 1.12 or newer (these use 1.28.0) and, because
WinGit handles credentials and repository data, a `PrivacyUrl` (policy 1.5.1): https://wgit.cz/privacy/.

## Values taken from the MSI

- `InstallerSha256`: SHA-256 of the released `.msi` (`Get-FileHash <file>`).
- `ProductCode`: changes with every version. jpackage derives it as the name-based (MD5) UUID of
  `ProductCode/WinGit project/WinGit/<version>`, so it can be computed without the MSI:
  `python -c "import uuid,hashlib,sys;h=bytearray(hashlib.md5(('ProductCode/WinGit project/WinGit/'+sys.argv[1]).encode()).digest());h[6]=h[6]&15|48;h[8]=h[8]&63|128;print(str(uuid.UUID(bytes=bytes(h))).upper())" 0.7.0`
  (gives `BEF4477D-EDCB-3170-8F09-A06B5B283C44`).
- `UpgradeCode`: stays `{C2BC337B-F209-368E-89BE-C09FDD88B583}` as long as `--vendor` and `--name`
  in `app/pom.xml` do not change. Changing them would break upgrades of installed copies.

## Checking a new version locally

```
winget validate --manifest packaging\winget\manifests\b\biblelamp\WinGit\<version>
```

A test install from local files needs `winget settings --enable LocalManifestFiles` (admin) and then
`winget install --manifest <folder>`.

## Submitting a new version

1. Rename the version folder here (`git mv <old> <new>`) and update in all five files `PackageVersion`;
   in the installer manifest also `InstallerUrl`, `InstallerSha256`, both `ProductCode` values and
   `ReleaseDate`; in the en-US manifest `ReleaseNotesUrl`. The SHA-256 is also shown by
   `gh release view v<version> --json assets` (the `digest` of the `.msi`).
2. Run `winget validate` (above).
3. In the fork `biblelamp/winget-pkgs`, sync with upstream, create a branch, add
   `manifests/b/biblelamp/WinGit/<version>/` (older version folders stay) and open a pull request
   titled `New version: biblelamp.WinGit version <version>`.
4. Wait for the automated validation and a moderator.
