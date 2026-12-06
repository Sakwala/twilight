<!-- Thanks. One or two sentences on what this changes and the TV or emulator it was tried on is plenty. -->

**Tested on:** <!-- model, Android version and the build string the TV reports (Settings > About, or the
`getprop ro.build.display.id` value), or the emulator image; write "no TV - unit tests only" when no set was involved -->

### If this adds or changes a TV list
<!-- Lists are best sent upstream to cleanyourtv first; they reach this fork by merge. -->
- [ ] `examples/<brand>-<model>/debloat.txt`, header with model, Android version and firmware build
- [ ] Only packages I actually disabled and lived with; anything I had to re-enable is noted
- [ ] `examples/<brand>-<model>/tv.json` with the TV, OS, brand and notes; nothing changed outside my folder
- [ ] Nothing in the list uninstalls

### If this touches Twilight (`launcher/`)
- [ ] Kotlin and Android Views only; no new dependency, or the owner agreed to it in an issue
- [ ] Every screen I touched works with a TV remote; D-pad checked from every edge (Up, Down, Left, Right)
- [ ] If a screen's start-up path changed: started on an emulator, and said so above
- [ ] Screenshot attached for a visual change
- [ ] Anything TV-specific is in the TV's `config.json`, not in code
