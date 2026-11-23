# Webshelf – Agent Instructions

## Requirements are the source of truth
- `REQUIREMENTS.md` defines what Webshelf does. Read it before starting any feature work.
- **Keep it in sync, in the same change:** whenever the user answers a question, changes or drops a
  requirement, or an implementation forces a deviation (e.g. an API limitation), update
  `REQUIREMENTS.md` *before* finishing the task — never only in chat or in code comments.
- How to update:
  - Edit the affected requirement in place (keep its ID, e.g. `FR-24`); never reuse a deleted ID.
  - New requirements get the next free ID in their section.
  - Add a dated line to the **Decision Log** (section 10) stating what changed and why.
  - Resolve or add items in **Remaining Open Points** (section 9); do not leave `❓` markers for decided items.
- If code and `REQUIREMENTS.md` disagree, do not silently pick one — point out the mismatch and ask the user.
- Reference requirement IDs in commit messages and PR descriptions (e.g. `FR-30: pin shortcuts`).

## Project conventions
- Kotlin, Jetpack Compose, Material 3, minSdk 29; MVVM/UDF, Hilt, Coroutines/Flow, Room, Navigation 3.
- Container isolation uses the androidx.webkit Multi-Profile API only (no fallback).
