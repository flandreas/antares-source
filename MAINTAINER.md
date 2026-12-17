# Maintainer documentation

## Publishing Jabbah Core

See [Publishing Jabbah Core](doc/publishing.md) for GitHub Packages token setup,
local validation, and publishing release candidates. The `libraryVersion`
property controls the Maven version independently of the desktop installer version.

## Releasing

### Preparation

Make sure that all changes from older release branches or feature branches have been merged to the master.

Clean and build the release.

Increment the current release number and update it at the following
locations:

> **_TODO:_** The release number should exist at only one single place.

- `gradle.properties`
    - version_project
    - libraryVersion
- `antares/shared/rsc/codeVersion.txt`
- `antares/shared/rsc/dataVersion.txt` (if persistent data structures have changed)
- `Info.plist`
- `io.antarescircuit.antares.AbstractAntaresAppJs` CODE_VERSION and DATA_VERSION (also used by the web editor)
- `antares-web/package.json` version

Commit and push to remote repository.

Tag the release and push it to the remote repository:

* `git tag -a v<version> -m "my version <version>"`
* `git push origin --tags`

### Build Installers

- On a macOS machine
    - `gradlew clean :antares-ui:distributeMac`
    - Wait for notarization success mail from Apple (or check manually using `xcrun notarytool 
    info --apple-id xxx --team-id xxx --password xxx SUBMISSION_ID`)
    - In case of notarization fails: Fetch notary log using `xcrun notarytool log --apple-id xxx --team-id xxx 
    --password xxx SUBMISSION_ID`
    - Apply the notarization to the macOS package by executing `gradlew stapleMacNotarization`
    - Collect the macOS package `build/antares/distributions/Antares-<version>.dmg`
    - Collect the Java .jar file `build/antares/libs/antares-<version>-all.jar`
- On a Windows machine (after pulling changes from remote repository)
    - `gradlew clean :antares-ui:distributeWindows`
    - `cd Desktop`
    - Signing doesn't yet work from within gradle (permissions?), so call it manually:
        - `C:\"Program Files (x86)"\"Windows Kits"\10\bin\x64\signtool sign /fd SHA256 /f 
      AndreasFleischmann.pfx /t http://timestamp.digicert.com 
      C:\Users\Andreas\Documents\antares\distributions\Antares-1.0.0.msi`
    - Verify signature: `C:\"Program Files (x86)"\"Windows Kits"\10\bin\x64\signtool verify /pa C:\Users\Andreas\Documents\antares\distributions\Antares-1.0.0.msi`
    - Collect the Windows package `build/antares/distributions/Antares-<version>.msi`
- On a Linux machine (after pulling changes from remote repository)
    - `gradlew clean :antares-ui:distributeLinux`
    - Collect the Linux package `build/antares/distributions/antares-<version>.rpm`
    - Install with `sudo alien -i <name of the package>`
    - The installed app is found in `/opt/antares/bin/Antares`

Install the releases and do some smoke testing.

### Build User Manual

The asciidoc source files are copied to the website source and processed there by jekyll.

* Create a ZIP file of `doc/usermanual/english`: english.zip
* Create a ZIP file of `doc/images/user-manual`: user-manual.zip

### Build examples

* Export all sample projects from the project dialog in Antares.

## Deploying

Deployment is done by pushing all artifacts to git@github.com:flandreas/antares.git.

### Assets (Installers and examples)

* Create a new release in the github project, e.g. "Release 0.3.0"
* Upload the three installers as attachments to the release
* Upload antares-<version>-all.jar as attachment to the release
* Upload the example projects (zip) as attachments to the release
    * Make sure that download buttons in example pages reference the correctly versioned URL
* Save as "draft"

### Website

#### User Manual

* Unpack english.zip in directory `user-manual`
* Unpack user-manual.zip in directory `assets/images`

#### Releases page

* Update file "version.txt" used by check for newest version
* Update file "remote.properties" used by check for newest version
* Add new release page and list all closed issues
* Add the new release page in `_data/navigation.yml`
* Reference the new release packages in `quick-start.md`
* Reference the new release page in `index.md`
* New blog page with release announcement

Build the website locally using `bundle exec jekyll serve` and test it by browsing http://127.0.0.1:4000/.

Commit, push and tag the website repo with release version (e.g. "v0.4.0"). After that, the "Release" on the GitHub project can be released using the committed tag.

### Deployment test

Delete your local release, download the new release from the website, download a sample project
, import it, and do some smoke testing.

### Installation

On Linux/Ubuntu, the .rpm package is installed as follows:

`sudo alien -i <name of package>.rpm`

Installation takes a while. Antares is installed in `/opt/antares`. Start it in a shell with
`/opt/antares/bin/Antares`. The user's application directory is `/home/<user>/Antares`.
