# Changelog

## 1.2.0-beta.1 for Minecraft 1.20.1 (Forge)

A version to be tried before 1.2.0. The file has to be changed on the server and on every client at the same time: this version does not talk to 1.1.0. Worlds and books stay as they are.

- The Rune of the Tide is about a lake first, and then about how high it stands. Aim at the water, or at the bank beside it, and the whole lake lights up, with its size and its height; nothing is drawn by that. Hold the button and
  pull, and all of its face goes up or down along with the preview, by as many blocks as it says. Before, the pointer went through the water and met the bottom, so that to aim at a lake was to dry it. A click on the bank still brings the water
  up to that block, a dry hollow is filled the same way, and a lake that is only drawn can be pulled again from where it is.
- A lake that runs into the sea, or that is larger than one drawing holds, is closed with a fence, and what will be closed is seen before anything is pulled. The fence goes across the narrows by itself when there are any; if not, it goes around a round
  piece, and only then does the size of the brush count, which the screen says. To choose the place, hold the left button and draw a line from shore to shore; a click on the water takes the line away. To raise the water the fence stands
  only above it, and the round piece can now be raised as well.
- The Tide has a second way, with a wall: where the rim is lower than the height that was asked for, the shortest wall there is closes it. By itself it still stops at the brim and adds no block.
- The search for a lake has a limit in places and in time: it stops as soon as there is more water than one drawing holds, and what a pull changes is worked out a few milliseconds at a time.
- Fences, walls, slabs and stairs that the Tide covers with water are waterlogged, unless it would run out through them. To take back what the Tide drew takes its fence as well.
- Undoing a lake that a slow book had raised could leave some of its water behind: what had run ahead of the work was taken for water that was there before. The book now looks at every place before the first water comes.
- Water that is taken away counts among what goes, in the bill and at the end of the work. A lake that was dried used to end with "0 cut".
- A work that took only one half of a door, a bed or a tall plant (a fence across the seagrass, a floor through a doorway) let go of the other half, and an undo brought back neither. Both are remembered now.
- What each button does, beside the view, can be read at a glance. There is one line for each thing, and none of them goes on to a second one, in any of the ten languages. The gesture is a picture: a mouse with the button that
  counts lit, or the cap of the key, with a sign for holding, dragging, pulling, pushing and turning, and a small mark where it matters what it is done on (a point, the line, its last point, beside them, what is drawn). The words
  after it all begin in the same place. What every rune has in common (modes, undo, close) is one small line at the foot. Redo is no longer listed there: the guide has it.
- The button that is pressed goes down and lights up in the line of what it is doing, the wheel turns there as it is turned, and a new line slides in when there is something new that can be done. With `effects` at 0 nothing slides.
- Only what can be done at that moment is there: no way to move an area before there is one, none to place a copy before it is taken. Some that nobody was told of are there now: the wheel while a hill is pulled up, the depth of
  a river, the space between the buildings of a row, and rivers, lines and walls from point to point.
- The same pictures are under the crosshair, beside the bar, on the keys of the bill, and in the scenes of the guide. The key is always the one of the settings, and a button of the mouse that was put on a key shows that key.
- The sounds and the music are softer, and how loud they are is chosen in the book: on the leaf of the language there are ten bars for each of the two. Click one or turn the wheel over them, and it is heard at once; the
  last bar goes out for silence. All ten are as loud as it was before. They are `soundVolume` and `musicVolume` in the client config.
- A sound that comes again and again steps back a little each time, and is itself again after half a minute without it. The tune over the brush is silent for longer the more it was heard.
- The keys of the open book work while the key to sneak or the key to sprint is held. With Ctrl or Shift down, whichever they are on, the game let most of them go by: the mode key with the sneak key opened the molds of the
  Trail, or the blocks of the Moss, only when it went down a hair before the other one, and whoever flew fast had no fan and no list of blocks. Now it opens as the key goes down, in any order of the two fingers, on foot or
  flying, with a line in the hand, and right after another screen.
