# CueLens local studio protocol

## Phase 06 control extension

Offer TLS ALPN `cuelens/2` on both sockets. If it is absent, retain the original v1 exchange described below, without commands. The extension keeps the v1 QR, identities, signed proof, Ready barrier, binary header version, length limits and ordered frame sequences. It replaces Poll and Reply with two six-field operations. All times use milliseconds on each device’s monotonic elapsed clock.

| ID | Direction | Fields |
| --- | --- | --- |
| 7 Control | Reader → camera | Script receipt, transfer ID, snapshot, previous round trip, request, reader send time |
| 8 Report | Camera → reader | Script receipt, transfer ID, snapshot, echoed reader send time, camera report, acknowledgment |

The reader sends a control frame 100 ms after each reply. At most one request can be outstanding. The read timeout is four seconds. The camera issues a new random channel UUID on every authenticated connection. The reader retains a separate random instance UUID for its selected role across automatic reconnects. Switching sessions invalidates its grant. All UUIDs are canonical lowercase. Additional compound fields use ASCII pipes as separators with no escaping. Decimal integers are base ten, flags are `true` or `false`, and names are case-sensitive.

- An idle request contains only the reader instance UUID. A command adds the channel UUID, strictly increasing positive serial, report revision, last observed camera send time, action and argument. Limit the request to 2,048 characters. Empty arguments retain the final separator.
- A command ID is the channel UUID, a period and the serial. An acknowledgment contains that ID and one of `Accepted`, `Locked`, `Stale`, `Duplicate` or `Unavailable`. Without a command this field is empty. Acceptance means dispatch. Only a subsequent authoritative stage confirms capture. Lost acknowledgments are marked unknown locally. Do not retransmit a shutter command.
- The camera compares the channel, monotonically increasing serial, authorization epoch, current controls revision and last issued timestamp on Main. A command older than 1,500 ms is stale. The most recent repeated ID gets the same acknowledgment without another execution. Older serials are rejected. A fresh socket always starts with a report exchange. A reader must never carry outstanding commands across this boundary.
- Start and Retake take one of `0`, `3`, `5`, `10` seconds. Retake is available after a saved take and resets the combined prompt. Quality takes a zero-based index into the current validated mode list. Style takes a JSON array of snapshot elements 2 through 20 and applies to the combined camera while idle. Stop, Pause, Resume and End take empty arguments. End releases the session while active video continues on the camera.

### Camera report

The report field is limited to 16,384 characters. The first five fields are channel UUID, revision, authorized flag, camera receive time and camera send time. The remaining fields have these positions.

| Index | Meaning |
| --- | --- |
| 5–6 | Stage (Idle, Countdown, Starting, Recording, Paused, Finalizing) and readiness (Closed, Preparing, Microphone, Storage, Hot, Battery, Busy, Ready) |
| 7–9 | Local take number, camera countdown deadline, media duration at sample |
| 10–12 | Battery percent, free bytes, Android thermal severity 0–6. Unknown values are -1. |
| 13–15 | Pause enabled, pause failure, sound enabled |
| 16–18 | Outcome (None, Saved, Check, Failed), selected index (-1 if absent), semicolon-separated ASCII labels for up to 128 recording modes |
| 19–24 | Combined prompt flag, fractional word, WPM, scrolling flag, SHA-256 of UTF-8 script body as lowercase hex or empty, front camera flag |

Only authorized combined cameras send a script fingerprint and reading cue. For matching text, project the fractional word forward using the reported WPM and scrolling flag. For a camera-only take the reader uses the recording duration. Do not advance through a recording pause. Estimate camera minus reader time as half the sum of camera receipt minus reader send and camera send minus reader receipt. Use the sample with the smallest round trip excluding camera processing among the last 20 exchanges. Reset the clock sample window after reconnect.

## Phase 05 base protocol v1

One camera listens on an ephemeral TCP port. One reader dials. A reliable ordered stream avoids a web server, HTTP upgrade, URL credentials and browser origin handling. A native iOS client can use Network.framework and Security.framework. No platform object serialization, WebSocket extension, external DNS lookup or cloud service is required.

## Discovery and bootstrap

The camera registers `_cuelens._tcp.` with a service name starting with `CueLens-` and the first 12 hex digits of its public identity. NSD may rename a conflicting instance. Treat results as untrusted routing hints only. Use an attached private IPv4 network and port 1024–65535. A future Wi-Fi Direct group can supply its interface and group owner address to this same transport after independent, capability-gated group formation. The group password never substitutes for peer authentication.

A public identity is the first 16 bytes of SHA-256 over DER SubjectPublicKeyInfo rendered as 32 uppercase hexadecimal digits. Both peers have separate P-256 signing keys. The camera displays an ASCII QR payload of the form `CL1|IPv4:port|cameraIdentity|code`. Use the same fields for manual entry. The code is ten independently generated decimal digits, including leading zeroes. It lasts 120 seconds from invitation creation and allows at most five guesses. Consume it on a correct attempt even if approval subsequently fails. Neither the code nor script data appears in discovery. The reader operator confirms the camera fingerprint. An already trusted identity may reconnect without a code.

