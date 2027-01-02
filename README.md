# komet-kourier-overview-plugin

An overview of kouriers in Komet, as a Komet plugin: a card of a journal that shows where each
kourier is, how long it has waited and for whom, what is stuck, and what persons chose beside what
the process names. A person can put kouriers into projects and into dual reviews there, and sees what
holds those up.

The card is named **Kourier Overview** in the add menu of a journal. It changes no kourier, no decision and no mail.
A decision is made in the Kouriers window of
[komet-kourier-plugin](https://github.com/komet-plugins/komet-kourier-plugin), which this card opens. That
window has what waits at all the stations it reads, in one list. A person can turn a station off there,
and this card still shows what waits at such a station. A Kouriers window that is open already comes forward
as it was left, on the mailbox it showed. Where that plugin is too old to have the window, this card opens
its Kourier Curator card, which shows one station at a time.

Tracked in [IKE-Network/ike-issues#1506](https://github.com/IKE-Network/ike-issues/issues/1506).

## What the card shows

Numbers count every kourier once: **Stuck**, **Waiting for a person**, **With the services**,
**Decided, not carried out**, **Not followed further** and **Finished**. Press one to see those
kouriers. A deferred or a delegated message is not followed further: Kourier takes no word that it was
done. That number shows only when it counts something. A decided kourier whose way could not be read is
in none of the numbers, and a line under them says so. While stations have not answered yet, a line names
them, and the numbers are not complete. Below are six pages:

- **Kouriers**: one row for each, the longest waiting first. Beside the list is the way of the
  chosen one: its place in the process, what keeps it from going on, how long it waited for persons
  and for the services, what the person chose, and everything that was done to it. **Open** shows what the
  kourier carries. See below.
- **Projects**: the person's projects, what is to be done next so that they go on, and whether a person
  or a step holds them up. See below.
- **Dual review**: items that two persons review, each without knowing the other's answer, and that a
  third person decides (adjudicates) where the two differ. See below.
- **Waiting times**: the aging report. It counts what waits now by how long it has, beside how long
  that usually takes, and tells how long each person and each service takes. Waits for persons and
  for the services are kept apart. The services' first answer to a message is put down to no service,
  because a station does not tell when it had read the message. A wait that was broken off, by the limit or
  by another answer of the person, is not counted among those that are over.
- **Choices**: what persons answered. A decision a person picked from the list, such as "Mark as
  junk", is marked where the process has no step for it.
- **Stations**: whether each station runs, when it last worked and what it could not do.

## Opening a kourier

**Open**, a double click on a row, or Return opens the chosen kourier. It takes the place of the list, and its way
stays beside it. **Previous** and **Next** go through the list as it is narrowed, and **List** or Escape goes back to it.

- **Message** is the message as its sender designed it, or as plain text, with the pictures it carries. Pictures
  that are on a server are not loaded from here, and attachments are named and not opened.
- **Process** is the process as a drawing, with the steps that were done, the one the kourier is at, and the
  word for what was decided.

Nothing can be decided, marked as done or loaded from here. The message is asked of a station that holds it when it is
opened, this Mac's first, and the next one is asked when one does not give it. It is kept no longer than it is shown.
A kourier that goes elsewhere while it is open stays open, and the card says that the list does not show it any more.

Above the text of a message a line counts the rounds and the entries (commits) of its kourier. Of a review that was
answered while the other one is out, it counts only up to the answer. The drawing has
nothing of what was answered: of a decided one it shows that the person decided, and when, and every later step as still
ahead. The message of one of two reviews is not shown while the card does not know what was done to it, because the number
of its entries could tell an answer. That is so when its way was not read, and when its station's software is too old to
tell it. The list does not show that number then either. The card says which it is, in the same words whether the review was
answered or not. The message opens as soon as the card can read what was done to it, or else when both reviews are in.

Everybody who can see a kourier in the list can open it. There is no sign-in yet. The card asks in one place whether a
person may see what a kourier carries, and that is where a check will go. It needs one at the stations too: a
station's command answers everybody who can run it.

## What counts as stuck

A kourier is stuck when nothing can happen to it as things are:

- it used up its limit of entries, also when all that is left is to mark it done;
- the services have to go on, and no station that holds it is running;
- the services have to go on, and no station has the service that recommends;
- the services have to go on, and have written nothing for an hour.

The last three are told only when every station was read: one that was not may be running and hold the
kourier, may have the service, or may have put the kourier to the person. A decided kourier is told to be at
its limit only when no station takes the word any more that it was carried out, and every station was read, or
at least each where a person answered it. The hour counts up to the time the stations were read. While a
station has not worked since its Mac woke, the hour counts up to when it worked last, so the time a Mac slept
is no silence.

A long wait for a person is not stuck. It shows in the waiting times.

Two stations can hold different versions of a kourier. The card tells of it only when they should be the
same. The question to a person is at that person's station only, and so is the person's word that a
decision was carried out. So the station where the person answered tells whether a decision was carried
out, even when another station has more entries. A decision is sent to every station once. The card names a
station that did not receive it, and which therefore still asks.

## Projects

A project has activities. An activity can come after others, can have a due day, and waits for kouriers,
for dual reviews, or for somebody who does it by hand. For a kourier a person says whether it is enough
that it is decided, or whether that has to be carried out too.

- **To do next** lists who has to do what for the projects to go on, the most urgent first: a stuck
  kourier, a station that does not run, a person who is waited for, and what the person who leads the
  project has to do, such as asking for an adjudication. Somebody who is waited for is in the list when
  they are waited for longer than a day and twice as long as usual, or longer than three days where fewer
  than three waits are over, or when an activity is due within three days. How many more wait, and not yet
  that long, is told below the list. What waits for another activity is left out. The nearest due day counts,
  also that of an activity that comes after the ones held up, and then the line says whose day it is.
- **Is it a person or a step?** tells where the time went. Each day of an item is counted once, at the
  step where the item was that day. While both of its reviews are out, no one person holds it up. A
  person is named only when they were waited for longer, by more than a day and by more than half as long
  again, in three of four comparisons with others, and when there are at least five waits on each side.
  Only what held something up is compared. A message that another one replaced counts until the other one
  arrived. Nobody is named while it is not known of more than a quarter of the waits which person they were
  for, nor while those waits could turn the comparison round. A person with fewer than five waits is named
  with that number. What a station may have that was not read is left out, or counted only until that station was
  last read, and the page says of how many items that is so. Only a person's own station tells when it asked them.
  While it is away, it is not known how long the answers given there took, and then persons are not compared at that
  step. The page also says when more waited for a person at a time, because then the number can be the reason and
  not the pace. The days in which somebody would have had to ask for another review, or for an adjudication, are
  told as such. An item that does not have a message for each of its two reviews is left out, and so is one whose message
  was replaced while the station of the person it was for was away. The page says so, and compares nobody by such an item.

A kourier that was dismissed, deferred or delegated gives an activity nothing. The activity is blocked
until the person changes what it needs.

## Dual review

One message that goes to two persons is one kourier, so a dual review needs two messages. **Add dual
reviews** takes the names of the items, one a line, and finds the two messages with that name in their
subjects. It takes them only when there is no doubt: where more than two have the name, or one of them is in
use already, it takes none, and the person chooses them. Kourier does not know yet that two kouriers belong together: the card does, on this Mac.

- When both reviews are in, their decisions are compared. The same decision is the result. Two that
  differ wait for an adjudication, by a third person, and its decision stands. Two of which one was
  dismissed, deferred or delegated cannot be compared. While the station of one that is in is away, the two
  wait for that station.
- Until both are in, the card shows on none of its pages what the first one answered. Of an item that
  the person reviews themselves, or may be asked to, it does not show the other review at all, and not that
  it is in. It says how many items that is about, and that it does not tell whom they wait for. For that it has
  to know which stations are the person's own (**Who answers where**). A station with the name of one of those
  is theirs too. Each station may ask its own person, so both messages can be asked of both reviewers. Then the card
  shows neither of the two until the person has answered one of them, because the other person may be the first to
  answer. Asking the services again is no answer: another person may be asked then. While a station is away, the card cannot
  know whom that station asked since it was last read. If somebody there answers a message that only the person was
  asked for, as far as the card knows, that message is no longer shown. While no message is chosen for one of the two reviews, the card does tell where the other one is, and that it is
  in, because somebody has to find or send the missing message. Other cards and other programs show an answer all the same.
- The line above the list counts how often two reviews were the same. It leaves out those that may not
  be independent: two reviews by one person, and two kouriers that were put together after a review
  was in. It leaves out items that somebody said ended outside Kourier, too.

## Where projects are kept

In `~/.ike/kourier-projects/`, on this Mac only: `projects.json` with what the person entered, and
`seen.json` with what the card saw of their kouriers, so that a result stays known when a station
is away. The files have the names a person typed and the identifiers of kouriers. They have no subject and
no sender, except where the person used one as a name.

What persons typed is never written over when it cannot be read: `projects.json` stays as it is, and the
card changes nothing until it can read it again. As long as it never could, it leaves the kouriers that the file
names out of the list and the numbers, because two of them can be the reviews of one item. When only a part of the file is
left, others can be too, and the card says that an answer can be shown whose other review is still out. A `seen.json` that cannot be
read is put aside as `seen-1.json`, and a new one is begun.

## What the plugin does and does not do

- It asks each station through the station's own command, and gives it only words that ask. It changes no kourier, no
  decision and no mail. When it asks for the pictures of a message, a station can write down the name of its mail
  service, which it works out from its own messages.
- It writes only its own files, above, and an empty one beside them, `lock`, which keeps two Komets from
  writing at the same time.
- Nothing of a message is written to the knowledge base, to Komet's preferences or to its log, and
  nothing of a message is given to the Komet Assistant. A message is on the screen while it is open, and nowhere else.
- It reads the stations when the card opens, every five minutes after that, and when a person
  presses Refresh. Of the kouriers that are decided, it reads the way of the 200 changed last at
  each station, and those a project or a dual review needs and those a person opened, and says how many it left out. "Read at" is the time that reading began.
- When a station does not answer, the card asks it nothing more in that reading. Kouriers that only that
  station holds are missing until it answers again. One that waits for a person there can show as with the
  services, and one that was marked done there as not carried out. The card says so.

## Turning it on

The plugin is not part of the installed Komet. A build of Komet takes it in, with the Kourier
plugin, when `komet-desktop` is built with the `kourier` profile:

```bash
./mvnw -pl komet-desktop -am install -Pkourier
```

## Trying it on invented kouriers

The system property `network.ike.komet.kourier.home` names a folder to read in place of the
person's home folder. The card keeps its projects under that folder too. `DemoHome`, a test class, writes
such a folder, with four invented stations, kouriers of every age, three projects and sixteen dual reviews.

## Build

Built as a member of the `ike-komet-wsr` working set, from the working set's root:

```bash
./mvnw -pl komet-kourier-overview-plugin -am verify
```

The tests read no mailbox and no person's station. They save a picture of each page under
`target/pictures`.
<!-- BEGIN ike-managed: developer-setup -->

## Developer Setup

New to IKE development? The
[Developer Environment guide](https://ike.network/ike-tooling/ike-build-standards/developer-environment.html)
covers IDE configuration, JDK 25 setup, and the tooling conventions
every IKE workspace expects — start there before your first build.
<!-- END ike-managed: developer-setup -->