- A key that is still held no longer closes the screen it has just opened.
- The mode key says why nothing happens where there is no rune to do it: a tool is in the hand, the rune is put away, or its place in the bar is empty.
- The molds of the Trail are also on the leaf of the blocks. With its rune in the hand, the key of the blocks shows them all as small models at the foot of the leaf, whether a block is missing or not: one click, and the next
  trail is made like that. The one in use is marked, a trail that is still being marked follows it, and what is drawn already stays as it is. The words under them open the leaf where they are painted.
- The key of the blocks is for what is in the hand. While a work waited for a block, it always led there, and the blocks of anything else that was being made could not be changed. Now it opens on the drawing at hand,
  whether it lacks something or not; with nothing drawn, on what the rune in the hand has to choose: the mix, the plants, the molds. Only with neither does it lead straight to the work that waits.
- Slips of paper stick out of the book beside that leaf, one for each thing there is to change: the drawing, the rune in the hand, and every work of the queue, with what it lacks in red. They are also there while a block is
  being chosen, and one click goes from one to the other, without a change to any of them.
- Lines have points that can be taken again. A trail, a river, and the lines and walls of the Compass stay alive after they are drawn, until the work is ordered: aim at a point and it lights up; hold the button and drag it,
  also while flying, and the line is drawn again through where it is; turn the wheel over it and it goes up or down. A line passes through the air, and a trail takes its land along, as an embankment or a cut.
  While a line is in the hand, a click on the line itself puts one more point there and the left button takes away the one that is lit. A click on a point of a drawn line takes that line into the hand again.
  Blocks that were changed for others on the leaf of the blocks stay changed, where the line was and where it goes.
- Lines and walls of the Compass, and rivers, can now be made from point to point as well: click instead of dragging. To drag from one end to the other works as always.
- A click on the first point closes a line in a loop: a moat, a wall around a house, a trail with no end. What is shown while the pointer is on it is what the click makes.
- Hold the mode key over a line and at the end of the list are its other ways: with corners instead of curves, in pieces with gaps between them, closed or open.
- A ruler goes along every line, with a knot at every five blocks and a number at every ten, and says how long it is and how high the point under the pointer stands.
- Undo goes back one step of a line at a time: a point that was put, moved, raised or taken away. What was done to a line that was drawn already is one step in the drawing.
- Gradients. The Rune of the Moss has one more way: hold the button where the first of the picked blocks belongs and drag to where the last one belongs, and the land goes from one to the other, with all the others in between.
  Where two of them meet there is no stripe: grains of the one come up in the other. While the button is down, the wheel says how much they mix, from only where they meet to all the way. It paints land, cliffs, walls and what is
  only drawn, as wide as the brush, or the whole area of the Stake.
- A trail, and the lines and walls of the Compass, can do the same from their first point to their last: it is at the end of the list of the mode key. The wheel on the line says how much, and a loop goes there and comes back.
- A surface between two lines: a roof between the eave and the ridge, a hull, a sail, a tent, a slope. It is one more shape of the Rune of the Compass. Mark the first line, one click for each point, and click on its last one again;
  then mark the other, and blocks are stretched from the one to the other, without a hole, following the aim. Held and dragged, the button makes a whole line at once: two strokes make a roof. A second line of one point runs to a
  tip, and a click on the first point of a line closes both all around. The wheel makes it swell or sink, its points can be moved and raised like those of any line, and a gradient goes from the first line to the second.
- Three new chapters in the guide, Lines with points, Gradients and Surfaces, each with its own small scene. The contents are still on two leaves: what is about the work stands beside what goes in the book.
- Changing a block of what is drawn takes its whole family along: stairs, slabs, walls, fences, gates, doors, trapdoors, buttons, plates, panes and trunks of that material, each turned as it was, with its water, its half
  and its corner, in one step of undo. A strip on the leaf shows those pieces and how many there are, and with the pointer over a block on offer each of them is already what it would become, before any click.
  What the new material has not got becomes the nearest thing (a fence of wood is a wall of stone, and back) or stays as it is, and the strip says so. One click on the strip, and only that one block changes, as before.
  Which blocks belong together is found out from recipes, names and tags, so it also holds for those of other mods.
