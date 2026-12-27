package app.brickcraft.companion.data

const val OTHER_CATEGORY = "Other"
/** Whole minifigs, as they come from a scan. */
private const val MINIFIG = "Minifig"

/**
 * BrickCraft's part categories, in the order of its parts panel. The PC takes them from Stud.io's own files, which a
 * phone doesn't have, so here the part's name decides. Each line is a category and how the names of its parts begin,
 * without commas, in BrickLink's words (photo search) and Rebrickable's (search, sets). The first line that fits wins,
 * so the special cases of [SPECIAL] come first.
 */
private const val SPECIAL = """
Object: brick separator
Minifig Accessories: minifigure utensil|minifigure weapon|minifigure shield|friends accessories|mini doll utensil|minifig utensil|minifig weapon|minifig shield|equipment|weapon|tool |utensil
Minifig, Head: minifigure head|minifigure hair|minifigure headgear|minifig headgear|minifigure visor|minifigure plume|minifigure hat|minifigure helmet|minifigure crown|minifigure baby|mini doll head|mini doll hair|minifig head|minifig hair|minifig hat|minifig helmet|minifig visor|minidoll head|minidoll hair|headwear|helmet|hair |hat
Minifig, Legs: tail mermaid|mini doll hips|mini doll legs|mini doll skirt|minidoll hips|minidoll legs|hips|legs|lower body|minifig hips|minifig legs|minifigure legs
Minifig, Body: torso|arm right|arm left|arm large|arm mechanical|arm with|arm troll|arm skeleton|body|hand|minifigure|minifig|mini doll|minidoll|neckwear|cape
Vehicle - Air & Sea: boat|aircraft|cockpit|engine|helicopter|tail |propeller|wing |plate modified aircraft|ship
Vehicle - Land: technic wheel|electric train wheel
Technic, Functional: technic gear|technic gearbox|technic shock|technic flex|technic arm|technic worm
Technic, Linker: technic axle|technic pin|technic steering|technic link|technic universal|technic clutch|technic driving|technic connector|technic bush|technic cross block|technic spike
Buildable Figure: technic figure|hero factory|bionicle|large figure|throwing disk|constraction
Hinge: hinge|technic brick hinge
Plate, Modified: wedge plate|bracket|plate special|plate modified
Slope, Curved: slope curved|brick curved|wedge curved
Brick, Modified: brick modified|brick special|brick arch|arch
Brick, Round: brick round|cone
Slope: brick sloped|wedge|slope
Plate, Round: plate round
Tile, Round: tile round
Tile, Modified: tile modified|tile special
"""
private const val GENERAL = """
Brick: brick
Plate: plate
Tile: tile
Panel: panel
Cylinder: cylinder
Bar: bar|antenna
Dish: dish
Baseplate: baseplate
Technic: technic
Building: castle|support|fence|tower|ladder|crane|stairs|staircase|garage|roof
Door & Window: door|window|glass|pane|shutter
Windscreen: windscreen
Vehicle - Land: vehicle|train|road sign|wheel|tyre|tire|tread|car |motorcycle|bicycle|flywheel|scooter|tricycle
Functional: string reel|turntable|pullback|pneumatic|windup|winch
Object: flame|hook|sports|plastic|money|bone|container|wave|flag|rock|projectile|tap|gold|gem|food|book|cloth|sticker|paper|cup|barrel
Animal: animal|eagle|dolphin|goat|clam|whale|squid|lion|tiger|sheep|seal|penguin|duck|swan|hedgehog|squirrel|dragon|alligator|cat|dog|shark|dinosaur|horse|barb|bird|butterfly|fish|cow|pig|spider|snake|owl|parrot|bear|elephant|monkey|crab|octopus|frog|rat|scorpion|bat |turtle|rabbit|chicken|insect|tail
Plant: plant|tree|flower|leaves
Electric: electric|battery|power functions|light brick|sensor|motor|powered up
Flexible: hose|string|net|chain|rope|rubber band|cable
Retired & Miscellaneous: dimensions|fabuland|monorail|conveyor|scala|duplo|homemaker|arm piece|arm holder|magnet|belville|clikits|modulex|znap
"""

private val rules: List<Pair<String, List<String>>> = (SPECIAL.trim().lines() + GENERAL.trim().lines()).map { line ->
    line.substringBefore(": ") to line.substringAfter(": ").split("|").map { it.trim() }
}

/** The categories as BrickCraft's parts panel lists them; what fits none comes last. */
val CATEGORIES = listOf(
    "Brick", "Brick, Round", "Brick, Modified", "Slope", "Slope, Curved", "Plate", "Plate, Round", "Plate, Modified",
    "Tile", "Tile, Round", "Tile, Modified", "Panel", "Cylinder", "Bar", "Dish", "Hinge", "Baseplate",
    "Technic", "Technic, Linker", "Technic, Functional", "Buildable Figure", "Building", "Door & Window", "Windscreen",
    "Vehicle - Land", "Vehicle - Air & Sea", "Functional", "Object", MINIFIG, "Minifig, Head", "Minifig, Body", "Minifig, Legs",
    "Minifig Accessories", "Animal", "Plant", "Electric", "Flexible", "Retired & Miscellaneous", OTHER_CATEGORY,
)

/** The category of a part, from its name: "Plate Round 1 x 1" and "Plate, Round 1 x 1" are both "Plate, Round". */
fun categoryOf(name: String): String = known.getOrPut(name) {
    val words = name.lowercase().replace(",", " ").replace(spaces, " ").trim() + " "
    rules.firstOrNull { (_, starts) -> starts.any { words.startsWith("$it ") } }?.first ?: OTHER_CATEGORY
}

private val spaces = Regex("\\s+")
/** Every name is worked out once: the collection asks again after each change. */
private val known = java.util.concurrent.ConcurrentHashMap<String, String>()

/** The category of [part]; a whole scanned minifig has its character's name, so its "colour" tells. */
fun categoryOf(part: app.brickcraft.companion.net.PartLine): String =
    if (part.colorName == MINIFIG) MINIFIG else categoryOf(part.name)
