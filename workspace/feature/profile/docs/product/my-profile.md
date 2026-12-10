# MY profile

- Status: Implemented; device/UI and live-server verification reserved for the user.
- Updated: 2026-11-30
- Source specification: repository-root `myprofile.md`, checked against the local iOS MyProfile
  sources and asset catalog. This document records Android behavior, not proof of backend responses.

## Presentation and navigation

`ProfileScreen` connects repository-backed `ProfileUiState` to the stateless `MyProfileContent`.
`ModifyProfileScreen` retains the legacy push destination using the same screen and a Back action.
The app owns edge-to-edge and status-bar icon contrast; the feature reports header contrast and
insets its controls below the runtime status bar. Scroll content accounts for the root bottom bar
or navigation inset. Content is centered and limited to 680 dp; edit forms to 600 dp (nickname 560).
Forms scroll with one IME owner. The profile uses the larger available pane at a separating hinge.
The favorite deck keeps three columns on the cover screen, unfolded display, and in split windows.
Each card shares the height required by the tallest front at the current font scale.

The colored header scrolls with the owner-verification menu and the MY tab’s settings button.
The pushed MY screen keeps a Back button above the list. The status-bar area uses its runtime
height and gains a white background at 80% opacity after scrolling.

The 112 dp avatar box starts 57 dp below the pane’s safe top. At default text size the guest
greeting and the member nickname use a 29 dp frame followed by a 32 dp secondary row.
An unresolved community profile reserves that row. A successful read with no academy name
shows the academy-entry button. The belt card overlaps the header by 71 dp, or 46.49 dp
when the entry button is visible. A wrapping guest greeting increases the header height
and moves the card down with it.
The 90 dp photo and camera strip scale together. Only the belt ring, rank bar and stripes rotate.
Tapping the photo or ring replays the 1.4 second motion, including the dashed guest ring. Members
also see it on first entry with a belt, on rank changes, and after dismissing a promotion.
System animation settings apply. The 26 dp camera strip has a separate 48 dp edit target.
Members with a belt can tap the empty background or use the TalkBack action to open the
pattern sheet. Plain, OSS hand, belt tip and wrap use the same tile geometry as the header and
public profile. Tiles repeat from the measured pane’s top-left, including the area behind the
belt card. Thumbnails scale the grid by half around their upper-center anchor. Applying a
change updates the background immediately with a 300 ms transition. A failed save restores
the repository value. Closing the sheet discards its draft. The sheet opens at 343 dp when
space permits and expands within the available pane.

The header uses the user API for the avatar/OWNER badge and the community profile, then session,
for the nickname. Nickname, academy, belt, favorite style, and competition actions open their
existing native edit flows. Guests skip profile requests and see Login and Settings actions.
Settings continues to use the existing settings feature; this change does not alter its notification
persistence or legal/account flows.

The belt card shows a placeholder during the initial community read and a Retry button if it fails.
A cached profile keeps its card during refresh. The empty card uses the blue belt PNG and offers
Register to members or Login to guests. A registered row opens the belt editor from anywhere in
the row. It draws the rank and stripes, including a red bar for black belts. A missing stripe shows
only the rank name. An explicit zero adds “무그랄”. Confirming the saved rank and stripe closes the
editor without issuing an update.

The avatar, style illustrations, and medal vectors use iOS catalog assets at their declared
densities. The unregistered state depends only on favorite styles
and competitions, independently of belt, academy, and best styles. The populated state shows
competition records before three favorite cards. A populated deck opens on its first tap. Tapping an
open card edits its category. When only competitions exist, the three empty cards start face up.
Motion begins at the rightmost card for the spread and the leftmost for the flip. A hint lifts the
last card until the first deliberate opening. Disabling system animation snaps the deck into place.
The empty MY layout shows four decorative cards and offers registration to signed-in users.

## Reads and saves

Community and user profile reads run independently on entry and resume. Partial failure preserves
successful data. Community load failure shows only the belt card's Retry (no toast); a failed
background refresh silently preserves existing content.
Profile saves and photo upload/delete run as separate jobs, so belt or competition edits stay
available while a photo uploads. Edit actions stay enabled: during a profile save or the initial
read they show '아직 처리 중이에요…', without a loaded profile '프로필 정보를 불러오지 못했어요', and
the avatar shows '사진을 바꾸는 중이에요…' during photo work. A MY pushed from community keeps its
Back enabled and shows the in-progress toast instead of leaving while either job runs.
Repository reads and community mutations are serialized. Session generation invalidates pending
cache writes and queued work after an account changes. Nickname changes invalidate older profile
reads. The repository remains the shared community source of truth for every editor.