- A block of what is drawn can be left out. On the leaf where it is changed for another, the first on the list is Leave it out: one click, and it is neither put nor asked for, and the place stays as the land has it, so
  that no hole is opened. It holds for the drawing and for the works of the queue: one that stood still for want of that block goes on by itself without it. Only the block that was clicked goes, and its family stays.
  What would have nothing to hold it without that block, such as a lantern that hung from it, a carpet, a door or sand, goes too, and the leaf says how many before the click; what still has the land under it stays.
  What is out is told on the other leaf, by name and number, and one click there lets it in again. Undo takes it back in one step, and a line that is moved afterwards is still without it.
- Sand and gravel that would have nothing under them once they are put are no longer let fall: they are not put and not charged, and the book says so at the end, as it does with anything else that has nothing to stand on.
- Fences, walls and panes that change hold on to each other as they will once they are built, and a gate between walls hangs lower.
- A Trail over the ground no longer fills a lake with earth. Where the water is too deep to stand in, from two blocks on, that stretch is a bridge by itself: a floor one block over the water, on piers. Shallow
  water is still a ford. It is the same for the molds, which get piers if they have none, and for half steps; and what would fall, as gravel does, gets something under it in a mold, and is left out of the plain floor.
- Slabs and stairs among the blocks picked for a Trail, a bridge or a tunnel go where they fit, instead of one here and one there, all turned as they were picked. Where it is level there are whole blocks, or slabs that lie
  even with the land; a slab makes the half step; and stairs lie only where it climbs, turned the way it goes up, with their corners. This holds in every mode, also in the plain ones. What was not picked and is needed comes
  from the same material, and the bill says so before anything is paid. With stairs and no slabs there are no half steps, and grass is only ever walked on: it is no beam and no pillar. In a mold, a slab or stairs painted
  into the floor stay as they were painted.
- The Rune of the Moss keeps to what the stroke began on. Begun on the land, it goes around the houses, with their eaves, porches and footings, and paints the ground between them; begun on a house, it leaves the land alone. Held to be of a
  house is what stands like one, not what it is made of, so it also holds in villages of sandstone, cobblestone and snow. What is under the brush and stays has a thin line around it.
- Hold the mode key with that rune, and after its five ways are four more pictures, which go with any of them: automatic, only the ground one walks on, only the slopes, or everything, as before.
- This turns into that. With the Rune of the Moss in the hand, the leaf of the blocks lists the blocks there are under the brush and around it, or in the area of the Stake, with how many of each. Click one and choose what it turns into: another
  block, or the mix. What has nothing beside it is never painted. One click in a marked area paints all of it. The pairs are kept in the book, and a switch on the leaf, or the last picture of the mode key, sets them aside.
- Stairs, slabs, walls and fences that are painted stay stairs, slabs, walls and fences, turned as they were. Where the new material has no such piece, they are left as they are, and it says so.
- The left button no longer puts a block into the mix by mistake. With the Moss, the Seed, the Compass and the Trail it picked whatever was pointed at when it missed the paint by one block, and also when it was clicked again where it had just
  taken the paint back: that is how the stairs of a roof got into the mix. Now, with paint in reach of the eraser, it only takes back, and on a roof that hangs over the paint it does nothing. Under the aim it says beforehand what it is about to do, and undo right after a pick gives the mix back as it was.
- Hollow inside. Whatever the Mountain and the Sprout raise, and what the Plain fills, can be made with nothing in it: hold the mode key, and it is at the end of the list, for each of those runes by itself. Only a skin two
  blocks thick is put, closed on every side, also where the land falls away under it, at a corner, at the edge of the brush and inside the area of the Stake; what lay there before stays as it is and is never dug. While the
  button is held the pointer says how many blocks that saves, the bill does too, and light runs along the inside for a moment when it is turned on, and while something is being raised. A hill of the largest brushes costs a
  third or less of what it did. Sand and what else falls gets a layer of something firm under it (sandstone, for sand), so a dune stands. What is drawn over it later, or cut into before it is built, is closed again. Once it is
  built it is a cave like any other, dark and with room for monsters. A cover's limit counts the blocks that are put, up to four times as many places in all.
- A mountain raised over a tree has no more holes where its leaves were.
- Whoever the Telurite Plume holds up breaks blocks by hand as fast as on the ground, with what is in the hand or with the tools of the book. The game makes it five times slower in the air, and still does for any other flight.
- A door put into a wall no longer wipes out the block over its foot: it is broken first, comes back to the stock like any other, and stands there again after an undo. And a door, a bed or a tall plant is one block in the
  bill, with the energy of one, as it always was in the work.

