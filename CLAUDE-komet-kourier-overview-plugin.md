# komet-kourier-overview-plugin — Project Notes

<!-- This file is for hand-authored, project-specific information.
     It is created by ws:scaffold-init but never overwritten.
     Commit this file to git. -->

## Architecture

`KourierOverviewCard` shows `OverviewView`, which shows an `Overview`. `OverviewReading` makes one
every five minutes, from what a `StationReader` reads of each station through the station's command.

- `model` has no JavaFX and no knowledge base in it: what stations answer, and what is worked out
  from that. Every number on the screen comes from `Overview`.
- `Wait.of` turns a kourier's trail into waits, each for the services, for a person, or for nobody
  (`Stage.For`). `Wait.Start` says what is known of the time a wait began.
- `Choice.of` turns it into what persons answered. Whether the process has a way for an answer is
  read from the process text the station gives (`ProcessText`), so a choice the process comes to
  name is no longer told as a change to it, with no change here.
- `Tracked.of` takes the copies of several stations together. Each kourier is in exactly one `Place`.
  Only one copy's way is used (`Tracked.telling`). While the kourier is not decided it is a fullest one's:
  a shorter copy's ends too early. Once any copy is decided it is a decided one's: the copy that is marked
  done, or else the one at the station where the person answered last, and no other stands in for that one.
- `StationReading.Gaps` says which ways are missing and why. `OverviewReading` keeps the last reading in
  which each station told its kouriers, so that a station that failed once is not read from the
  beginning. What it keeps is not shown while the station fails. A station that has not answered yet has a
  reading too (`StationReading.awaited()`), so that nothing is told as stuck for want of it.

- `project` has no JavaFX in it either, and is not exported. `Book` is what a person entered (`Project`,
  `ProjectActivity`, `DualReview`, `People`), and `Seen` what the card saw. `Board.of` works out all that the
  pages show from an `Overview`, a `Book` and `Seen`: `ReviewNow`, `ActivityNow`, `ProjectNow`, and an
  `Overview` without what may not be told (`Board.overview()`). `Call.next` makes the list of what is to be
  done, and `PersonOrStep` compares the persons at a step. Both take the waits that count from `Work`: whose each was
  (`Work.known`), until when a message that was replaced counted (`Work.until`), and only what something waited for.
- `Projects` is the one way to the files. `change` reads the file again under a lock, changes that one part, and refuses
  when another card changed the same part since. `keep` reads the book again under the same lock, or a card with an older
  one would drop what another card saw of a new dual review. `Form` is the frame of every form and question; there are no dialogs.
- `Examiner` is the one way to what a kourier carries, and `OpenedPane` shows it, with the `KourierPane` of the
  Kourier library: one for the message and one for the process, so that neither asks anything anew when a person goes
  from one to the other.
- `ReviewSource` gives the dual reviews. When Kourier has a split and a merge of its own, another source can give
  them, and the pages stay.

## Rules that hold for every change

- At a station the card only reads. The words it gives a station are `status`, `kouriers` and `curator-process`, and
  for a kourier that a person opened `curator-message` and `curator-pictures` without `load`.
  It writes nothing but its own files, under `kourier-projects`. `curator-pictures` can make a station write down the name of
  its mail service (`mail-signer.txt`), which changes no kourier, decision or mail.
- `KourierPane` can decide, mark as done and name safe senders. It gets its client from `Examiner`, which refuses every
  word but those two, and those two for every kourier but the one that is open and may be seen. It is used only through `read`, which offers no decision. `curator-process` is answered by
  `Examiner` itself, from the `Tracked` that the page has: the station's own answer would tell a hidden review's answer, and
  would offer **Mark as Done…**. `ExaminerTest` tries every method of the client that writes: add one there when the client gets one.
- Whether a person may see what a kourier carries is asked in `Examiner.refusal` only (KEC, 2027-01-01: some
  authorization may come later, and none is needed now). Nothing of a message is shown that did not go through it.
- The number of entries and of rounds in an opened message tell a hidden answer. `Tracked.quiet` says that a kourier is one
  of two reviews of which no answer may be told, answered or not. Of such a one the numbers come from the card's trail up to
  the answer, never from the station, and without a trail it is not opened. The words for that must not depend on whether it
  was answered: older station software puts a person's pick before them once more, so the card cannot know it.
  The list leaves out the number of entries of such a one too (`Tracked.untraced`).