## Authentication

1. Use TLS 1.3. The camera presents one valid self-signed EC certificate. The reader requires the pinned SPKI identity, certificate date validity, self-signature and TLS proof of private key possession. This is a peer key trust model without a public DNS name. A discovery result alone never supplies the trust pin.
2. The camera sends Challenge with 32 fresh random bytes encoded as unpadded base64url. Binary fields below use the same encoding. Authentication frames are limited to 1,024 bytes.
3. The reader sends Proof with DER SPKI, a decimal invitation code or empty string for a returning peer, and a DER ECDSA signature. Sign the exact UTF-8 bytes of `CueLens/1/reader|cameraIdentity|challenge|readerSPKI|code` with ECDSA SHA-256. The final separator is present even for an empty code.
4. The camera verifies the signature for this challenge. A new reader must also present a valid invitation and receive local approval after comparing the reader fingerprint on both screens. Approval lasts at most 45 seconds and cannot extend the invitation. The camera stores the approved reader pin and sends Ready. The reader stores the pinned camera after Ready. A rejected request receives Denied or connection closure. Never process application payloads before Ready.
5. Each side retains one peer per local role. A replacement requires new approval. Forget disconnects and removes both local trust entries. Previously shared copies on either device remain local. Private keys are Android Keystore entries. Session data and invitations stay in memory.

## Framing

Integers are unsigned big endian with values limited to the positive signed range for interoperability. Prefix each frame with a 4-byte byte count excluding the prefix. The header is one version byte (1), one operation byte and an 8-byte sequence starting at 1 in each direction. Fields follow in order, each encoded as a 4-byte byte count and strict UTF-8 bytes. There is no field count on the wire. Reject unsupported versions, unknown or out-of-state operations, repeated or skipped sequence numbers, trailing bytes, truncation and payloads over 1,048,576 bytes. Start new sequence spaces after each authenticated TLS connection.

| ID | Direction | Operation | Fields |
| --- | --- | --- | --- |
| 1 | Camera → reader | Challenge | nonce |
| 2 | Reader → camera | Proof | public key, code, signature |
| 3 | Camera → reader | Ready | none |
| 4 | Camera → reader | Denied | none |
| 5 | Reader → camera | Poll | receipt, transfer ID, snapshot, previous round-trip milliseconds (0 initially) |
| 6 | Camera → reader | Reply | receipt, transfer ID, snapshot, local recording state (`idle` or `recording`) |

The reader polls 1.5 seconds after receiving a reply. Read timeout is eight seconds with an additional traffic watchdog. Quality uses round-trip latency, good under 100 ms, fair under 300 ms and slow otherwise. A lost connection keeps the current local script. Redial delays progress from 500 ms to eight seconds. Retry the original endpoint and available matching discovery hints. Fresh TLS and challenge authentication are mandatory after each loss. Session lifetime is two hours measured on each monotonic clock, including time spent in the background. Stopping the activity releases discovery and closes sockets. Explicit disconnect closes the transport and clears local pending transfers. Each side can end its session independently.

## Script synchronization

Each message carries an empty transfer ID and empty snapshot unless the user chose to send. One outbound transfer can be pending per direction. Its ID is an unpadded base64url random 32-byte sender epoch, a dot and an increasing positive decimal counter. Echo the last received ID as the receipt until another arrives. Retransmit a pending snapshot on redial. An identical transfer number in the same sender epoch must never create another prompt. A receipt means delivered to the peer UI. CueLens queues up to four offers in arrival order. When full, it withholds the next receipt until a slot opens. While connected the sender retries after three seconds. The receiver may discard the oldest offer or save it as a new protected local copy and apply its style.

The snapshot is an ordered JSON array with exactly 22 elements. Use zero-based indices, inclusive ranges and UTF-16 code units for text lengths and offsets. Reject NUL, invalid Unicode, missing fields and trailing data.

| Index | Type and meaning |
| --- | --- |
| 0–1 | Title up to 160 units and nonblank body up to 100,000 units |
| 2–3 | Integers for WPM (30–360) and scaled type size (16–80 sp) |
| 4 | Font index 0 for sans serif, 1 for serif or 2 for monospace |
| 5–6 | Ink and background indices (0–3). Ink RGB values in order are `FFFFFF`, `FFE179`, `93FFDC`, `141414`. Background values are `000000`, `142339`, `292027`, `FFF6E2`. |
| 7–9 | Integer percentages for opacity (0–100), line spacing (100–200) and reading width (35–100) |
| 10–12 | Integer side margin (0–64 dp), guide position (10–90 percent) and countdown (0, 3, 5 or 10 seconds) |
| 13–16 | Booleans for highlight, show guide, horizontal mirror and vertical mirror |
| 17–20 | Overlay left, top, width and height as numbers between 0 and 1. Fit the rectangle to the local preview area. |
| 21 | Flat array of up to 250 offset and name pairs. Offsets are nondecreasing integers from 0 through body length. Names are at most 100 units. |

Local brightness, hardware key choices, progress, personal organization and presets stay private. There are no remote control, media, file path or streaming operations in v1.
