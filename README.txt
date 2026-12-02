LYRICS OVERLAY (Minecraft 26.3, Fabric, client-only, Windows)

BUILD WITHOUT INSTALLING ANYTHING (GitHub):
 1. Make a free GitHub account, create a new repository, upload ALL files from this folder
    (keep the .github/workflows/build.yml file and folder structure).
 2. Open the "Actions" tab -> wait for "build" to finish (green check).
 3. Click the finished run -> download "lyricsoverlay-jar" -> unzip -> lyricsoverlay-1.0.0.jar

BUILD ON YOUR PC:
 Install JDK 25 and Gradle 9.6.0, open a terminal in this folder, run:  gradle build
 Jar: build\libs\lyricsoverlay-1.0.0.jar  (NOT the -sources jar)

INSTALL:
 Fabric Loader 0.20.1+ for 26.3, Fabric API 0.166.2+26.3, put both jars in .minecraft\mods.

USE:
 Play a song in the Spotify desktop app (or YouTube in a browser). Press K in game for settings. Lyrics float in the sky by default; use "Recenter sky lyrics" in the menu to move them in front of you.
