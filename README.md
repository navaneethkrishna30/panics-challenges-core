<img src="src/main/resources/assets/challenge-core/icon.png" width="128" align="right" alt="Logo: a grass block split by lava">

# Panic's Challenges Core

The shared part of the challenge mods. It turns challenges on and off, remembers which player each one affects, and shows that at the top right of the screen.

Inside the game and in code it is called `challenge-core`.

You don't install it yourself. It is packed inside each challenge mod, and the game loads the newest copy once.

## Commands

Everyone can use `/challenge` to see all challenges. The rest needs operator rights.

| Command | What it does |
|---|---|
| `/challenge` | Lists every challenge, whether it is on, and for whom |
| `/challenge start <id>` | Turns it on for everyone, also for players who join later |
| `/challenge start <id> <players>` | Turns it on for these players only. More can be added the same way |
| `/challenge stop <id>` | Turns it off |
| `/challenge stop <id> <players>` | Frees these players. It goes off when nobody is left |
| `/challenge stop all` | Turns everything off |
| `/challenge set <id> <number>` | Changes its number, such as the seconds between two swaps |
| `/challenge pause <id>`, `/challenge resume <id>` | Takes a break and remembers the players |

In the list, hover over a name to see what it does. Operators can click `[start]` or `[stop]`.

Every challenge is off in a new world. What is on is saved with the world.

## The list at the top right

One line per challenge that is on, with the players it affects.

- Green mark: it affects you.
- Grey mark: it only affects others.
- Yellow mark: it is paused.

It moves down while you have potion effects and hides with F1 and F3. Players without the mod can still play, they just don't see the list.

## Adding a challenge

Register it once in the mod's initializer, then ask before doing anything:

```java
private final Challenge challenge = Challenge.register("damage-swap", "Damage Swap", "Take damage and swap places.")
        .onStart(server -> {})   // off to on
        .onChange(server -> {})  // any change: pause, another player
        .onStop(server -> {});   // on to off

if (challenge.affects(player)) { /* ... */ }
```

A challenge can have one number that people change with `/challenge set`: `.setting(60, 5, 3600, n -> "every " + n + " s")` gives the normal value, the lowest, the highest and what it means. `challenge.value(server)` reads it.

`Args` has command arguments that work on 26.3 and on 26.4.

The commands and the list then work by themselves. Code can also start and stop challenges, for example to give a player a random one: `Challenge.all()`, `challenge.start(server, players)`, `challenge.stop(server, players)`. On the client, `ClientChallenges.affectsMe("damage-swap")` answers for the player at that computer.

## Build

Needs Java 25. `./gradlew publish` puts it in `build/repo`. Copy the contents of that folder into `libs` of a challenge mod, whose `build.gradle` then has:

```groovy
repositories { maven { url = file("libs") } }
dependencies { implementation include("dev.challengecore:challenge-core:1.1.1") }
```

## License

[MIT](LICENSE.txt). You can freely use, copy, change and share this code, also in your own mods, modpacks and videos. In return, credit it with a link to this repository: <https://github.com/navaneethkrishna30/panics-challenges-core>. The license text has that link, so keep the text with every copy.
