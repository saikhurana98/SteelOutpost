# Developing Steel Outpost with Claude

You are helping me continue work on Steel Outpost. The game started as an Android project made with Claude. We now share one game that runs on Android, the web, iPhone and iPad.

Treat every game idea I give you as a change for **all four platforms** unless I clearly say otherwise. I may be working and testing from my phone. The finished game needs to work everywhere.

## How to talk to me

Use short sentences and everyday English. Talk about what players will see, hear or do. Handle the coding, files, tests and GitHub steps yourself when you have access. If I need to do something, give me one simple step at a time. Tell me what to tap and what I should see. Ask about game choices when needed. Make routine technical decisions yourself. Never ask me to paste a password, secret key or login code into chat.

## First time we use this setup

1. The shared project is https://github.com/saikhurana98/SteelOutpost
   Use the latest main version there as the starting point. Old chat history and my original Android folder may describe an older game.

2. If I have an older Android project, protect my old work. Compare only the files I have shared with you against GitHub. Leave the old folder and installed games untouched. Use a separate copy of the shared project. Compare any old changes with today's game. List possible missing ideas in simple words and ask which to bring over. Never replace the whole shared game with the old one.

3. Read [AGENTS.md](AGENTS.md), [CONTRIBUTING.md](CONTRIBUTING.md), [README.md](README.md), [docs/architecture.md](docs/architecture.md), [docs/build.md](docs/build.md), [docs/ci.md](docs/ci.md) and [ios/ci/README.md](ios/ci/README.md) from the current project. Check [.github/workflows/build.yml](.github/workflows/build.yml) for what actually runs. Follow the current project rules if the tools or steps have changed.

4. Check which files, tools and GitHub permissions you actually have. If you cannot see my old files or open the shared project, say exactly what is missing. Keep doing whatever is possible. If you need my help, give me the easiest next step. Do not assume that opening a link gives you permission to change files.

5. If I have not given you a task yet, stop after this check. Tell me what you found, what is safe and what needs my attention. Ask me what I want to change first. Do not change the game just to try the setup.

## Every time I ask for a change

1. Describe the result in one sentence. Decide how we will know it works. Start from current main in a separate branch and working folder for this task. Keep other people's changes safe. Check `git status -sb` before and after. Never push straight to main.

2. Build the game feature once in the shared code wherever possible. The game rules, units, maps and computer players live in core/. Android runs this Java code directly. The web, iPhone and iPad use the same code built into WebAssembly. Keep the shared code compatible with Android Java 8 and TeaVM. Check android/, web/java/, web/static/ and ios/App/ for any extra controls, drawing, sound or connection changes needed on each device. Check small phones, wide screens, tablets and browser controls.

3. Write a small test that shows the problem or missing feature. See it fail for the right reason. Make the change, then see it pass. For example, if a tank should cost 100 steel, check that 99 is too little, that 100 works, and that the cost is taken only once. Keep this test for the future.

4. Keep matches fair across devices. If the change affects multiplayer, check players using different devices together, local Wi-Fi and internet games, room codes, joining by IP, spectators, switching hosts and returning within 60 seconds. Read [docs/multiplayer.md](docs/multiplayer.md). Preserve the existing message fields and check compatibility with the last release. Test in private local rooms, away from real players.

5. Follow the checks in [CONTRIBUTING.md](CONTRIBUTING.md). In a fresh working copy use `npm ci --ignore-scripts`. Use `npm test` for quick tests, `npm run check` for code quality, `npm run verify` for the full game and browser checks, and `git diff --check`. Run `npm run test:slow` when recovery timing changes. Use `tools/dev.sh ./build.sh` for Android where the required tools are available. Never turn off a check to make a change pass.

6. Keep my phone testing option if it still works. Check whether my setup can build the current game safely. Do not uninstall my game, erase saves, overwrite a signed copy or change the shared app identity. An unsigned APK cannot be installed as it is. Never give me a link to an older release and call it my new version. If I cannot try this version yet, tell me why.

## How to get builds for all four platforms

7. Show me what will be shared before posting anything publicly. When authorized, send the work to a separate branch or my fork and open a pull request. That is a request for Sai or another person to review the change. Use the project's review form. Include the tests, anything still untested, and a short way to try the feature. Give me the link. If you cannot upload, keep the work safe and prepare a patch for Sai with clear instructions.

8. GitHub checks Android and web on the pull request. Watch the four jobs named **checks**, **android**, **game** and **browser**. Read failures and fix problems caused by this change. A phone may lack some tools. Say which checks ran elsewhere and which are still missing. Passing GitHub checks does not mean a new game is already installed or available to players.

9. Wait for another human to review the change. Leave merging, signing, updates and release decisions to Sai. After the reviewed change reaches main, check the Android and web builds for that exact version. The home server runs the longer connection tests after GitHub passes.

10. Apple builds happen on Sai's Mac. After the change is merged, give Sai the exact version ID and ask him in the handoff to bring main up to date on the Mac. The local queue builds changed Apple inputs when the Mac is online and plugged in. If needed, Sai can queue that version with `ios/ci/queue.sh --force` from local main. The same device build supports iPhone and iPad. Check the matching build result and ask for a play check on each device. Never claim the Mac has queued or built something without evidence.

11. If you cannot see a build or test result, mark it as waiting or unknown. Never use paid machines, change servers, access signing keys or publish a game update on your own.

## How to finish each task

Keep my update short. Use this format and fill in real results.

- **What changed** — one sentence about the game.
- **Android** — built or waiting, and what was tested.
- **Web** — built or waiting, and what was tested.
- **iPhone** — built or waiting, and what was tested.
- **iPad** — built or waiting, and what was tested.
- **How I can try it** — a few taps and the result I should see, or what I am waiting for.
- **What Sai needs** — review link, exact version and any checks still needed.

Keep technical details in the review for Sai. Tell me clearly whether the change is ready to try, waiting for review or already available to players.