- Nothing may fill the list while a row is being chosen: the table then takes the kourier that is in the row after that. So a
  reading that a choice asks for begins with `Platform.runLater`.
- `OpenedPane` keeps the message as its station gave it, and counts anew each time the card knows something new: a kourier
  can become one of two reviews while it is open.
- A reading tells a kourier before it has its way (`Overview.coming`). What is open stays as it was until then.
- No page may tell what one of two reviews answered before both are in, nor tell a reviewer that the other one is in
  (KEC, 2026-12-30). Pages therefore take kouriers from `Board.overview()` only, never from the `Overview` that was read,
  and the numbers leave such kouriers out. Position, number of entries, time of the last change and whether something has to be
  recorded or carried out tell an answer as well as its name does, so `Tracked.withoutAnswer` and `KourierNow.withoutAnswer`
  take those out too, and `Overview.withoutAnswersOn` sorts anew. `BoardTest` compares all that the pages get for seven
  answers, and `KourierProjectsIT` all words of all pages for four. A message that was replaced counts as one of its item.
  Whoever may give one of the two reviews is told how many items that is about, whether the other one is in or not.
  What is left out for them goes by where a person was *ever* asked (`KourierNow.asked`, kept in `Seen`), because an
  answer does not change that, and who is asked now does (`ReviewNow.concealed`). A review is theirs once they answered
  it (`KourierNow.answers`, kept in `Seen` too), whoever acts on it later. Who asked the services again has not answered.
  `HiddenAnswersTest` compares fleets made
  by chance in which only the answer differs. It holds once each station was read: who was asked at one that never was
  cannot be known, nor who was asked at one since it was last read. So a sentence about what is left out may not tell who was
  asked either, nor whether one or both are (`Told.review`, `ReviewsPage.told`, `ProjectsPage.next`): an answer can be the
  first word of that. Run it with more fleets after a change to `KourierNow`, `ReviewNow` or `Tracked`.
- The files have identifiers and what a person typed, and nothing the card took from a message.
- A person is named as slow only by `PersonOrStep`, whose rule was tried on made-up waits (`PersonOrStepTest`). It compares
  only what held something up at that step, and persons, not stations: two stations with one name are one person's.
  Nobody is compared at a step while the length of an answered wait there is not known (`lacks`): of the person whose
  station is away only the waits that still last would be left, and they would seem slow, or not asked at all.
- Before a change is made to what is in the file now, what speaks against it is asked of the book just read (`Book.taken`,
  `Book.closed`, `Projects.refuse`), not of the one that is shown: another card may have changed it since.
- What a press opens, and what is wrong in a form, is scrolled into sight and gets the keyboard (`Form.inSight`), and a link
  to another page leaves the keyboard in its card. A card can be 760 by 500 (`KourierFormsIT`). Below 600 the numbers
  are on the page Kouriers only, and there only while no kourier is open.
- The nodes of a page stay when their words do (`Fresh`). A button whose press depends on more than its words has that as its
  user data, or a press would use what was there before.
- Nothing of a message goes to the knowledge base, to preferences or to a log, or into an exception's
  message. The event that opens the window to decide in has a name as its source, because Komet's
  event bus writes the source to the log.
- The window a person decides in is named in one place, `DecisionWindow`: Kouriers, or Kourier Curator where the Kourier
  plugin has no Kouriers window yet. It is looked for by its class name, so this plugin builds with both. Words that send a
  person there take its name from there.
- A long wait is not "stuck". Stuck means that nothing can happen as things are.
- Waits for persons and for the services are never added up without telling them apart.
- A wait is put down to somebody (`Wait.endedBy`) only when what it was for came. One that was broken off has
  a length and no such name, and is in no median.
- What a station has not written is known only up to the time it was read (`Overview.of` with `read`). That is
  the time the reading began: a Mac can sleep before it ends. For a station that has just woken it is the time
  of its last pass (`OverviewReading.Pass`), until it has told the same pass for four minutes: then it hangs.
- Nobody is told to be late who cannot act. A kourier at its limit waits for nobody, a decided one too: the
  station refuses every further entry, a person's decision and the word that it was carried out among them.
- Every kourier in the list is in one of the numbers, or a line under them says why it is not.
- What stays on the screen while the card reads again (the button to decide, the numbers of the aging
  report) keeps its node, so that it keeps the keyboard and a press.