## 1.1.0 for Minecraft 1.20.1 (Forge)

The file has to be changed on the server and on every client at the same time: this version does not talk to 1.0.0. Worlds and books stay as they are.

- In creative the book asks for nothing. Take any grimoire, open it and draw: every rune is there, lent, on both bars and on the Pages leaf, where one click takes it. A work needs no block, no tool and no energy, gives
  nothing back, goes at one high pace and may be as large as with the best cover, and the panel in the corner only says how much goes out and how much comes in. The far hand of the Spyglass is there as well.
  What is really in the book waits, untouched, for survival. The mode may change at any moment, also half way through a work: from there on it charges, or no longer does. Each block remembers whether it was paid for,
  so that undoing in one mode what was done in the other neither makes nor loses anything. A Monolith is free while its owner is there in creative. In survival nothing changes.
- In the server config, under `[creative]`: `free` turns all of that off, and `creativeBlocksPerSecond` is the pace.
- The tools of the book break blocks by hand. `H`, or sprint and the wheel up, goes from the runes to the tools over them; the wheel or a number takes one, or whichever is best for the block that is looked at.
  It is then in the hand, and the left button breaks as if it really were: as fast, with its level and its enchantments, with the same drops and the same wear, for no energy. It never leaves the book, stops one use
  before it would break, and leaves what is drawn alone. A page, `H` again or the middle button puts it down.
- Sprint and the wheel up, on the first bar, now goes to the tools instead of the other bar; down still goes to the other bar, and so does `V`.
- The empty hand beside the open book is a hand again: up, in line with the arm, the fingers ahead, for either hand. It is also there on an empty place of the hotbar.
- Fixed: a sword among the tools could be destroyed by the book, for it wears by two with each block.
- Fixed: what is said at the end of a work counted only the blocks that left an empty place, and not those that another replaced. It is now the number that the bill told.
- Fixed: with the book itself in the hand, breaking a block by hand began again each time its energy changed, as it does all the time in flight.
- The Telurite Plume shows on whoever has it. Taking off is a leap: they bend their knees on a step of light with runes in it and spring from it, about a block up, with a great beat of the wings. In the air
  ribbons of light and runes go round them, the body leans to where it flies, and the tips of the wings draw lines when it goes fast. On the ground the wings are folded at their back.
  In first person all of it stays under the eyes and steps back while one draws. `effects` in the client config says how much there is of it. Only the client changes.
- The contents of the guide list everything the mod does, in four groups, still on the two leaves it opens at: the first steps, what goes in the book, the runes, and works, base and help. The Plume, the Spyglass, the Hourglasses,
  the queue and the molds had no line there: they were only told in the middle of other chapters.
- Seven new chapters: the book's tools, flying with the Plume, the Spyglass, the Hourglasses, the queue of works, changing the blocks of what is drawn, and road molds. Each has its own small scene, where one does the thing once with
  the real button: jump twice and fly, place a block over the water, drag hourglasses and see the same floor go faster, send one hill after the other, paint a road and lay it.
- A chapter that touches on something else has a line that leads there, and the question marks of the tools, the queue, the list of blocks, the molds and the saved plans open the right one.
- The Trail looks like a way somebody walked. Its line is evened out between the posts, and a path drawn by hand loses the tremble of the hand, but both still begin and end where they were
  told to. Worn earth grows wider and narrower a few steps at a time instead of being nibbled block by block; a paved path keeps a clean edge and its whole width, also where it goes aslant.
- A bridge has a whole floor from one bank to the other, with straight ends that lie on the land. Between banks that are not of one height it stays level and comes down at the lower one,
  without a lonely step in the middle. Its piers stand only where there is nothing under it, evenly, down to the bed, with a beam from one to the other; and an arch has no single block on top.
