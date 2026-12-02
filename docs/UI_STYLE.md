# ITSECQ report-inspired Android interface

Palette: navy #083B5C, report blue #006891, ink #182635, secondary text #43586B, paper background #F0F5F8 and white panels. Main worksheet groups are numbered: tools/audits, identification/domain, infrastructure, individual assets, technical evidence, security controls, results/reports. Section titles use white on navy, with a blue rule. Categories and controls use separate light panels, bold labels, readable fields and status selectors. Main actions are arranged in three columns at normal font scale; two or one for large text/narrow screens. Primary actions are dark navy; secondary actions light blue; destructive actions muted red. Buttons retain text labels, minimum 64dp height, wrapped text, ripple/disabled styling and existing callbacks. System bars and native dialogs use a shared theme; form helpers and risk dialog adopt the palette. No change to audit logic, snapshot format, authorization requirements or existing approved logo. No new dependencies or media.

Test on Android 8 and 13–35, portrait/landscape/tablet, normal and large font scales, all ten languages including RTL, TalkBack headings, disabled HTTPS button, keyboard/system insets, spinner expansion and long translated labels, all existing dialogs and flows. Build validation is separate from visual testing on real devices.

## Compatibility patch (v0.1.18-alpha)
Android API 26 retains a navy navigation bar with system light icons. API 27+ uses the light paper navigation bar with dark icons through a version-qualified theme. The base theme no longer declares windowLightNavigationBar. Lint remains enabled; minSdk stays 26. No worksheet, branding or data changes.

## Report numbering (v0.1.20-alpha)
The final Results and reports heading follows the control numbering: number of controls + 1 (currently 31). The preceding six section headers remain unchanged. No change to the control set, report contents or saved audit format.
