# How the AI greeting entrance animation works

This guide walks through the animation that plays when the AI agent's default greeting
(`🤖 How can I assist you today? ✨`) appears in the chat. It covers what each part does and
why it is written that way, so you can reuse the ideas elsewhere.

Files involved:

- `app/src/main/java/com/qarat/a3qarat/adapter/agent/agentChat/GreetingEntranceAnimator.kt`: the animation itself
- `app/src/main/java/com/qarat/a3qarat/adapter/agent/agentChat/AgentChatAdapter.kt`: where it is started
- `app/src/main/res/layout/layout_item_chat_bot_second_user.xml`: the row layout being animated

---

## 1. What you see

| Time (ms)   | What happens                                                                   |
|-------------|--------------------------------------------------------------------------------|
| 0 – 500     | Bot icon spins from -180° to 0°, grows from 0 to full size, overshoots a bit   |
| 250 – 800   | Bubble grows from 30% size out of the corner next to the icon and slides in    |
| 550 – ~1700 | Text appears one character at a time (typewriter)                              |
| ~1700 – 2100| Icon pulses (1 → 1.25 → 1) and the copy button fades in                        |

The steps **overlap** on purpose. If each one waited for the previous one to finish, it would
feel slow and mechanical. The overlap makes it read as one smooth motion.

---

## 2. Background: how Android view animation works

Every `View` has properties you can change at any time **without** affecting layout:

| Property                     | Meaning                                     |
|------------------------------|---------------------------------------------|
| `alpha`                      | 0 = invisible, 1 = fully visible            |
| `scaleX`, `scaleY`           | 1 = normal size, 0 = nothing, 1.25 = bigger |
| `rotation`                   | degrees                                     |
| `translationX`/`Y`           | offset in pixels from the laid-out position |
| `pivotX`, `pivotY`           | the point that scale/rotation happen around |

These are **draw-time** transforms. The view keeps its laid-out size and position, and
neighbouring views do not move. That is why they are cheap and safe to animate.

An animation is just "change one of these numbers a little, every frame, over N milliseconds".
Android's tools for that:

- **`ValueAnimator`**: produces numbers from A to B over time and calls you on every frame.
  You decide what to do with each number.
- **`ObjectAnimator`**: a `ValueAnimator` that also writes the number into a view property for
  you, e.g. `ObjectAnimator.ofFloat(view, View.ALPHA, 1f)`.
- **`PropertyValuesHolder`**: lets one `ObjectAnimator` animate several properties at once
  (scale X + scale Y + rotation + alpha together).
- **`AnimatorSet`**: plays several animators together or one after another.
- **Interpolator**: decides the *shape* of the motion over time:
  - `LinearInterpolator`: constant speed
  - `DecelerateInterpolator`: fast start, slow finish
  - `OvershootInterpolator(t)`: goes past the target, then settles back. Bigger `t` means
    more bounce. This is what gives the "springy" feel.

If you give only an end value (`ofFloat(view, View.ALPHA, 1f)`), the animator starts from
whatever the property is **right now**. So the pattern is:

1. Set the views to their "before" state by hand.
2. Animate them to their normal state.

---

## 3. The animator class, step by step

```kotlin
class GreetingEntranceAnimator(
    private val icon: View,       // the small bot icon card
    private val bubble: View,     // the message bubble container
    private val text: TextView,   // the message text
    private val extras: List<View> // things to fade in at the end (copy button)
)
```

It takes plain `View`s rather than the binding class, so it knows nothing about this specific
layout and could be reused on another row.

### 3.1 Put everything in its "before" state

```kotlin
icon.apply { scaleX = 0f; scaleY = 0f; rotation = -180f; alpha = 0f }
bubble.apply { scaleX = 0.3f; scaleY = 0.3f; alpha = 0f; translationX = if (rtl) distance else -distance }
extras.forEach { it.alpha = 0f }
hideTextFrom(fullText, 0)   // all text hidden
```

- The icon starts invisible, tiny and turned half a circle back.
- The bubble starts at 30% size, invisible, and shifted 24dp toward the icon.
- `distance = 24 * density` converts 24dp into pixels, because `translationX` is in pixels.
- **RTL:** in Arabic the icon is on the right, so the bubble is shifted the other way.

### 3.2 Wait for layout before using sizes

```kotlin
bubble.doOnPreDraw {
    bubble.pivotX = if (rtl) bubble.width.toFloat() else 0f
    bubble.pivotY = 0f
    ...
}
```

By default a view scales around its **centre**. We want the bubble to grow out of its **top
corner next to the icon**, like it comes out of the bot. That needs `pivotX`/`pivotY`, and for
RTL `pivotX` needs the bubble's `width`.

A freshly bound RecyclerView row has not been measured yet, so `width` is still 0.
`doOnPreDraw { }` runs the block just before the first frame is drawn, when layout is done
and the sizes are real. All the animators are built inside it for that reason.

### 3.3 Icon: spin + pop