- Fences and walls of a mold stay in one piece where the way goes up or down, and make no small pens on the inside of a bend.
- The molds of the Trail are easy to find and to use. They stand as small models, ready to click, with three new ones: a garden path, a country lane and a town wall. Whatever is chosen can be
  painted over at once, the place under the pointer shines in the model beside it, and one large button leads back to the world with the Trail set to it. A mold with pillars makes a bridge
  without another word. Ready made ones take no place in the book until they are used. The way there is told under the pointer for as long as the Trail is in the hand, and is the last picture
  of the fan of the mode key.
- Works are much faster, and each thing has its own pace. **Breaking is up to the tools**: in the book each one is worth what it is worth in the hand, with its Efficiency, and that is a difference one feels.
  **Placing, painting and moving are up to the hourglasses**: each adds 70% (it was 25%), over a base that doubled. With a netherite book, ten hourglasses and netherite tools with Efficiency V it breaks
  2625 blocks a second (it was 507) and places 960 (it was 210). The other covers and the Monolith went up by the same measure, and nobody is slower than in 1.0.0 with the same things in the book.
- Over the places of the book and of the Monolith there are two numbers now, one beside a pickaxe and one beside an hourglass, with the reckoning of both under the pointer.
- A building that is moved spends less time in the air with hourglasses: half of it with ten.
- A work that ends before its music would become a tune has only its order and its end.
- A Monolith with nobody near kept only one chunk loaded, and in a wide work it stopped at each border: 128 blocks wide, it did a third of what it said, and what had to move between two places far from everybody never did. Now it keeps all the land of the work, for as long as the work goes on.
- In the server config these are new: `cutsPerSecond` and `placesPerSecond` for each cover and for the Monolith (`heartCutsPerSecond` and `heartPlacesPerSecond` with a Heart), and `hourglassHaste`. They take the place
  of `blocksPerSecond`, `heartBlocksPerSecond` and `hourglassSpeed`, which are forgotten, so that a file from before does not keep the old pace.
- What a drawing takes away is now shown as the hole it will leave: the ground opens, and one sees its walls and its bottom, darker with every block, with a mark every five and a thread
  along its edges. The red is light, so that every block can still be told, and the land that is there shows through it like glass. From the side, the outline shows through the ground.
- The sea hides nothing any more: cuts and buildings drawn at its bottom are seen from above the water and from under it.
- A second cut made at the bottom of a first one that is only drawn opens it further, as it will be.
- Beside the crosshair, how deep the cut is where one points, from two blocks on.
- A block a little lower than the one it replaces, such as a path in the grass, is no longer hidden under it.
- A very large draft no longer pulls the frames down once it is drawn.

## 1.0.0 for Minecraft 1.20.1 (Forge)

First release.

- The Apprentice's Grimoire, a book and an amethyst shard: where everybody begins. The first telurite shard turns it into the grimoire.
- A guide in every book: seven first steps and fifteen chapters to look things up in, with the recipes of this world and the keys of this player.
  Each step is done on its own leaf, in a small scene that waits for the reader and shows the gesture to whoever stops; and most of the other
  chapters have a piece of land to try their runes on. The book remembers how far one got.
- A question mark beside every title of the grimoire and of the Monolith opens the guide right where that is explained, with the paragraph lit,
  and a button there leads back to what one was doing.
- When a work ends, a wave of light runs over all that was made, around every corner of it, and behind it the drawing comes off the stone and flies back into the book.
- The books write themselves: every letter is born as a rune and dries into ink, and a leaf made of light turns the pages.
- The grimoire, in copper, diamond and netherite, with a diary, two bars of nine pages, room for every page there is, and five free places for tools and what hurries them. With the book open,
  `B` opens its screen, and the end of the bar says so. `V`, or sprint and the wheel, goes from one bar to the other.
- Pages: Plumb, Stake, fourteen runes (Plain, Wind, Slope, Sprout, Well, Moss, Pebble, Compass, Trail, Seed, Rain, River, Mountain, Tide), Memory Plate and Link.
- The Memory Plate copies a building or moves it. Held and dragged, it lays a row of copies, or several rows, each on the land under it, with the gap the wheel says; along a wall they also go up. Its last three ways are a brush that sows the copy over natural ground, each one turned its own way, thick or thin: copy a tree and make a forest.
- The Pebble is the brush to sculpt with. It polishes, carves a layer off, adds one, or roughens what is too smooth, on floors, walls and ceilings, and on what is only drawn; at its smallest it works
  block by block. The Wind has five strengths, on the mode key.