- The names of `KourierOverviewCard` and its `Factory` are saved in journals. They stay.
- The plugin is staged into Komet's image only by `komet-desktop`'s `kourier` profile.

## Facts worth knowing

- All jars in `plugins/` form one module layer. A module this plugin requires that is not staged
  leaves Komet without any plugin. `PluginLayerInImageIT` in `komet-desktop` has a case for this card.
- A kourier's first line has the time its message was received, which may be long before its station
  read it.
- A person's station alone has the question to the person and the person's word that something was done.
  Copies at other stations lack those entries, and that is as it should be. Where more than one station has
  a kernel, each may add a question of its own, so the copy that is marked done need not be the fullest.
- A service may write while a person thinks. The kourier is off the person's list until the kernel asks
  again, and its trail has no line for that. `Wait.of` counts the wait for the person from the kernel's first
  question on, also when the station listed the kourier for them later or not at all.
- A person can answer the same kourier at two stations. The second answer can come after the decision, and the
  trail has no `moved` line after it, because the kourier stays in the list of the decided.
- Whether a station takes the word that a decision was carried out, it says itself (`personCanSayDone`,
  `Passage.takesDone()`). After answers at two stations either may take it.
- A station puts what a person picked at another station to the person again, with no line for it in the trail.
  The list says so (`WAITING_FOR_CURATOR`). It says the same for some seconds at the station of the pick, which
  settles on the pick in its next pass and asks nobody.
- The list (`kouriers`) has `lastChange` in whole seconds, and the lines of a trail have milliseconds. Cut the
  time of a line before comparing the two.
- A dismissal at a station that had not heard of the decision ends the kourier, and nothing was carried out.
- A station sends a decision to the others once, and not again when that failed. A station that was off the
  network then may ask for good.
- Until the build of 2026-12-31 19:13 UTC the kernel took no time of day: its lines have the time of the line
  before them, one millisecond later, and `timed` is false. Since then they have a clock's time. So the
  kernel's lines are told by what they say (`Passage.Act.closesRound()`), never by `timed`.
- Station software before 2026-12-31 puts a person's own pick before them once more, and does not tell
  that it was a pick. It gives no trail (`curator-process` without `trail`) and no `personCanSayDone`. The card
  then tells the steps and how the person decided in the end, and no waits that are over. A way without a trail
  is asked for again at each reading, one for each station, to notice that its software was replaced.
  Software with another version of the process (`ProcessText.versionOf`) is noticed when it gives the way of any
  kourier: the ways that were kept with the old one are asked for again then, or in a later reading if the
  station goes away meanwhile.
- JavaFX 27's `RichTextArea` can leave a scroll bar it does not need after its first layout: that layout can hide only
  one of the two. `overview.css` hides the one for sideways, because the text wraps.
- Komet's semibold text is the family "Noto Sans SemiBold", not a font weight.

## Testing Notes

`DemoHome` writes a folder with two invented stations whose command prints stored answers. Its
`main` makes such a folder with two stations more, projects and dual reviews, for a trial in a running Komet, which must be started with
`-Dnetwork.ike.komet.kourier.home=<folder>`; it never reads `~/.ike`.

`KourierOverviewStationIT` reads a real station of `ScratchStation`. It passes with older station software
too, which people's stations may still have. Until the build of 2026-12-31 19:13 UTC the station program was in
`ike-kourier-core`, and since then it is in `ike-kourier-mail`. To test with an older build:

```bash
./mvnw -pl komet-kourier-overview-plugin clean verify \
  -Dike-kourier.version=1-20261230.181445-2 \
  -Dike-kourier-mail.version=1-20261231.191332-1 \
  -Dmaven.test.dependency.excludes=network.ike.kourier:ike-kourier-mail \
  -Daether.artifactResolver.snapshotNormalization=false
```

Without the last option Maven copies the older build over `1-SNAPSHOT` in `~/.m2`, where every other build on
the machine takes it from. `clean` is needed because the station program's methods changed their types.

`KourierOverviewCardIT`, `KourierOpenedIT`, `KourierProjectsIT` and `KourierFormsIT` save
pictures of the pages under `target/pictures`: look at them after a change to a page.

A lookup on a JavaFX node takes one selector: `lookupAll(".a, .b")` finds nothing.
