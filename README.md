# Witch's Atelier

Draw your spells. A magic mod for Minecraft inspired by Witch Hat Atelier: ink a sigil, signs around it, close the ring.

**2.0.0: The Atelier Update.** A 2.0 server needs 2.0 clients.

Minecraft 1.21.1 · NeoForge or Fabric · [Wiki](https://fimkov.github.io/witchsatelier-wiki/) · [Changelog](CHANGELOG.md)

## Features

- **Drawing magic.** Draw glyphs by hand on any block face, on paper, in a Palm Quire, on shoes, on artifacts and on armour and weapons. The spell wakes the moment the ring closes and stops when the ring breaks. 8 sigils and 27 signs in their canon shapes; how you draw matters: a bigger ring is a stronger spell, a careless hand misfires. Ink will not take under water.
- **Drawing that looks like drawing.** Drawing screens show the paper, quire, sole or artifact held close in your arms, with your hand holding the pen. You draw crouched, on your belly, at a table, on a ledge, on one knee or cross-legged, and books open and shut in your hands.
- **Spellbuilding.** Rings inside rings, sigils mixed in lunes, region signs, struck-through signs, Tread glyphs and chains of glyphs that light in a wave or wait for a step or redstone.
- **Grimoires.** Old books of spells to copy, from Pillar of Flame to Windowway portals, two volumes of attack spells, the Earthworks volume, and a Witch's Grimoire of your own to draw, name and share.
- **Glyphs on gear.** Draw a ring on a helmet, chestplate or leggings and a row of linked rings on a sword or axe: a lasting spell stays lit while the piece is worn or held, an attack fires at whoever the weapon hits or whoever strikes you. They wear off with use and wash off in water.
- **Earthworks.** Mining glyphs from the same signs: Wall Breaker, Breaker's Stair, Vein Unravelling, Shoring Seal and Boulder Stretch Rope. Draw one on a pickaxe or shovel head and fire it by using the tool on stone.
- **Glyphs that last.** Lasting spells work while the glyph is whole; rain washes ordinary ink and feet scuff it. Glyph Plates keep a spell going on any side of a block. A prepared page whose spell goes off once is kept: press V again a second later.
- **Inks and tools.** Conjuring, waterproof, invisible and lasting inks from Silverwood, forbidden blood ink, pens, wands, needles, a squat Inkwell and a rag.
- **Artifacts from the manga**, crafted dormant and woken by drawing their glyph: Sylph shoes with a hover seal and a drive seal on each sole, the Mirror Mantle that borrows an animal's look, the Vapor Bubble that pours water from the air, Windowways and their waymarked network, the Guidance Orb and more.
- **Witches' hats** after the anime, swaying as you move, and the Brimhat's Hat, Coco's disguise.
- **The Pact.** Brimhats, each in one of three masks, cast real glyphs and would rather recruit you than kill you. Forbidden magic draws the Knights Moralis, who fight with spells and the Silver-White Capture Pennant, never kill, and take your memory of it in the rite of forgetting.
- **The Stranger.** Iguin, cross-legged beside a trunk of books, hands you a book and a pen with a vial of ink capped on top: use the pen in the air to pull the ink off.
- **Storybook effects.** Every spell is drawn in ink lines that draw themselves.

Everything in detail, with every glyph, is on the [wiki](https://fimkov.github.io/witchsatelier-wiki/).

## Compatibility

On NeoForge: Create (plates on contraptions, the Glyph Press), Create Aeronautics (Sable), Iris and shader packs, Sodium and Embeddium, dynamic lights, WATUT, EMI and JEI.

On Fabric: JEI, and Mod Menu, whose button opens the settings (they are kept in `config/witchsatelier-client.json` and `config/witchsatelier-server.json`). Claims of FTB Chunks, Open Parties and Claims, and mods that use the Common Protection API are heeded. Fabric API is needed.

## Build

```bash
./gradlew build
```

Run the client with `./gradlew runClient`, tests with `./gradlew test` and `./gradlew runGameTestServer`.

## License

MIT, see [LICENSE](LICENSE).
