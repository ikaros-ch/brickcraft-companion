package app.brickcraft.companion.data

/** A colour of LDraw's list (LDConfig.ldr, CC BY 4.0), with the name the rest of the app uses. */
data class LdrawColor(val code: Int, val name: String, val rgb: Int, val clear: Boolean)

/** By code: palettes and 3D models of bundles name colours by number. */
val ldrawColors: Map<Int, LdrawColor> by lazy {
    TABLE.lineSequence().filter { it.isNotBlank() }.map { l ->
        val (code, rgb, clear, name) = l.split(' ', limit = 4)
        LdrawColor(code.toInt(), name, rgb.toInt(16), clear == "a")
    }.associateBy { it.code }
}

private fun plain(name: String) = name.lowercase().replace('_', ' ').replace('-', ' ').replace("grey", "gray").split(' ').filter { it.isNotEmpty() }.joinToString(" ")

private val byName: Map<String, Int> by lazy {
    HashMap<String, Int>().apply {
        ldrawColors.values.sortedByDescending { it.code }.forEach { put(plain(it.name), it.code) }
        // What Rebrickable calls some of them.
        putAll(mapOf(
            "light nougat" to 78, "nougat" to 92, "medium nougat" to 84, "light brown" to 86, "royal blue" to 89, "medium bluish violet" to 112,
            "trans brown" to 40, "trans very lt blue" to 43, "pearl sand blue" to 137, "speckle dbgray silver" to 76,
        ))
    }
}

/** LDraw's number for a colour as Rebrickable names it; null when LDraw has none. */
fun ldrawCodeOf(name: String): Int? = byName[plain(name)]

private const val TABLE = """
0 05131D - Black
1 0055BF - Blue
2 257A3E - Green
3 00838F - Dark Turquoise
4 C91A09 - Red
5 C870A0 - Dark Pink
6 583927 - Brown
7 9BA19D - Light Gray
8 6D6E5C - Dark Gray
9 B4D2E3 - Light Blue
10 4B9F4A - Bright Green
11 55A5AF - Light Turquoise
12 F2705E - Salmon
13 FC97AC - Pink
14 F2CD37 - Yellow
15 FFFFFF - White
17 C2DAB8 - Light Green
18 FBE696 - Light Yellow
19 E4CD9E - Tan
20 C9CAE2 - Light Violet
22 81007B - Purple
23 2032B0 - Dark Blue Violet
25 FE8A18 - Orange
26 923978 - Magenta
27 BBE90B - Lime
28 958A73 - Dark Tan
29 E4ADC8 - Bright Pink
30 AC78BA - Medium Lavender
31 E1D5ED - Lavender
68 F3CF9B - Very Light Orange
69 CD6298 - Light Purple
70 582A12 - Reddish Brown
71 A0A5A9 - Light Bluish Gray
72 6C6E68 - Dark Bluish Gray
73 5C9DD1 - Medium Blue
74 73DCA1 - Medium Green
77 FECCCF - Light Pink
78 F6D7B3 - Light Flesh
84 CC702A - Medium Dark Flesh
85 3F3691 - Dark Purple
86 7C503A - Dark Flesh
89 4C61DB - Blue Violet
92 D09168 - Flesh
100 FEBABD - Light Salmon
110 4354A3 - Violet
112 6874CA - Medium Violet
115 C7D23C - Medium Lime
118 B3D7D1 - Aqua
120 D9E4A7 - Light Lime
125 F9BA61 - Light Orange
151 E6E3E0 - Very Light Bluish Gray
191 F8BB3D - Bright Light Orange
212 86C1E1 - Bright Light Blue
216 B31004 - Rust
226 FFF03A - Bright Light Yellow
232 56BED6 - Sky Blue
272 0D325B - Dark Blue
288 184632 - Dark Green
308 352100 - Dark Brown
313 54A9C8 - Maersk Blue
320 720E0F - Dark Red
321 1498D7 - Dark Azure
322 3EC2DD - Medium Azure
323 BDDCD8 - Light Aqua
326 DFEEA5 - Yellowish Green
330 9B9A5A - Olive Green
335 D67572 - Sand Red
351 F785B1 - Medium Dark Pink
366 FA9C1C - Earth Orange
373 845E84 - Sand Purple
378 A0BCAC - Sand Green
379 597184 - Sand Blue
450 B67B50 - Fabuland Brown
462 FFA70B - Medium Orange
484 A95500 - Dark Orange
503 E6E3DA - Very Light Gray
47 FCFCFC a Trans-Clear
40 635F52 a Trans-Black
36 C91A09 a Trans-Red
38 FF800D a Trans-Neon Orange
57 F08F1C a Trans-Orange
605 FF9F2C a Trans-Light Orange
54 DAB000 a Trans-Neon Yellow
46 F5CD2F a Trans-Yellow
42 C0FF00 a Trans-Neon Green
35 56E646 a Trans-Bright Green
34 237841 a Trans-Green
33 0020A0 a Trans-Dark Blue
41 559AB7 a Trans-Medium Blue
43 AEE9EF a Trans-Light Blue
39 C1DFF0 a Trans-Very Light Blue
44 96709F a Trans-Light Purple
52 A5A5CB a Trans-Purple
37 DF6695 a Trans-Dark Pink
45 FC97AC a Trans-Pink
334 BBA53D - Chrome Gold
383 E0E0E0 - Chrome Silver
60 645A4C - Chrome Antique Brass
64 1B2A34 - Chrome Black
61 6C96BF - Chrome Blue
62 3CB371 - Chrome Green
63 AA4D8E - Chrome Pink
183 F2F3F2 - Pearl White
150 BBBDBC - Pearl Very Light Gray
135 9CA3A8 - Pearl Light Gray
179 898788 - Flat Silver
148 575857 - Pearl Dark Gray
137 5677BA - Metal Blue
142 DCBE61 - Pearl Light Gold
297 CC9C2B - Pearl Gold
178 B4883E - Flat Dark Gold
134 964A27 - Copper
80 A5A9B4 - Metallic Silver
81 899B5F - Metallic Green
82 DBAC34 - Metallic Gold
83 1A2831 - Metallic Black
87 6D6E5C - Metallic Dark Gray
79 FFFFFF a Milky White
21 E0FFB0 a Glow In Dark Opaque
601 BDC6AD a Glow In Dark White
294 BDC6AD a Glow In Dark Trans
114 DF6695 a Glitter Trans Dark Pink
117 FFFFFF a Glitter Trans Clear
129 640061 a Glitter Trans Purple
132 000000 - Speckle Black Silver
133 000000 - Speckle Black Gold
75 000000 - Speckle Black Copper
76 635F61 - Speckle Dark Bluish Gray Silver
65 F5CD2F - Rubber Yellow
66 CAB000 a Rubber Trans Yellow
67 FFFFFF a Rubber Trans Clear
256 212121 - Rubber Black
273 0033B2 - Rubber Blue
324 C40026 - Rubber Red
350 D06610 - Rubber Orange
375 C1C2C1 - Rubber Light Gray
406 001D68 - Rubber Dark Blue
449 81007B - Rubber Purple
490 D7F000 - Rubber Lime
496 A3A2A4 - Rubber Light Bluish Gray
504 898788 - Rubber Flat Silver
511 FAFAFA - Rubber White
32 000000 a Trans-Black IR Lens
493 656761 - Magnet
494 D0D0D0 - Electric Contact Alloy
495 AE7A59 - Electric Contact Copper
"""
