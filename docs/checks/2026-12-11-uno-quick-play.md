# UNO Free 1.0.5 offline Quick Play on Retroid

The supplied iPhone IPA has SHA-256 `ca0a43f51f43b9576b6ac8aa8fde05400928200c8bd25ba248347f738509f4d7`. The test used the existing combined ARM64 installation on Retroid Pocket Classic, USB-injected touchscreen gestures, the original per-game settings, and muted media.

With the previous offline socket behavior, the game tried to bind a TCP server on port 8111 and repeatedly connect to 127.0.0.1 on that port. The trace recorded 1,815 failed connect attempts. The tutorial could open, but the table stayed empty. A first private build that returned immediate success for a nonblocking connect still left the table empty. The guest's connect routine only follows its writable-select and SO_ERROR completion path after EINPROGRESS.

Offline IPv4 streams now exchange bytes inside the guest. Wildcard binds stay in that guest, and clients can only reach a matching guest listener through a loopback address. The transport uses no host socket. Nonblocking clients receive the Darwin completion sequence. Two host regression tests cover queued data before accept, bidirectional transfer, buffered data and EOF after close, refusal of external destinations and isolation between guests.

In the corrected build, Quick Play on Easy passed the tutorial and dealt seven cards. A drag placed the green two on the green eight. Six cards remained in hand, and the next player placed a green five. The check ended during that round. Multiplayer, round completion and audio were outside this run.

The tester was updated in place. All 8,068 previously inventoried file paths remained present and the 11 sampled save hashes matched. Local evidence is in `build/checks/20261211-uno-deal/`, including `before-hand.log`, `dealt.jpg`, `play-1.jpg`, `play-3.jpg` and `transport-check.log`. The tested APK SHA-256 is `f469883cbc5339605de200901a0e9faae7ef573989aa323a76ba7b9ecbffa13f`. This is a local tester update. The shared tester and release downloads were not updated.
