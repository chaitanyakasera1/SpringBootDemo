# Chat Screen Review: what was wrong, what changed, what to learn

Files: `presentation/chat_with_customer/ChatScreen.kt`, `ChatScreenState.kt`, `ChatScreenViewModel.kt`

> Note: these changes are **not committed yet**. They are in the working tree on `development`.
> Run `git diff -- app/src/main/java/com/zuko/taxi/driver/presentation/chat_with_customer` to see them.

---

## Part 1: Mistakes and how they were fixed

### 1. "Not loaded yet" was treated the same as "no messages"

**What you had**

```kotlin
data class ChatScreenState(
    val list: List<Message>,
    val ride: Ride?,
    val socketConnected: Boolean
)
...
if (state.list.isEmpty()) {
    item { Image(painterResource(R.drawable.ic_no_data_found), ...) }
}
```

The state could not tell "history is still loading" apart from "there really are no messages".
So every time the screen opened, the "no data found" image flashed and then got replaced by the messages.
That looks like a bug to the user.

**What changed**

- Added `isHistoryLoading: Boolean` to `ChatScreenState`.
- `getChatHistory()` sets it to `true` before the API call and back to `false` on **both** success and error.
  On error it is reset too; if not, the shimmer would spin forever.
- The screen shows 6 shimmer bubbles (`ChatMessageShimmer`) on alternating sides while loading.
- The empty image only shows when `list.isEmpty() && !isHistoryLoading`.

**Concept: model every screen state explicitly.**
A list screen has at least 4 states: *Loading*, *Content*, *Empty*, *Error*.
If your state class can't represent one of them, the UI will show the wrong one.
Before building any list screen, ask: "what does the user see in each of these 4 states?"

---

### 2. The keyboard covered the input field

**What you had**

```kotlin
val (topPadding, bottomPadding) = with(LocalDensity.current) {
    WindowInsets.safeDrawing.getTop(this).toDp() to
            WindowInsets.navigationBars.getBottom(this).toDp()
}
...
.padding(bottom = bottomPadding + COMMON_BOTTOM_GAP, top = 21.dp)
```

The app calls `enableEdgeToEdge()` in `MainActivity`. In edge-to-edge mode **the system no longer resizes
your layout for the keyboard**. Your Compose code has to handle the keyboard (IME) insets itself.
The input bar only added the navigation bar height, so the keyboard simply drew on top of it.

**What changed**

```kotlin
.windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
.padding(horizontal = HORIZONTAL_GAP)
.padding(bottom = COMMON_BOTTOM_GAP, top = 21.dp)
```

- `union` means "use whichever is bigger": the nav bar height when the keyboard is closed,
  the keyboard height when it is open. Nothing is added twice.
- Your `SignupScreen` already did this correctly with `windowInsetsPadding(WindowInsets.safeDrawing)`.
  The fix follows that same pattern.

**Concept: window insets.**
- With edge-to-edge, the status bar, nav bar, keyboard and display cutout are all *insets* you must handle.
- Prefer **inset modifiers** (`windowInsetsPadding`, `imePadding`, `navigationBarsPadding`,
  `statusBarsPadding`) over reading numbers with `getBottom(density)` and adding them to `padding`.
  The modifiers update every frame as the keyboard animates. Hand-copied numbers are easy to get wrong,
  and they make you forget one of the insets (the keyboard, here).

---

### 3. The latest message was hidden when the keyboard opened

**What you had:** a `LazyColumn` with no `LazyListState`, so nothing scrolled it.
When the keyboard opened, the list got shorter from the bottom. The newest messages, which sit at the bottom,
were pushed out of view. A new incoming message also stayed off-screen.

**What changed**

```kotlin
val listState = rememberLazyListState()
val isImeVisible = WindowInsets.isImeVisible
LaunchedEffect(chatMessages.size, isImeVisible) {
    if (chatMessages.isNotEmpty()) {
        // index 0 is the top spacer item
        listState.animateScrollToItem(chatMessages.size)
    }
}
```

**Concept: side effects keyed on state.**
`LaunchedEffect(key1, key2)` re-runs whenever a key changes. Pick keys that mean "something happened
that should move the scroll": a message count change, or the keyboard opening or closing.

---

### 4. Going back left focus (and the keyboard) behind

**What you had:** `onLeftIconClick = { onBackPress() }` and no `BackHandler`.
The text field kept focus while the screen was leaving, so the keyboard could stay up during the
transition or flash on the previous screen.

**What changed**

```kotlin
val focusManager = LocalFocusManager.current
val goBack = {
    focusManager.clearFocus()
    onBackPress()
}
BackHandler(onBack = goBack)
...
onLeftIconClick = goBack
```

The system back gesture and the toolbar arrow now go through the **same** path.

**Concept: one exit path.**
If a screen has several ways out (toolbar arrow, system back, swipe), route them all through one function.
Otherwise cleanup (closing the keyboard, saving a draft, confirming discard) only happens on some of them.