```kotlin
val iconIn = ObjectAnimator.ofPropertyValuesHolder(
    icon,
    PropertyValuesHolder.ofFloat(View.SCALE_X, 1f),
    PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f),
    PropertyValuesHolder.ofFloat(View.ROTATION, 0f),
    PropertyValuesHolder.ofFloat(View.ALPHA, 1f)
).apply { duration = 500; interpolator = OvershootInterpolator(2.5f) }
```

Four properties move together in one animator. With `OvershootInterpolator(2.5f)` the icon
grows a little past full size and turns a little past 0° before settling. That overshoot is
the "pop".

### 3.4 Bubble: spring out of the icon

```kotlin
val bubbleIn = ObjectAnimator.ofPropertyValuesHolder(
    bubble,
    PropertyValuesHolder.ofFloat(View.SCALE_X, 1f),
    PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f),
    PropertyValuesHolder.ofFloat(View.TRANSLATION_X, 0f),
    PropertyValuesHolder.ofFloat(View.ALPHA, 1f)
).apply { duration = 550; startDelay = 250; interpolator = OvershootInterpolator(1.6f) }
```

- `startDelay = 250`: starts while the icon is still popping, which is the overlap.
- A softer overshoot (1.6) than the icon, because a big bubble bouncing hard looks wobbly.

### 3.5 Typewriter text without changing the text

This is the most interesting part. The obvious way to do a typewriter is:

```kotlin
text.text = fullText.substring(0, n)   // DON'T
```

That has three problems:

1. **The bubble resizes on every letter.** It is `wrap_content`, so it grows as text is added
   and jitters across lines.
2. **Copy breaks.** Tapping copy mid-animation would copy half a sentence.
3. **Emoji break.** An emoji like 🤖 is *two* `Char`s in Kotlin (a "surrogate pair").
   Cutting between them shows a broken � symbol.

What the code does instead: the **full** text is always set, and the part not revealed yet
is drawn **invisible** using a span.

```kotlin
private fun hideTextFrom(fullText: CharSequence, start: Int) {
    text.text = SpannableString(fullText).apply {
        if (start < length) setSpan(HiddenTextSpan(), start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
}

private class HiddenTextSpan : CharacterStyle(), UpdateAppearance {
    override fun updateDrawState(tp: TextPaint) {
        tp.alpha = 0
    }
}
```

- A **span** is styling attached to a range of characters (bold, colour, link...).
  `SpannableString(fullText)` copies the existing spans too, so the bold text from
  `toBoldSpannable()` and any links are kept.
- `HiddenTextSpan` sets the paint's **alpha to 0** for its range, so those characters take up
  space but are not drawn. The bubble is full size from the first frame.
- Why `alpha = 0` and not `ForegroundColorSpan(Color.TRANSPARENT)`? Colour emoji ignore the
  text colour (they are little pictures), so a transparent colour would leave 🤖 and ✨
  visible from the start. Paint alpha also applies to emoji.
- `UpdateAppearance` tells TextView this span only changes how text is drawn, not its size,
  so re-applying it is cheap.

Driving it:

```kotlin
val codePoints = Character.codePointCount(fullText, 0, fullText.length)
val typing = ValueAnimator.ofInt(0, codePoints).apply {
    duration = (codePoints * 35L).coerceIn(600L, 1400L)
    startDelay = 550
    interpolator = LinearInterpolator()
    addUpdateListener {
        val end = Character.offsetByCodePoints(fullText, 0, it.animatedValue as Int)
        hideTextFrom(fullText, end)
    }
    doOnEnd { text.text = fullText }
}
```

- It counts **code points** (real characters, emoji count as 1), not `Char`s, and converts
  back with `offsetByCodePoints`. That way the reveal never splits an emoji in half.
- About 35 ms per character, but never under 0.6 s or over 1.4 s, so a very short or very
  long greeting still feels right.
- `LinearInterpolator`: typing at a steady speed looks natural. A bouncy curve would not.
- `doOnEnd` puts back the plain text with no hidden span.

### 3.6 Finish: pulse + fade in the extras

```kotlin
val pulse = ObjectAnimator.ofPropertyValuesHolder(
    icon,
    PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.25f, 1f),
    PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.25f, 1f)
).apply { duration = 400; interpolator = DecelerateInterpolator() }
```

Giving **three** values (`1f, 1.25f, 1f`) makes the animator pass through all of them:
grow, then shrink back. That is a pulse, like the bot saying "done!".

### 3.7 Choreography with `AnimatorSet`

```kotlin
running = AnimatorSet().apply {
    play(iconIn).with(bubbleIn).with(typing)
    play(pulse).with(extrasIn).after(typing)
    start()
}
```

- `play(a).with(b)` means start together. Each animator's own `startDelay` creates the overlap
  (0 / 250 / 550 ms).
- `play(c).after(typing)` means start when typing ends.

Read it as: *"icon, bubble and typing start together (each with its own delay); when the
typing is done, pulse and fade in the copy button."*

---

## 4. Safe cancelling (important in RecyclerView)