Belt saves use `BELT`, without prompting for gender or weight. Other sections retain gender, weight,
visibility, best styles, and owner teaching data. Academy deletion sends an empty string. Favorite
selection may be cleared; its edited JSON key is explicitly null. Style registration saves position,
technique, and submission separately; Skip leaves previously saved steps intact and names the saved
categories ('포지션 · 기술을 저장했어요'), or closes silently when none are saved. An unchanged edit
closes without saving or a toast, and registration ending with all three 'none' closes silently. A failed save keeps
the editor and its draft. Nickname edit checks the exact 2–12 character Hangul/ASCII-letter/digit
input, then requires a second tap to save the same checked value. Stale checks are canceled/discarded.

The belt sheet presents independent, center-snapping wheels in descending rank and stripe order.
Tapping a visible row selects it immediately. Each rank has a belt drawing with no stripes.
At standard text size the sheet uses a 24 dp handle area, a 48 dp title, a 181 dp picker area
and an 83 dp confirmation area. Larger text increases row height. When the labels cannot fit
side by side the wheels stack in a scrolling body. A separating or occluding hinge bounds
the sheet to one pane. The editor restores draft rank and stripe keys across window changes.
Missing values initially select white and zero. Only Confirm delivers the two values to MY.

After the sheet closes, a successful belt save compares the returned profile with the profile
before the edit. A higher rank, or more stripes at the same rank, opens a full-screen celebration
once. A missing stripe counts as zero for this comparison. First registration and downward edits
show their usual completion toast. Refreshing the profile cannot trigger a celebration.
The portrait ring shows the transition and bursts once with belt-colored confetti. With system
animations disabled it opens on the final ring. The close button returns to MY.

## Competitions

The UI retains original division indices, even for equal-valued records. Year and normalized name
group divisions for display, with pin status and highest belt at group level. Wire grouping instead
uses year and the trimmed original name; nested `competitions[].divisions` is the current contract.
The old flat `competitionInfoList` is accepted only as a read fallback.

Add proceeds through result, name/autocomplete, year, division, server save, and completion. Adding
another division fixes the tournament name/year and reuses the last division's uniform/belt.
Editing replaces one original division; editor deletion removes one division. Group deletion asks
for confirmation and removes every division in that display group ('… 기록이 삭제돼요.' for a single
division). The final deletion sends `[]`. A failed deletion, or one whose record changed elsewhere,
shows '삭제하지 못했어요. 다시 시도해 주세요'; pin and order use the save-failure text instead.
Autocomplete (`GET api/competitions/autocomplete`) is debounced/cancelable; a suggestion shows its
year after the name unless the name already contains it, and choosing it preselects that year.
Editing the selected name/year clears the linked tournament ID. Search failure is silent and typed
names still save. Saving a new division linked to a registered tournament also sends
`COMPETITION_RECORD_SAVED` with that ID to open WebViews (MY and web entry alike), after the
repository's `PROFILE_UPDATED`, so the web result banner for that tournament closes at once.
Unlimited weight and absolute are exclusive; legacy OVER kilograms survive unrelated edits.
Weight input keeps digits only (three integer digits, one decimal; a comma is a decimal point) and
prefilled weights drop a zero fraction ("76", "82.5"). Division text joins uniform and weight with a
space ("도복 -76kg") and separates a belt with " · " ("퍼플 · 노기 -76kg").
The completion step keeps the header title ("대회 정보 추가") without back/cancel, lists a tournament
title line ("2026 서울 오픈", shown once per tournament) followed by one "division medal" line per
saved division, and offers a tinted "+ 부문 추가" above Done. Belt-colored paper confetti keeps falling
while the step is visible and resumed; with system animations disabled it is not drawn.
The division-belt wheel covers the editor, header included, with a translucent plate titled
"출전 벨트" (the editor behind it blurs on Android 12+).

Tapping a division opens its action sheet. Options scroll independently of Cancel on short windows.
Up to three tournament groups may be pinned. Reorder is available in the sheet when a block contains
at least two groups. Its ≡ handle drags immediately (no long press) and, with accessibility actions,
moves groups within the same pin block; the rest of a row scrolls the screen. Pinned rows use a bold
name without a pin icon, multi-division rows show a small chevron beside the detail line, tappable
rows end with ›, and Cancel/Done are small neutral/primary buttons.
Cancel discards the draft. Done updates the changed blocks. Competition mutations fetch the latest
profile, apply the change and post the complete list under the repository mutex.
A failed order save reveals the unchanged repository snapshot. Refresh reconciles current rows with
the draft. Medal totals come from the server rather than recounting local records.

## Images and verification

The system Photo Picker requires no storage permission. Camera capture uses an app FileProvider URI
and requests camera permission only when selected. For both avatar and instructor verification photos,
denial closes the sheet without a toast. Once the sheet closes, show the app settings alert
only if Android returns false from `shouldShowRequestPermissionRationale`.
Avatar selection opens a square crop with drag,
zoom, and accessible position sliders. Cache URI/crop coordinates survive recreation; bounded bitmap
decode and JPEG processing run off the main thread. Uploads are limited to 1024 px (avatar) or
2560 px (verification), JPEG quality 85. Verification bypasses crop to preserve the document.

