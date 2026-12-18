# Changelog

All notable changes to SvagaTV are documented here. Release notes for each version are in
`docs/release-notes/<version>.md`.

## [Unreleased]

### Added
- VoDs play the original sound in parts Twitch muted for copyrighted audio, when Twitch still
  keeps it (fMP4 recordings). The seek bar shows muted parts in red and restored ones in
  green. Both can be turned off separately in player settings, section "Muted VOD sound".

### Changed
- The Russian translation covers the text that was still in English: settings sections and
  their descriptions, player gestures, clips, live rewind, Spoiler Shield, Google Cast,
  device sign-in and update installation.

## [0.1.0] - 2026-11-29

First SvagaTV beta: a Twitch client for Android with Svaga+ integration, forked from
ThystTV and Xtra.

### Added
- Svaga+ name styles, custom badges, Svaga+ sign-in through Twitch, the viewer hub with a
  name style preview, and social rating votes from the chat user card.
- Twitch-style chat: predictions with channel point bets, polls with extra channel point
  votes, channel point rewards including "Highlight my message", every user notice type,
  chat mode change notices, shared chat with source channel avatars, and backfill of
  messages missed while reconnecting.
- Vertical player with the streamer panel, live rewind with a "Go live" button, and a
  video stats overlay with latency to the broadcaster that only uses the free space.
- Twitch-style interface, the Svaga+ launcher icon, pinned/live/offline followed channel
  sections, a pulsing live dot and stream uptime.

### Changed
- App ID `com.olesha.entertainment.svagatv`, version 0.1.0 (code 19).
- Updates come from `NekitTOP4IK/svagatv` releases, and the automatic update check is on by
  default (weekly; can be turned off in update settings).
