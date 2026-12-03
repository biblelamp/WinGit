# Snap Store

Snap package of WinGit, snap name `wingit`, **classic** confinement.

> **On hold (December 2026).** The name `wingit` is registered and revision 0.5.2 was uploaded,
> but the store grants classic confinement only to vetted publishers: organizations, long-standing
> well-known projects or trusted groups, with no exceptions for classic (see "Publisher vetting"
> in https://snapcraft.io/docs/reference/administration/process-for-aliases-auto-connections-and-tracks/).
> WinGit does not qualify yet, so no classic request was filed and the `snap` job was removed from
> `release.yml`. To resume: either wait until the project qualifies and restore the job (git
> history of `release.yml`, release v0.5.2), or rework the snap for strict confinement (bundled
> git, manually connected `removable-media` / `ssh-keys`). The steps below describe the classic
> setup.

| File | Purpose |
|---|---|
| `snapcraft.yaml` | Snap definition: the portable Linux app image (own Java runtime) packed as a snap |
| `wingit.desktop` | Menu entry |

The snap runs the system `git` (as the DEB/RPM do), so classic confinement is needed: a strict
snap cannot reach `~/.gitconfig`, `~/.ssh`, credential helpers or repositories outside home.

## How it is built

`.github/workflows/release.yml`, job `snap`: takes `WinGit-<version>-linux-x64.tar.gz` from the
`linux` job, puts it next to `snapcraft.yaml`, `wingit.desktop` and the icon, sets the version
and builds with snapcraft. The `.snap` is always uploaded as the workflow artifact
`WinGit-<version>-snap`. For a pushed tag with the secret `SNAPCRAFT_STORE_CREDENTIALS` set it
also goes to the store: `vX.Y.Z` → `stable`, `vX.Y.Z-suffix` → `beta`.

To try a build: Actions → **Release** → **Run workflow**, download `WinGit-<version>-snap`,
then on Linux:

```
sudo snap install --classic --dangerous wingit_*.snap
wingit
```

## One-time setup

All on Linux with snapcraft (`sudo snap install snapcraft --classic`); on Windows, Ubuntu in WSL works.
The store website cannot create CI credentials, only `snapcraft export-login` can.

1. Reserve the name:
   ```
   snapcraft login
   snapcraft register wingit
   ```
2. Ask for classic confinement: a new topic in the forum category **store-requests →
   classic-confinement**, https://forum.snapcraft.io/c/store-requests/classic-confinement/26
   (text below). Until it is approved the store keeps uploads
   in manual review and the `snap` job's upload step fails; the rest of the release is
   not affected.
3. Credentials for CI (upload only to this snap, valid for a year):
   ```
   snapcraft export-login --snaps=wingit --acls=package_access,package_push,package_update,package_release --expires=2027-12-31T00:00:00 wingit-store-credentials.txt
   ```
   GitHub → repository → Settings → Secrets and variables → Actions → New repository secret:
   name `SNAPCRAFT_STORE_CREDENTIALS`, value: the whole content of the file. Delete the file
   afterwards. Renew the secret before it expires.
4. Store listing (snapcraft.io → My snaps → wingit → Listing): screenshot
   (https://wgit.cz/assets/screenshot.png), category Development, contact links. The summary,
   description and icon come from `snapcraft.yaml` with every upload.

### Classic confinement request

Title: `Classic confinement request for wingit`

> Hello, I would like to request classic confinement for the snap **wingit**.
>
> WinGit is an open-source (Apache-2.0) desktop Git client: https://wgit.cz/,
> source https://github.com/biblelamp/WinGit.
>
> It falls into the supported category of **IDEs / development tools**. Like other Git GUIs it
> has to:
> - run the user's system `git` and its configuration (`~/.gitconfig`, `includeIf`, hooks,
>   Git LFS, custom merge/diff tools);
> - use SSH keys and agents (`~/.ssh`, ssh-agent, Pageant-style agents) and credential helpers
>   such as Git Credential Manager;
> - open repositories anywhere on the file system, not only in the home directory;
> - launch the user's external editors and diff tools.
>
> Strict confinement with `home`, `ssh-keys` and `personal-files` would still block hooks,
> credential helpers, external tools and repositories outside home, so the app would not work
> the way users expect.

## For every release

Nothing to do: the tag build uploads the snap. Promote a beta to stable on snapcraft.io
(Releases) or with `snapcraft release wingit <revision> stable`.
