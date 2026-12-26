# ARC Volume Number

Shows your soundbar's volume inside the TV's own volume pill on Google TV, along with the live sound format from Sonos.

Some TVs show a volume number for their own speakers but not for a soundbar on HDMI ARC or eARC. This small app fills that gap.

<img src="docs/pill.png" width="200" alt="Volume pill showing 28, Dolby Atmos and the Sonos logo, with a soft glow">

## What it does

- Shows the volume as a number, a level, or both.
- Shows the sound format a Sonos soundbar is receiving, such as Dolby Atmos or DTS 5.1. Labels for plain stereo are optional.
- Shows an icon when Night Sound or Speech Enhancement is on.
- Spaces everything to suit what you've chosen to show.
- Lets you choose the icon at the bottom of the pill.
- Has four themes: Fill, Meter, Outline and Light. Fill, Meter and Outline come in ten colors, and Light can be reversed: press OK again for the next one.
- Can glow, in ten colors, or grow when the volume changes. The number can grow on its own too.
- Shows mute as a word, a red pill, a zero, or a crossed-out number, speaker or logo.

![The settings screen](docs/settings.png)

## What it works with

Built for and tested on one setup: a **Hisense U7 (100U75QG) with Android 14** and a **Sonos Arc Ultra** on eARC.

- It needs Android 13 or newer.
- The size and position of the pill match that Hisense. Other TVs draw theirs differently, so it probably won't line up.
- The volume number doesn't depend on Sonos, but the TV has to know the soundbar's volume.
- The sound format, Night Sound and Speech Enhancement need a Sonos soundbar on the same network.

## Adding another sound system

Only Sonos is supported so far. Each brand is one class that extends [`SoundSystem`](src/local/arcvolume/SoundSystem.java) and reports a name, a sound format and any sound modes. [`Sonos`](src/local/arcvolume/Sonos.java) is the example to follow. The volume, layout and settings don't need to change.

## Build

You need a JDK and the Android command-line tools, with `build-tools;34.0.0` and `platforms;android-35`. Set `ANDROID_HOME` if they aren't in Homebrew's usual place.

```bash
./build.sh
```

The first build makes a signing key, `signing.jks`. Keep it safe and private: Android only accepts updates signed with the same key.

## Install

1. On the TV, turn on Developer options and wireless debugging, then pair with `adb`.
2. Install the app:

   ```bash
   adb install -r arc-volume-number.apk
   ```

3. In the TV's Accessibility settings, turn on **ARC Volume Number**.
4. On a Hisense, also allow it under **Device Assistant > App Manager > Self-launched applications**. Otherwise it won't start after the TV restarts.
5. Turn wireless debugging off again.

## Privacy

- The app uses an accessibility service because that's the only way an ordinary app can draw above the volume pill. It reacts when the volume pill opens.
- It talks only to Sonos players on your home network, and only reads from them. Nothing is sent to the internet.

## Good to know

Sonos doesn't document the sound format value, so a Sonos update could break that part. Its meanings come from the [SoCo](https://github.com/SoCo/SoCo) project.

This is an unofficial personal project. It isn't affiliated with or endorsed by Sonos, Dolby, Hisense or Google. Their names and logos are trademarks of their owners.
