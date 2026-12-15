# Security

communis keeps people's private journals, so security reports are very welcome.

## Reporting a vulnerability

Please report it privately through GitHub:
**[Report a vulnerability](https://github.com/AkileshD/communis/security/advisories/new)** (Security tab →
Report a vulnerability). Only the maintainer sees it.

Please don't open a public issue for a security problem, and **never include anyone's journal content or a
backup file** in a report. A description of the steps, and a made-up example entry if one is needed, is enough.

You can expect an answer within a week. Fixes go out as a new release; the advisory is published once people
have had a chance to update.

## Supported versions

Only the latest release gets security fixes. Updates install over the old version and keep the journal (see
the [README](README.md#updating)).

## What counts

For example: any way for another app, a website or a nearby person to read or change a journal; the app lock
being bypassed; a backup file that can be read without its password; a crafted backup, picture or audio file
that crashes the app or does something it shouldn't; network traffic beyond the update check described in
[PRIVACY.md](PRIVACY.md); a release APK that doesn't carry the certificate in the README.

Out of scope: a phone that is rooted or already compromised, someone who knows the phone's PIN, and backup
passwords that are easy to guess.
