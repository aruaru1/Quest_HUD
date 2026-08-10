# ReaderClip local handoff contract

Quest HUD accepts a user-initiated Android `ACTION_SEND` intent with MIME type `text/plain`. When both APKs run on the same Android device, the DeX companion targets the Quest HUD package explicitly so selected text is not exposed to an unintended share target.

## Intent fields

| Field | Type | Required | Limit | Purpose |
| --- | --- | --- | --- | --- |
| `Intent.EXTRA_TEXT` | `CharSequence` | yes | 6,000 characters | User-selected text |
| `Intent.EXTRA_SUBJECT` | `String` | no | 200 characters | Source title |
| `com.aruaru.questhud.extra.CLIP_ID` | `String` | no | 200 characters | Sender-stable clip ID |
| `com.aruaru.questhud.extra.SOURCE_URL` | `String` | no | 2,048 characters | Source URL; only `http` and `https` are accepted |
| `com.aruaru.questhud.extra.CAPTURED_AT` | `Long` | no | epoch milliseconds | Capture time |
| `com.aruaru.questhud.extra.SOURCE_APP` | `String` | no | 200 characters | Human-readable source app label |

Quest HUD generates an ID and receipt timestamp when they are omitted. It rejects blank or oversized text and non-web source URLs. Invalid or implausibly future timestamps are replaced with the receipt time.

The `reader-clip-contract` module is the source of truth for these limits and namespaced keys. Both Quest HUD and the DeX companion depend on it.

## Sender example

```kotlin
val handoff = Intent(Intent.ACTION_SEND).apply {
    type = "text/plain"
    setPackage("com.aruaru.questhud")
    putExtra(Intent.EXTRA_TEXT, selectedText)
    putExtra(Intent.EXTRA_SUBJECT, pageTitle)
    putExtra("com.aruaru.questhud.extra.SOURCE_URL", pageUrl)
    putExtra("com.aruaru.questhud.extra.CAPTURED_AT", System.currentTimeMillis())
    putExtra("com.aruaru.questhud.extra.SOURCE_APP", "Quest HUD DeX")
}
startActivity(handoff)
```

The sender must obtain the text through an explicit user selection. It must not harvest a full page automatically. Quest HUD validates the share in a transient, no-history activity, transfers the clip once through process memory, and removes that share task. The long-lived Quest HUD task is opened with a text-free internal action. Quest HUD then keeps the received clip in memory, opens Reader mode, and provides an explicit return to Quest mode.

The bundled DeX companion first receives a standard `text/plain` share through the same transient-task pattern and presents the in-memory draft in an editable review screen. It sends the package-targeted intent above only after the user confirms the draft with **Send to Quest HUD**.

This intent contract does not cross physical devices. A future DeX-to-XR transport must carry the same validated fields after explicit pairing and must reconstruct this local intent only on the receiving headset.
