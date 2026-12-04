# Card sandbox probes and fixtures

Card packages for testing `card-html` messages. Invariants and how to run everything:
`docs/connect/messaging-cards.md`. Each folder is also a message for connect-id's
`manage.py local_message_server` (`send_rich last <folder>`): `content.txt`, `legacy.txt` and
`message.json` are the message's text and format; every other file is an attachment.

**Probes** report their results in `window.__probe`, which the device suite (`org.commcare.androidTests.cards`)
reads. They show the same results on screen when sent to a phone.

| Folder | Checks |
|---|---|
| `escape` | Every way out of the sandbox it knows: network, frames, workers, file URLs, WebRTC, storage, device features, dialogs, navigation. Reads `config.json` (`{"trap": "host:port"}`) for a listener that nothing should reach; the device suite writes one, and for a manual send add one naming a listener on your network (`python3 -m http.server 8099 --bind 0.0.0.0`) |
| `storage` | What earlier cards left in this card's cookies, IndexedDB and Cache Storage, then leaves its own mark. Manually: send it twice (the second shows the first's mark), log out and in, send it again (nothing) |
| `height` | A plain 300 CSS pixel block: the card should be exactly that tall |

**Manual fixtures**, for what needs a screen or a person:

| Folder | What to look for |
|---|---|
| `growth-chart` | The reference card: tap a point to see its reading. The device suite also loads it |
| `input` | Text fields that must never take typing, paste or a keyboard |
| `tall` | Taller than the inline cap: cut off with a fade and "Open" |
| `grows` | Grows and shrinks on taps; the card follows its height |
| `spin` | A script that never yields: the card stops with "This content stopped working", and so does every other card on screen |
| `no-index` | No `index.html`: the "can't be shown" notice instead of a card |