- The Plumb is a mirror too, one or two of them: every rune, the plate and the eraser do on the other side what they do on this one, over the land that is there, and one undo takes both.
- The Plain levels, or cuts the land into terraces: steps of 2, 3, 4 or 6 blocks, counted from the first one that is touched.
- The Mountain rises as a peak, a range that goes from left to right of whoever makes it, a mesa, a dune with its steep side ahead, or a crater with a bowl below the land.
- The Moss lays its mix in four ways: here and there, by height from the foot of a hill to its top, by slope from the flat to the cliffs, or in place of the one kind of block that is touched first. The block that belongs where one aims is marked beside the pointer.
- The Compass builds shapes: line, wall, floor, box, disc, tower, dome, sphere and cone, full or hollow, as tall as the wheel says while they are dragged; a line bends into an arch or
  a hanging rope. They are made of the block they are begun on, or of the mix that was picked, and walls reach down to the ground. They never dig and never replace what is built.
- The Trail bends through every post that is set, or follows the eye while the button is held. The ground is made level from side to side and easy to walk, with banks that come to meet
  it. It is worn earth, or paved with the mix that was picked.
- The Trail also goes over and through: as a bridge, on piers, arched or hanging, and as a tunnel that walls off the water it meets.
- A trail can be made by a mold: a piece of a way, painted block by block in the game (`sneak` and the mode key), up to 11 wide, 9 high and 16 long, that is laid again and again from the
  first post to the last. Floor, kerbs, rails, lamps every so many blocks, a roof, pillars that go down to the bed. The same mold goes over the ground, over nothing and through the rock,
  round any bend. A book keeps twelve, five of them ready made, and one can be read from what already stands in the world.
- The River bends where the other button is pressed while it is dragged.
- Each block of a mix can have more or fewer parts of it: the wheel, over the block, in the book.
- The Plumb measures distance and slope from where it was marked.
- The Plain can only cut, or only fill.
- A click of the Stake on a building or on a tree marks all of it.
- A click that pulls nothing, with the Sprout, the Well or the Mountain, does the last measure again.
- The Slope, the path and the bridge can go in half steps: slabs where the ground is half a block higher, stairs where that is not enough, so that one walks up without a jump. They are of the blocks you pick, from any mod, as long as there is a slab of them.
- The Rain wears a land down as water does: gullies on the slopes, and the earth left at their foot, block for block. Or a landslide, for a wall that stands too straight.
- The Tide brings water to a height: a hollow is filled with still water up to the lowest place of its rim, and a lake is dried, or walled off where it has no end.
- The Seed sows grass, wild flowers and saplings over bare earth, in drifts as they grow, for their own items or for bone meal. Turned round, it cuts what grows, or whole trees, and what falls is yours.
- A tap of the mode key goes on to the next way a rune can work; held, it opens all of them as a fan, with a picture of each: the wheel goes over them and a number picks one.
- The middle button puts the block one aims at in the hand, to be placed by hand while the book stays open: from the bag, or a stack of it from the base. It also reads
  what is only drawn, and choosing a page brings the rune back.
- With the book open, a strip over the bar tells the rune, its size and mode, and the tools in use with their wear; hearts, armour, food and experience make room for it.
- The player's own hands: the book hangs over the palm in either hand, a page turns into a tool with moving parts, and every action is felt in
  the hand that does it. Seen from outside, the tool is in the hand too, for oneself and for whoever is around. A small piece of land on the open pages shows what the page does.
- Five places in the book, and five in a Monolith beside the one of its heart: each takes a tool or up to five Telurite Hourglasses, and each hourglass makes the work 25% faster (`hourglassSpeed` in the server config).
  Three tools leave room for ten of them; one tool that does the work of three, for twenty. The pace is told over the places, with its reckoning under the pointer.
- Better tools cut faster, and Efficiency counts: iron is the measure, stone is a little slower, and netherite with Efficiency V goes at 2.4 times its pace (`toolSpeed`). Placing, painting and moving do not depend on it, and
  undoing is never slower for it.