RecyclerView **reuses** row views. The row that shows the greeting can later be recycled to
show a different message, maybe while the animation is still running. Without cleanup, that
other message could appear at 30% size, invisible or half-typed.

```kotlin
fun cancel() {
    generation++
    running?.let { running = null; it.cancel() }
    icon.apply { scaleX = 1f; scaleY = 1f; rotation = 0f; alpha = 1f }
    bubble.apply { scaleX = 1f; scaleY = 1f; translationX = 0f; alpha = 1f }
    extras.forEach { it.alpha = 1f }
    // remove any HiddenTextSpan still on the text
}
```

`cancel()` stops the animation **and resets every view to normal**. Rule of thumb: whatever
your animation changes, your cancel must put back.

**The `generation` counter** handles a subtle case. `doOnPreDraw { }` is a callback waiting
for the next frame. If `cancel()` is called *before* that frame (a very fast scroll), the
callback would still fire later and start the animation on a row that now shows a different
message. So:

```kotlin
val myGeneration = generation   // remember the "ticket number" at start
bubble.doOnPreDraw {
    if (myGeneration != generation) return@doOnPreDraw   // cancelled since → do nothing
    ...
}
```

Every `cancel()` bumps the number, so old pending callbacks see a mismatch and do nothing.

---

## 5. How it is applied in the adapter

In `AgentChatAdapter.kt`:

```kotlin
class AgentChatAdapter : ListAdapter<ChatItem, ChatViewHolder>(Diff()) {
    private var greetingEntrancePlayed = false
    ...

    inner class SecondUserSimpleMessageViewHolder(
        private val bi: LayoutItemChatBotSecondUserBinding
    ) : ChatViewHolder(binding = bi) {
        private val greetingEntrance =
            GreetingEntranceAnimator(bi.cvIcon, bi.clMessage, bi.tv, listOf(bi.ivCopy))

        override fun bind(item: ChatItem) {
            greetingEntrance.cancel()                     // 1. clean up whatever this row was doing
            bi.tv.text = item.getTextMessage(getContext()).toBoldSpannable()
            ... // existing copy-button code
            if (!greetingEntrancePlayed &&
                item.message == UiText.TextRes(R.string.ai_agent_welcome_message)) {
                greetingEntrancePlayed = true             // 2. only once
                greetingEntrance.start()                  // 3. play
            }
        }
    }
}
```

Key decisions:

1. **One animator per ViewHolder.** It is created once with the holder's views and reused on
   every `bind`, so nothing new is allocated per row.
2. **`cancel()` first in `bind`.** That cleans up a recycled row before it shows new content.
   It must come *before* setting the new text: cancelling triggers the typing animator's
   `doOnEnd`, which sets the *old* text, and the next line then overwrites it with the new
   one.
3. **How the greeting is recognised.** The ViewModel creates the greeting as
   `UiText.TextRes(R.string.ai_agent_welcome_message)` (`AIAgentViewModel.showGreetingsIfHistoryListEmpty`).
   `UiText.TextRes` is a `data class`, so `==` compares the resource id. No new flag on
   `ChatItem` was needed, and it works in English and Arabic because it compares the id, not
   the text.
4. **Play once.** `greetingEntrancePlayed` lives in the **adapter**, not the ViewHolder.
   Scrolling away and back re-binds the row (maybe in a different holder), and without this
   flag it would replay every time. A new chat screen creates a new adapter, so it plays
   again there, which is what we want.

---

## 6. Ideas to try (good exercises)

- **Change the feel:** try `OvershootInterpolator(4f)` on the icon for a crazier bounce, or
  `BounceInterpolator()` on the bubble.
- **Speed:** change `35L` (ms per character) in the typing animator.
- **Slide up instead of sideways:** animate `TRANSLATION_Y` from `+distance` to 0 on the bubble.
- **Shimmer:** after the typing ends, animate a `LinearGradient` shader across `tv.paint`.
- **Respect "Remove animations":** check `ValueAnimator.areAnimatorsEnabled()` (API 26+) and
  skip `start()` when the user turned animations off in accessibility settings. Android
  already speeds up animators to finish instantly in that case, but skipping is cleaner.

## 7. Quick reference

| Want to…                              | Use                                          |
|---------------------------------------|----------------------------------------------|
| Animate one property                  | `ObjectAnimator.ofFloat(view, View.X, end)`  |
| Animate several properties together   | `ofPropertyValuesHolder(view, pvh1, pvh2…)`  |
| Animate a custom value (counter, etc.)| `ValueAnimator.ofInt/ofFloat` + update listener |
| Sequence / overlap animations         | `AnimatorSet` + `play().with().after()` + `startDelay` |
| Change where scale/rotation centre is | `pivotX` / `pivotY`                          |
| Need real view sizes first            | `view.doOnPreDraw { }`                       |
| Hide part of text but keep layout     | A span that sets `TextPaint.alpha = 0`       |
| Handle emoji safely                   | Count with `Character.codePointCount`        |
| Animate safely in RecyclerView        | Cancel + reset in `bind()`, "played" flag in adapter |