---

## Part 2: Things still worth improving (not changed yet)

Ordered roughly by how much the user would notice.

### A. A failed history load shows nothing
`getChatHistory()` returns early on `ApiResult.Error` with only a `// error` comment.
The user sees an empty chat and doesn't know it failed.
→ Add an `error: String?` (or a `Retry` state) and show a message with a retry button.

### B. History can overwrite messages that came in through the socket
`socket.connect()` runs at the same time as `getChatHistory()`. If a socket message arrives before the
history response, `list = historyChats` throws it away.
→ Merge the two lists and **dedupe by message `_id`** instead of replacing.
(I didn't do this in the fix because without dedupe it could create duplicates.)

### C. Chat lists should usually use `reverseLayout = true`
With `reverseLayout = true` and the newest message at index 0, the list sticks to the bottom
on its own: new messages, the keyboard opening and the first load all stay anchored. Then you don't need the
manual `animateScrollToItem`. It is the standard pattern for chat UIs.

### D. Give `LazyColumn` items keys
`items(chatMessages) { ... }` has no `key`. When a message is inserted, Compose can't tell which item is which,
so it recomposes more than needed and scroll position can jump.
→ `items(chatMessages, key = { it.id }, contentType = { it::class })`. This needs an `id` on `Message`.

### E. `sendMessage()` uses `!!` and clears the input even if sending can't work
```kotlin
socket.sendMessage(message = input, rideID = state.value.ride!!.id)
resetChatInputBox()
```
- `ride!!` will crash if `ride` is ever null.
- The input is cleared even when the socket isn't connected, so the typed text is lost.
→ Check `ride` and `socketConnected` first. Better still, add the message right away with a "sending" status
(an *optimistic update*) and mark it failed if the server doesn't confirm.

### F. Text field polish
- No `keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send, capitalization = KeyboardCapitalization.Sentences)`
  and no `keyboardActions`, so the keyboard's Send key doesn't send.
- No `maxLines`, so a very long message grows the input without limit.
- `textStyle` switches colour on `text.isBlank()`. That isn't needed because the placeholder is already drawn
  separately in `decorationBox`.
- Newer Compose has `BasicTextField(state = rememberTextFieldState())`. It avoids the cursor jumping that
  can happen when the text goes through a ViewModel `StateFlow` asynchronously.

### G. Message types that silently render nothing
```kotlin
is Message.Image -> {}
is Message.ImageWithMessage -> {}
```
And in `MessageMapper`, any unknown type falls back to `Message.Date`.
If the rider ever sends an image, the driver sees nothing or a stray date.
→ Render them, or at least show "Unsupported message" so it's visible during testing.

### H. The input disappears after 1 hour with no explanation
`if (!it.isOneHourCompletedAfterRide()) { /* input bar */ }`: when the hour passes, the bar just vanishes.
→ Show a short note like "Chat closed for this ride" in its place.

### I. The empty-state image doesn't fill the screen
`Box(Modifier.fillMaxSize())` inside a `LazyColumn` item gets *unbounded* height, so `fillMaxSize` can't
fill vertically, and the image sits at the top-left.
→ Show the empty state **outside** the `LazyColumn` (an `if/else` around it), or use
`Modifier.fillParentMaxSize()` inside the item.

### J. ViewModel / architecture
- `var state = MutableStateFlow(...)` with `private set` still exposes a **mutable** flow:
  other classes can call `vm.state.update { }`. Use a private `_state` and expose
  `val state: StateFlow<ChatScreenState> = _state.asStateFlow()`.
- Use `collectAsStateWithLifecycle()` instead of `collectAsState()`. It stops collecting while the app is in the
  background.
- The socket connects in `init` and disconnects in `onCleared`, so it stays connected while the app is
  backgrounded but the screen is still in the back stack. Think about whether it should follow the screen's lifecycle.
- The whole `Ride` is passed through navigation as JSON. Your own `TODO(nav #5)` already notes this. Pass the
  `rideId` and load what you need, so you don't use stale data and don't hit size limits on the route.
- `Message.responsibleObj: Any?` loses type safety. `MessageType.FIRST_USER/SECOND_USER` would read better as
  `ME/OTHER`.

### K. Previews
`ChatScreenInternal` only previews `ChatScreenState.Empty`. Add previews for **loading**, **with messages** and
**chat closed**. Then states like #1 and #H show up in Android Studio before you run the app.

---

## Quick checklist for the next screen you build

1. Can my state represent Loading / Content / Empty / Error? What does each look like?
2. Edge-to-edge: did I handle status bar, nav bar **and keyboard** insets with inset modifiers?
3. Does every text field stay visible when the keyboard opens?
4. Do all exits (back arrow, system back) go through one function that does the cleanup?
5. Lists: keys on items? Does the scroll anchor make sense (`reverseLayout` for chat)?
6. Network calls: is the error shown? Is there a retry?
7. Any `!!`? Replace it with a check.
8. Previews for each state.
