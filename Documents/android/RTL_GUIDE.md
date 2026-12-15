# RTL (Arabic) Guide for Android — XML Views and Jetpack Compose

A practical checklist for making any screen work correctly in right-to-left languages (Arabic, Urdu, Hebrew, Persian).
Written for this project (Aqarize), but every rule applies to any Android app.

---

## 0. The one idea to remember

> **Never think "left/right". Think "start/end".**
> In LTR, start = left. In RTL, start = right. Android flips `start`/`end` for you automatically —
> but it **never** flips anything you wrote as `left`/`right`, raw pixel math, or a non-mirrored icon.

Almost every RTL bug is one of these:

| Bug | Cause | Fix |
|---|---|---|
| Screen stays LTR in Arabic | Activity doesn't apply the app language | `attachBaseContext` / app locales (§1) |
| Things stuck on the wrong side | `left`/`right` attributes | `start`/`end` (§2.1) |
| Arrows point the wrong way | Icon not mirrored | `autoMirrored` or `scaleX = -1` (§2.4) |
| Swipe/drag does the opposite action | `dX > 0` assumed to mean "toward start" | Normalise by direction (§2.7) |
| English text in Arabic | Hard-coded strings | `@string/...` + `values-ar` (§2.9) |
| Phone numbers / prices reversed | Numbers inside RTL text | Force LTR on those fields (§2.6) |

---

## 1. App-level setup (do once)

### 1.1 Manifest
```xml
<application
    android:supportsRtl="true"
    ... >
```
Without this, **nothing** mirrors. (This project already has it.)

### 1.2 Apply the *app* language, not the *phone* language

If users pick a language inside the app (like Aqarize does), each screen must use it — otherwise the screen follows the **phone** language and you get an English/LTR screen inside an Arabic app.

**Option A — per Activity (what this project uses):**
```kotlin
override fun attachBaseContext(newBase: Context?) {
    super.attachBaseContext(
        ContextWrapper(
            Utils.setAppLocale(
                newBase!!,
                Utils.sharedPreferenceInstance[SharedPreferenceUtility.APPLANGUAGE, ""]
            )
        )
    )
}
```
`Utils.setAppLocale` sets both the locale **and** `config.setLayoutDirection(locale)` — that second call is what makes the layout RTL.

> ⚠️ Every new Activity needs this override. Forgetting it is the #1 cause of "this one screen isn't Arabic".
> Fragments inherit it from their Activity (in `onAttach`, wrap the context the same way if the fragment inflates with its own context).

**Option B — modern, app-wide (AppCompat 1.6+):**
```kotlin
AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("ar"))
```
Applies to all activities and survives restarts (with `AppLocalesMetadataHolderService` in the manifest). No per-Activity override needed. Consider migrating to this.

### 1.3 Checking direction in code
```kotlin
// From any View (most reliable — reflects what is actually laid out)
val isRtl = view.layoutDirection == View.LAYOUT_DIRECTION_RTL

// From resources/config
val isRtl = resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL

// From the locale
val isRtl = TextUtilsCompat.getLayoutDirectionFromLocale(Locale.getDefault()) == ViewCompat.LAYOUT_DIRECTION_RTL
```
Prefer the **View** check inside adapters, gestures and custom views.

---

## 2. XML Views

### 2.1 Use start/end everywhere

| ❌ Don't | ✅ Do |
|---|---|
| `layout_marginLeft` / `Right` | `layout_marginStart` / `End` |
| `paddingLeft` / `Right` | `paddingStart` / `End` (or `paddingHorizontal`) |
| `gravity="left"` | `gravity="start"` |
| `layout_gravity="right"` | `layout_gravity="end"` |
| `layout_alignParentLeft` | `layout_alignParentStart` |
| `layout_toRightOf` | `layout_toEndOf` |
| `app:layout_constraintLeft_toLeftOf` | `app:layout_constraintStart_toStartOf` |
| `drawableLeft` / `drawableRight` | `drawableStart` / `drawableEnd` (`app:drawableStartCompat`) |

`paddingHorizontal` / `layout_marginHorizontal` are symmetric, so they're always safe.

