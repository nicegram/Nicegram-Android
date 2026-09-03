# Nicegram for Android

Nicegram for Android is an independent Telegram client built from the
[Telegram for Android](https://github.com/DrKLO/Telegram) codebase. It preserves
Telegram account and chat compatibility while adding Nicegram account management,
privacy, productivity, translation, media, AI, and wallet integration surfaces.

- Product: [nicegram.me](https://nicegram.me)
- Install: [Google Play](https://play.google.com/store/apps/details?id=app.nicegram)
- APK: [latest public release](https://github.com/nicegram/Nicegram-Android/releases/latest/download/app.apk)
- User documentation: [Nicegram Help Center](https://wiki.nicegram.me)
- Upstream: [Telegram for Android](https://github.com/DrKLO/Telegram)

Nicegram is not affiliated with Telegram.

## Nicegram additions visible in this repository

The public host project includes or integrates:

- higher multi-account limits and account import/export entry points;
- Double Bottom and hidden chats;
- per-account quick replies;
- voice-input, transcription, and translation helpers;
- extra profile, message, folder, camera, and gallery controls;
- forward-as-copy and round-video actions;
- Nicegram deep links through `nicegram.me`;
- entry points for AI, billing, wallet, dApps, placements, and account-session tools.

Several product domains are supplied through a separate composite build or backend
service. Public host code does not prove that each feature is generally available.
See the [platform matrix](https://wiki.nicegram.me/getting-started/availability)
before describing a feature as shipped.

## Requirements

The versions currently declared by the project are:

- Android Studio 2025.1.4
- Android NDK 27.2.12479018
- Android SDK 36
- minimum Android API 24
- target Android API 36

## Get the code

```bash
git clone --recursive --shallow-submodules \
  https://github.com/nicegram/Nicegram-Android.git
cd Nicegram-Android
```

Open the repository root in Android Studio. Do not reuse the checked-in dummy or
example credentials for a release. Create your own Telegram API ID, signing key,
Firebase project, and application identity as required by the build variant.

Some Nicegram feature modules referenced by the settings file are not part of the
public checkout. A complete production build can therefore require Nicegram-private
dependencies and configuration.

## Telegram API and security

- [Obtaining an API ID](https://core.telegram.org/api/obtaining_api_id)
- [Telegram API documentation](https://core.telegram.org/api)
- [MTProto documentation](https://core.telegram.org/mtproto)
- [Security guidelines](https://core.telegram.org/mtproto/security_guidelines)

## Licensing and trademarks

Follow the license files in this repository and the upstream Telegram requirements.
Do not publish an application using Nicegram or Telegram names, credentials, logos,
or signing assets without the relevant permission.
