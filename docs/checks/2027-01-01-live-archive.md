# Archive app updates on an open page, 1 January 2027

This is work after frozen RC 15. It does not change the authority of either
feed, notification permission, package eligibility, the download dialog or
the Android installer.

## Reproduction

In the [Public RC 13 to RC 15 check](2027-01-01-rc15-candidates.md#public-delivery-and-in-app-upgrade)
the registered job notified the Retroid while App updates still showed no
compatible update. Re-entering the page showed the offer, with a very pale
download arrow. On a host fixture with a previous check and no offers,
a newer compatible entry was invisible even after pause and resume.
In diagnostic dev34 on the Retroid, entering an empty Modern update page by
touch and pressing Down then Right left focus on the entire window. Tab
could move it to Check now.

## Change and checks

The App updates page listens to the existing successful check time for
the installed edition while resumed. It checks the selected route again
before reading and before displaying a result. A missed completion is
picked up on return. The existing worker reads offers from the applicable
signed cache through `ArchiveFeed.current()`. Manual completion checks
whether another result arrived while its snapshot loaded. The page
keeps its controls and adapter, with no initial focus request on a live
offer. The download vector uses the page's primary text color.

Ran the local checks one at a time with nice priority 19, OpenJDK 17,
`--release 11`, `-XX:ActiveProcessorCount=1` and `-Xmx160m`.
The scratch files are under `build/continue-0101/live-archive`.

* `ArchiveUpdateCheckTest` passed 4/4 before and 6/6 after. The two new
  cases cover the channel keys and unrelated preference changes.
* `probe.py` extracts the update branch and lifecycle methods into a
  host fixture. Android views, preferences, task dispatch, feed I/O and
  package compatibility are simulated. The patched run showed RC 15 and
  the new time, made zero focus requests and initiated no check or toast
  on passive completion. Both channels passed first check, repeated and
  superseded offers, pause and resume, late delivery, changed selection,
  manual overlap, failed reads and recovery. Tester address replacement
  and clearing hid stale offers. See `baseline-probe.txt` and
  `current-probe.txt`.
* `compile-sdk.py` and `verify.sh` compiled the changed activity sections,
  including the adapter, and the full catalogue, routing and job classes
  against local Android API 34 with stand-ins for surrounding app code and
  generated resources. The original JUnit run uses the saved baseline
  classes. See `verification.log`. The scoped `git diff --check` passed.
* `contrast.py` measured the defined colors in nine palettes in day and
  night mode. The lowest calculated ratio was 13.18 to 1 on the base
  background and 8.59 to 1 on the modeled Modern selection fill with its
  default accent. See `contrast.txt`. This calculation excludes artwork,
  antialiasing and custom accents.

## Retroid Pocket Classic

Physical Android device, separate temporary user, 1240 × 1080. Input came
from ADB touch and key events. These APKs are private diagnostics with a
distinct package and certificate. Their label comes from an earlier host.
No production offer is compatible with this diagnostic app.

* In dev34 a run of registered job 4280899 while Check now had focus changed
  the displayed time from 15:34 to 15:35 without changing the window or
  focus. The first D-pad event after touch was fixed subsequently.
* In dev35 (`cc267aaeb6e76ce6f51c53544c9746e508e10e62eba8f6115b1c41a9864d7e84`)
  a direction from the Modern root now targets the first available offer,
  Check now, or the channel selector when Check now is disabled. With the
  empty page in light mode the first Down landed on Check now, the next on
  Check daily and notify me. A enabled it. The registered check finished
  in the same window, moving the time from 15:35 to 15:44. UI Automator
  confirmed unchanged checkbox focus. A restored the previous off setting.
  Selecting Tester disabled Check now and showed how to return to Public.
  The D-pad and A returned to Public. In Modern dark mode the manual
  check reported a current catalogue.
* In Classic dark mode the D-pad reached the selector and the checkboxes.
  A enabled the daily check. The time went from 15:46 to 15:48 with focus
  still on the checkbox. A switched it back off. The screens were inspected
  in both layouts. Local records include `dev34-ua-before-live`,
  `dev35-ua-{focus,daily,after,back}` and `dev35-ua-c-{update,opts,after,off}`
  under the private upgrade evidence directory.

The live appearance of a compatible offer, the tinted arrow, Tester
delivery, notification count, physical button input and other screen
sizes still need device coverage for this change. The earlier signed
Public upgrade used the old screen.