Android Studio lint flags these: **Analyze → Inspect Code → "RtlHardcoded"**. Run it on a screen and fix every hit.

### 2.2 Text alignment and direction
```xml
<TextView
    android:layout_width="0dp"            <!-- or match_parent -->
    android:textAlignment="viewStart"     <!-- aligns to the layout's start side -->
    android:textDirection="locale" />     <!-- direction follows the app language -->
```
- `textAlignment="viewStart"` — follows the **layout** direction (right side in Arabic).
- `textAlignment="textStart"` — follows the **text's own** direction (an English title in an Arabic screen goes left). Usually you want `viewStart`.
- `gravity="start"` also works for wide TextViews.
- A `wrap_content` TextView doesn't need alignment — its *position* is decided by the parent.

### 2.3 Layout containers
- `LinearLayout horizontal` — children are laid out start→end, so they reverse automatically in RTL. ✅
- `ConstraintLayout` — mirrors automatically **if** you use `Start`/`End` constraints. ✅
- `RelativeLayout` — only with `alignParentStart`/`toEndOf` etc.
- `FrameLayout` — child `layout_gravity="end"` flips; `"right"` doesn't.
- `RecyclerView` with a horizontal `LinearLayoutManager` — reverses automatically in RTL (item 0 starts on the right). ✅
- `ViewPager2` — follows layout direction automatically. The old `ViewPager` does **not**.
- `HorizontalScrollView` — starts scrolled to the start side in RTL on modern Android; on old versions call `post { fullScroll(View.FOCUS_RIGHT) }` if needed.
- `ChipGroup` / `TabLayout` / `BottomNavigationView` — mirror automatically.

### 2.4 Icons
**Directional icons** (back/forward arrows, chevrons, "send", list bullets that point) must mirror. **Non-directional** icons (search, home, heart, pin, camera) must **not**.