Image work completes signing, anonymous ImageKit upload, server registration, and account linking
before success. Image IDs are Long. Profile deletion calls the server, restoring the prior avatar
on failure. After cropping, the local preview covers the remote photo. Linking completion removes the busy
indicator. The matching remote photo becoming available or a subsequent successful user-profile
refresh clears the preview. An upload failure restores the server photo. Duplicate image writes
are blocked. Verification uses NONE/PENDING/REJECTED/APPROVED sheets, records PENDING after successful
submission, and blocks input/Back while uploading. An OWNER with no verification history sees the
approved sheet; ADMIN alone does not receive the badge.

Choosing a verification photo opens an uncropped preview. Only confirming the preview submits
the document, including when replacing a pending or rejected application. A successful owner
request updates the displayed document and submission time immediately. Pending dates use Seoul
time. Approved members can email support or copy the address when no mail app is available.

Community activity pushes the shared web stack at `/community/me`, using the configured origin and
session coordinator. Closing its initial subview returns to MY; nested subviews retain normal stack
and guard/history behavior. No separate token cache or production domain is introduced.

## Verification

- `./gradlew :app:assembleDebug --no-daemon`: final build passed on 2026-11-10 (11 seconds).
- `git diff --check`: passed.
- Architecture scan: blocked by the existing DTO import in `feature/setting/.../SettingViewModel.kt`
  (`UpdateNoticeSettingRequest`), also present at HEAD before this change.
- No UI, screenshot, emulator, unit, or live-server tests run, per the requested build-only scope.
- Device acceptance remains with the user: compact/landscape, foldable/tablet resizing, large fonts,
  IME, camera/picker cancellation, nested web Back, save failures, and server null-clearing behavior.

### MY header (2026-11-30)

The reference layouts and ring timing are recorded in `MyProfileHeader-Android/MyProfileHeader.md`
and `ProfileImageView-Android.md`. The final `:app:assembleDebug` build passed.
Fold posture changes, visual spacing, playback, and server save/rollback remain for device review.

### Navigation serializer fix (2026-11-10)

The initial implementation declared serializable destinations in nickname/profile without applying
the serialization compiler plugin to those feature modules. A successful APK build did not prove
serializer generation; NavHost registration could fail at app startup. Both modules now apply
`libs.plugins.kotlin.serialization` and declare the serialization runtime explicitly.

Verification after this fix: `:app:assembleDebug` passed (24 seconds). A temporary JVM smoke check
used KClass-based serializer lookup and JSON round trips for EditNicknameDestination,
CompetitionEditorDestination (default and populated arguments), and ProfileCommunityDestination;
all passed. Bytecode inspection confirmed generated serializer methods, and the APK contains the
generated nickname/competition serializer classes. No device launch or UI test was performed.
The architecture scan still reports the separate, pre-existing SettingViewModel DTO import.

### Style editor UI restoration (2026-11-10)

By user request, ModifyMyStyleScreen restores the original Android presentation: best/favorite
segmented tabs, original card artwork and descriptions, DraggableFlipCard front/back, mini-card
selector, translucent header, and gradient-backed bottom action. Short windows scroll the card;
expanded widths remain bounded and large fonts allow the tabs/footer to grow.

The screen signature and existing category navigation are unchanged. The current ViewModel state,
repository commands, success events, retry, and per-category registration remain in use. Completing
the Best tab opens Favorite locally; completing Favorite saves that category once. Best values are
sent only when explicitly edited, preserving untouched server values. Re-tapping a selected favorite
still clears it. Both selections and the active tab survive recreation; failed saves retain drafts.
Skip exits without saving the current draft. Registration advances position → technique → submission
after successful saves, while individual-category editing closes after one successful save.

Verification: `./gradlew :app:assembleDebug --no-daemon` passed (30 seconds); `git diff --check`
passed. UI/device/screenshot tests were not performed, as requested. The architecture scan continues
to report the existing SettingViewModel DTO import, unrelated to this restoration.


### Favorite style deck (2026-11-26)

The deck follows the iOS card geometry, flip timing and belt-specific artwork. Android keeps the
existing 680 dp profile column limit and grows the cards when scaled text requires more height.
Pretendard uses the existing Android type family. CookieRun Black and the belt tones live in
`:core:ui`. The initial Android camera distance is 2.5 times the measured card width.

The app debug build passed. All 104 drawable files match the supplied references, including the
12 existing decoration files. The architecture scan still reports the pre-existing data DTO
import in SettingViewModel. Device interaction, perspective and visual comparisons await user review.

사진 변경이나 삭제가 U0017로 거절되면 기존 사진을 다시 표시한다. 닉네임과 사진은 같은 제한 안내를 쓰며, 종료 시각이 있으면 서울 시각으로 분까지 표시한다. 정각에는 분을 생략한다.