- The works never hold the server: together they take at most 15 of the 50 milliseconds of each tick (`workMilliseconds`), and what does not fit waits for the next one.
- The Telurite Plume: with it in the book, in one of its places, and the book open, one flies as in creative, and draws from the air. It costs 1000 FE for each second in the air
  (`flight` in the server config) and nothing on the ground. However it ends, by closing the book or by running out of energy, one comes down slowly and lands unhurt. Whoever already
  flies by other means, such as a ring or an armour, is not charged and does not lose it.
- The Telurite Spyglass, a power that takes a place among the tools of the book: with a block in the hand and the rune put aside, blocks are placed as far as one can see, up to 64 away (`handReach` in the
  server config), for the block and the price of laying it. The block is seen there first, turned as it will be, with how far it is. It only places: from afar nothing is opened, pressed or
  broken, but for what was put there by mistake since the book was opened, which the left button brings back. Land with an owner answers as it does for any hand.
- Sounds and music of its own, played by an orchestra: while a work goes on there is music, in three layers that come in as the land grows, and each block
  that settles plays along at the beat. There are five musics, a march, a dance, a procession, a chase and a morning, each called by an order of its own, and no work has the one of the
  last two; a long work goes from one to another, and the works of a queue share one that does not stop between them. Every rune has the voice of what it does, strokes that follow each other climb a scale, a hand that
  goes on is a soft brush with a tune over it that changes instruments, no recording comes back at once, and the end of a work plays the
  four letters of the name. What happens to the player is heard around the head, the rest from where it is. `sounds` and `music` in the client config turn them off.
- Drafts as holograms with a live bill that calls every block by its name, beside the view and in the book, and buildings saved as `.nbt`. The right button draws and the left one, over the drawing, takes it back with the same
  brush. `Z` or `Ctrl+Z` undoes and `Ctrl+Shift+Z` redoes, strokes and finished works alike.
- The blocks that will be placed can be chosen: a click on a line of the bill opens the leaf where it is changed for another, and the drawing follows.
- A key for that list (`N`): it opens on what is missing, with what you have enough of on offer first, counting the bag, the chest or network and the cut itself. The panel in the corner
  begins with what is missing, too. A work that ran out of a block says of which, and goes on by itself, as the same work, once the block is there or another is chosen in its place.
- A queue of works. `X` while the book is busy puts the new drawing in the queue, up to eight (`works` in the server config), and what is drawn next begins from the land as it is going to be.
  `N` shows them all: what each is going to take, in order, counting what the ones before it use and dig up, and the total. There the order is changed, a block of one that waits, or one is
  taken out. Nothing is paid before its turn. One that lacks something lets the next go first, and comes back by itself.
- `Shift` + `X` cancels the work that is going on. What is left is a drawing again, and `X` goes on with it as the same work.
- The Sprout and the Well move what the brush covers or, with the mode key, the whole face: everything flush with the block that was grabbed. What would move
  is lit, and so is the side of the Stake's area that is being aimed at, even through the ground.
- The Monolith, and the Heart of the Mountain that improves it. It holds eight drafts and does one after the other, for works too big to be drawn at once, and its screen lists what each is going to take.
- The Link ties the book to a chest or to a network of Applied Energistics 2: by using it on any block of the network, or by putting the book in the slot of a wireless
  access point. Land with an owner and chests under a lock answer it as they answer a hand that touches them. Used on a Monolith, from near or from afar, it ties the stone as well, and a network that touches the stone needs no link at all. Both say when they are out of reach.
  The book shows the next step: the place on the page bar where the Link goes, and then how to use it.
- Telurite: shards from amethyst, nests to farm it. Fortune finds more of it in both. Full grown amethyst shows specks of gold, whatever the resource pack.
  Very rarely a new geode already has a nest, its heart of gold (`nestChance` in the server config; land already explored stays as it is).
  Growth accelerators hurry the nest, and an annihilation plane of Applied Energistics 2 waits for the crystal to be full grown.
- Optional support for Applied Energistics 2, AE Infinity Booster, Applied Flux, JEI and Curios.
- Ten languages, chosen in the book without changing the one of the game: English, Brazilian Portuguese, German, Spanish, French, Polish, Russian,
  Japanese, Simplified Chinese and Korean.