Vector drawables:
```xml
<vector ...
    android:autoMirrored="true">   <!-- flips automatically in RTL -->
```
Only add `autoMirrored` to a shared drawable if **every** place using it should flip. If you can't touch the shared drawable, mirror the view locally:
```kotlin
if (isRtl) imageView.scaleX = -1f
```
(Material's `Icons.AutoMirrored` and `@drawable/arrow_right_24` in this project already have `autoMirrored="true"`.)

### 2.5 EditText / input
- Hints and typed text follow `textDirection` — set `android:textDirection="locale"` (or leave default; `firstStrongLtr` is the default and usually fine).
- Use `android:textAlignment="viewStart"` so the cursor starts on the correct side.

### 2.6 Numbers, phone numbers, emails, prices — keep them LTR
Phone numbers, emails, URLs, IBANs, codes must read left-to-right even in Arabic:
```xml
<EditText
    android:inputType="phone"
    android:textDirection="ltr"
    android:layoutDirection="ltr" />
```
For a mixed string in code, wrap the LTR part with a bidi isolate:
```kotlin
val price = BidiFormatter.getInstance().unicodeWrap("SAR 5,500")
textView.text = getString(R.string.price_label, price)
```
This project's country code picker uses `android:layoutDirection="ltr"` for this reason.

### 2.7 Gestures, translations and animations — the tricky one
`translationX`, `dX` in `ItemTouchHelper`, `scrollBy`, `ObjectAnimator("translationX")` are **always physical pixels: positive = right**. They do **not** flip in RTL.

Pattern: convert to a direction-neutral value, do your logic, convert back.
```kotlin
val isRtl = recyclerView.layoutDirection == View.LAYOUT_DIRECTION_RTL

// physical -> logical (positive = toward END in LTR terms)
val d = if (isRtl) -dX else dX

// ... clamp / threshold logic on d ...

// logical -> physical
foreground.translationX = if (isRtl) -clamped else clamped
```
And when ItemTouchHelper tells you the swipe direction:
```kotlin
val towardEnd = if (isRtl) ItemTouchHelper.LEFT else ItemTouchHelper.RIGHT
if (direction == towardEnd) { ... }
```
Alternatively declare relative flags: `makeMovementFlags(0, ItemTouchHelper.START or ItemTouchHelper.END)` — then `onSwiped` receives `START`/`END` instead of `LEFT`/`RIGHT`. (Translation math in `onChildDraw` still needs the manual flip.)

Same rule for: slide-in animations, drawer offsets, `PopupWindow` x offsets, `Gravity.LEFT/RIGHT` in code (use `Gravity.START/END`), and `Rect.left/right` comparisons on touch events.

### 2.8 Custom views and Canvas
`onDraw` coordinates are physical. Check `layoutDirection` and mirror your x math, or wrap the drawing:
```kotlin
if (layoutDirection == LAYOUT_DIRECTION_RTL) {
    canvas.save()
    canvas.scale(-1f, 1f, width / 2f, height / 2f)
    drawContent(canvas)          // draws mirrored
    canvas.restore()
    // draw TEXT outside the mirrored block, otherwise letters come out backwards
}
```
Also override `onRtlPropertiesChanged()` if your view caches positions.

### 2.9 Strings
- **No hard-coded text** in XML (`android:text="Pin"`) or code (`"Unpin"`) — always `@string/…` with a `values-ar/strings.xml` entry.
- Data binding: ``@{x ? `Unpin` : `Pin`}`` → `@{x ? @string/unpin : @string/pin}`.
- Use placeholders, never concatenation, because word order changes in Arabic:
  ```xml
  <string name="units_count">%1$d units</string>      <!-- ar: "%1$d وحدة" -->
  ```
- Plurals: `<plurals>` — Arabic has six plural forms (zero, one, two, few, many, other).
- Dates/times: format with the app `Locale`, or use `DateUtils.getRelativeTimeSpanString(...)` which is already localised.

---

## 3. Jetpack Compose

Compose is RTL-aware by default: it reads `LocalLayoutDirection`, which comes from the Activity's configuration. **§1.2 still applies** — if the Activity's context isn't Arabic, Compose isn't either.

### 3.1 Read / force the direction
```kotlin
val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

// Force a direction for a subtree (e.g. keep a phone number LTR)
CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    Text("+966 50 123 4567")
}
```

### 3.2 Start/end in modifiers and alignment
| ❌ Don't | ✅ Do |
|---|---|
| `Modifier.padding(left = 8.dp)` | `Modifier.padding(start = 8.dp)` |
| `Modifier.absolutePadding(...)` (only for truly physical needs) | `Modifier.padding(start/end)` |
| `Alignment.Left` / `Alignment.CenterStart`… use `Start` versions | `Alignment.Start`, `Alignment.CenterStart`, `Alignment.TopEnd` |
| `Arrangement.Absolute.Left` | `Arrangement.Start` |
| `Modifier.absoluteOffset(x = 10.dp)` | `Modifier.offset(x = 10.dp)` (auto-flips) |

- `Row` lays out start→end → reverses in RTL automatically.
- `LazyRow` starts at the start side automatically.
- `Modifier.offset { IntOffset(x, 0) }` (lambda version) is **not** auto-mirrored in all cases — check `LocalLayoutDirection` and negate `x` yourself.
- `Modifier.graphicsLayer { translationX = … }` is **physical** → flip manually, same as Views (§2.7).

### 3.3 Icons
```kotlin
Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)   // flips in RTL
Icon(Icons.Filled.Search, contentDescription = null)                     // never flips
```
`Icons.Filled.ArrowBack` (non-AutoMirrored) is deprecated precisely because it doesn't flip.
For your own painter: `Modifier.scale(scaleX = if (isRtl) -1f else 1f, scaleY = 1f)`, or `ImageVector.Builder(autoMirror = true)`.

### 3.4 Text
```kotlin
Text(text, textAlign = TextAlign.Start)          // Start = right in RTL (not TextAlign.Left)
Text(price, style = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr))
```
`TextAlign.Left/Right` are physical — avoid them.

### 3.5 Swipe to dismiss
```kotlin
val state = rememberSwipeToDismissBoxState(
    confirmValueChange = { value ->
        when (value) {
            SwipeToDismissBoxValue.StartToEnd -> { onDelete(); true }     // logical, auto-RTL
            SwipeToDismissBoxValue.EndToStart -> { onShowActions(); false }
            else -> false
        }
    }
)
SwipeToDismissBox(state, backgroundContent = { /* use Alignment.CenterStart / CenterEnd */ }) { Row(...) }
```
`StartToEnd` / `EndToStart` are logical, so RTL just works. If you write your own `draggable`/`anchoredDraggable`, the delta is **physical** — negate it when `isRtl`, exactly like §2.7.

### 3.6 Canvas
`Canvas`/`drawBehind` coordinates are physical. Mirror with:
```kotlin
Canvas(Modifier.fillMaxWidth()) {
    withTransform({ if (isRtl) scale(-1f, 1f, pivot = center) }) { drawProgressBar() }
}
```
Draw text outside the mirrored transform.

---

## 4. Testing RTL

1. **In-app:** switch the app language to Arabic **while the phone stays English** — this catches missing `attachBaseContext` (§1.2).
2. **Developer options → "Force RTL layout direction":** mirrors every app without changing language. Good for quickly finding `left`/`right` bugs.
3. **Pseudo-locale `ar-XB`:** enable `pseudoLocalesEnabled true` in `buildTypes.debug`, then pick "English (XB)" / "العربية (XB)" in phone settings. It shows RTL with reversed English text so you can spot un-translated strings.
4. **Layout preview:** in Android Studio's layout editor, set the locale dropdown to Arabic or toggle "Preview Right to Left Layout".
5. **Compose preview:** `@Preview(locale = "ar")`.
6. **Lint:** `RtlHardcoded`, `RtlSymmetry`, `RtlEnabled`, `HardcodedText`.

### Screen checklist
- [ ] Activity applies the app language (§1.2)
- [ ] No `left`/`right` attributes (lint `RtlHardcoded` is clean)
- [ ] Text aligned with `viewStart` / `TextAlign.Start`
- [ ] Back/forward arrows and chevrons point the right way
- [ ] Swipes, drags, slide animations go the right way and trigger the right action
- [ ] Phone numbers, emails, prices, codes still read LTR
- [ ] No hard-coded strings; Arabic translations exist
- [ ] Horizontal lists start from the right
- [ ] Pop-ups/menus open on the correct side

---

## 5. Worked example — AI Chats list (`AgentSessionListActivity`)

What was wrong in Arabic, and the fix for each:

| # | Problem | Where | Fix |
|---|---|---|---|
| 1 | Screen followed the **phone** language, so it stayed English/LTR inside an Arabic app | `AgentSessionListActivity.kt` | Added the `attachBaseContext(Utils.setAppLocale(...))` override (§1.2) |
| 2 | In RTL the Delete panel (`start`) is on the right and Pin/Rename (`end`) on the left — but the swipe code assumed "drag right = delete". Dragging right showed Pin/Rename **and deleted the chat** | `util/ChatSwipeCallback.kt` | Normalised `dX` by direction; delete direction is `LEFT` in RTL (§2.7) |
| 3 | An "open" row was always translated `-panelWidth` (left) | `adapter/SessionListAdapter.kt` | `+panelWidth` in RTL |
| 4 | "Your AI conversations, always here." and `` `Pin` ``/`` `Unpin` `` were hard-coded English | `activity_agent_session_list.xml`, `item_agent_session.xml` | `@string/your_ai_conversations`, `@string/pin`, `@string/unpin` + Arabic (§2.9) |
| 5 | Back arrow `ic_back_white_bg` isn't auto-mirrored (and is shared by 7 layouts) | `AgentSessionListActivity.kt` | `ivBack.scaleX = -1f` in Arabic, locally (§2.4) |

What already worked (because the XML used start/end): avatar and title order, `marginStart`, `layout_gravity="end"` panels, the FAB (`bottom|end` → bottom-left in Arabic), the chip row and the pinned header.

Still English (translation, not RTL): the relative times ("5 mins ago") from `formatMessageTime2` in `utils/DateUtility.kt` — a candidate for `DateUtils.getRelativeTimeSpanString` or `<plurals>`.
