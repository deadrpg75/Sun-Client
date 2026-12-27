# Code signing policy

> Sun Client's Windows releases are not signed yet. This policy applies from the first signed release.

Free code signing provided by [SignPath.io](https://about.signpath.io), certificate by
[SignPath Foundation](https://signpath.org).

## What is signed
- `Sun Client.exe` in `SunClient-<version>-windows-x64.zip`. Windows shows **SignPath Foundation** as its publisher.
- Only Sun Client's own program is signed with this certificate. The bundled Java runtime comes from Eclipse Temurin.
- Minecraft, mods and other files that the launcher downloads later are not covered by this signature.

## How a release is signed
1. A version tag in [this repository](https://github.com/deadrpg75/Sun-Client) starts the
   [Windows build](../.github/workflows/windows.yml) on GitHub's own runners.
2. The build sends the unsigned program to SignPath, which checks that it came from this repository.
3. An approver checks the request and approves it by hand. Every release needs its own approval.
4. The build puts the signed program into the Windows zip and writes the zip's SHA-256 file.

Programs built on a personal computer are never signed with this certificate.

## Team
| Role | Who |
|---|---|
| Authors (may change the code) | [deadrpg75](https://github.com/deadrpg75) |
| Reviewers (check changes from everyone else) | [deadrpg75](https://github.com/deadrpg75) |
| Approvers (approve each signing request) | [deadrpg75](https://github.com/deadrpg75) |

Everyone with a role uses multi-factor authentication for both GitHub and SignPath.

## Privacy
See the [privacy policy](PRIVACY.md) for what Sun Client sends, to whom, and how to turn it off.

## Removing Sun Client
- Zip: close Sun Client and delete its folder.
- Installer: Windows Settings → Apps → Sun Client → Uninstall.
- Desktop icons you made in the launcher can be deleted like any other icon.
- Worlds, instances and settings stay in `%APPDATA%\SunClient`. Delete that folder too if you don't want to keep them.

## Reporting a problem
If a signed file looks wrong or behaves unexpectedly, open an
[issue](https://github.com/deadrpg75/Sun-Client/issues) with the version and where you downloaded it.
