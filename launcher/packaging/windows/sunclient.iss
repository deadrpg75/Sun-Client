; Sun Client installer (Inno Setup 6). Built from the folder that build.sh makes:
;   iscc /DAppVersion=0.6.1 /DSource="..\..\build\windows\Sun Client" /DOutDir="..\..\build\windows" sunclient.iss
; Per-user install (no admin prompt) into %LOCALAPPDATA%\Programs\Sun Client. Game data stays in %APPDATA%\SunClient
; and is kept on uninstall.
#ifndef AppVersion
  #define AppVersion "0.6.1"
#endif
#ifndef Source
  #define Source "..\..\build\windows\Sun Client"
#endif
#ifndef OutDir
  #define OutDir "..\..\build\windows"
#endif

[Setup]
AppId={{6F1C2A8E-5B7D-4E8A-9C1F-53554E434C49}
AppName=Sun Client
AppVersion={#AppVersion}
AppVerName=Sun Client {#AppVersion}
AppPublisher=Sun Client
DefaultDirName={autopf}\Sun Client
DefaultGroupName=Sun Client
DisableProgramGroupPage=yes
DisableDirPage=auto
PrivilegesRequired=lowest
PrivilegesRequiredOverridesAllowed=dialog
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
OutputDir={#OutDir}
OutputBaseFilename=SunClientSetup-{#AppVersion}
SetupIconFile={#OutDir}\sunclient.ico
UninstallDisplayIcon={app}\Sun Client.exe
UninstallDisplayName=Sun Client
Compression=lzma2/max
SolidCompression=yes
WizardStyle=modern
; the privacy policy, shown before anything is installed (build.sh makes the text from docs/PRIVACY.md)
InfoBeforeFile={#Source}\PRIVACY.txt
CloseApplications=yes
RestartApplications=no

[Tasks]
Name: "desktopicon"; Description: "{cm:CreateDesktopIcon}"; GroupDescription: "{cm:AdditionalIcons}"

[Files]
Source: "{#Source}\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs

[InstallDelete]
; a jlinked runtime from an older version must not mix with the new one
Type: filesandordirs; Name: "{app}\runtime"

[Icons]
Name: "{autoprograms}\Sun Client"; Filename: "{app}\Sun Client.exe"; AppUserModelID: "SunClient.Launcher"
Name: "{autodesktop}\Sun Client"; Filename: "{app}\Sun Client.exe"; AppUserModelID: "SunClient.Launcher"; Tasks: desktopicon

[Run]
Filename: "{app}\Sun Client.exe"; Description: "{cm:LaunchProgram,Sun Client}"; Flags: nowait postinstall skipifsilent
