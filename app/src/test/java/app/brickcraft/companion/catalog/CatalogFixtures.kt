package app.brickcraft.companion.catalog

import java.io.File
import java.util.zip.GZIPOutputStream

/** A tiny copy of the Rebrickable downloads, same columns as the real files. */
object CatalogFixtures {
    val files = mapOf(
        "colors" to "id,name,rgb,is_trans,num_parts,num_sets,y1,y2\n-1,[Unknown],0033B2,False,1,1,,\n0,Black,05131D,False,1,1,1957,2027\n4,Red,C91A09,False,1,1,1957,2027\n" +
            "9999,[No Color/Any Color],05131D,False,1,1,,\n",
        "parts" to "part_num,name,part_cat_id,part_material\n3001,Brick 2 x 4,11,Plastic\n3002,Brick 2 x 3,11,Plastic\n003383,\"Sticker Sheet for Sets 618-1, 628-2\",58,Plastic\n",
        "sets" to "set_num,name,year,theme_id,num_parts,img_url\n75192-1,Millennium Falcon,2017,171,7541,https://cdn.rebrickable.com/media/sets/75192-1/1.jpg\n",
        "minifigs" to "fig_num,name,num_parts,img_url\nfig-000001,Toy Store Employee,4,https://cdn.rebrickable.com/media/sets/fig-000001/55726.jpg\n",
        // Inventory 1 is version 2 of the Falcon, inventory 2 is version 1: version 1 must win.
        // Inventory 4 is a set not in sets.csv: it still counts for how common a part's colour is.
        "inventories" to "id,version,set_num\n1,2,75192-1\n2,1,75192-1\n3,1,fig-000001\n4,1,10279-1\n",
        "inventory_parts" to "inventory_id,part_num,color_id,quantity,is_spare,img_url\n" +
            "2,3001,4,3,False,https://cdn.rebrickable.com/media/parts/elements/300121.jpg\n" +
            "2,3001,4,1,False,https://cdn.rebrickable.com/media/parts/elements/300121.jpg\n" +
            "2,3002,0,2,False,\n" +
            "2,3001,0,5,True,https://cdn.rebrickable.com/media/parts/elements/300126.jpg\n" +
            "1,3002,4,9,False,\n" +
            "3,3001,0,1,False,https://cdn.rebrickable.com/media/parts/elements/300126.jpg\n" +
            "4,3001,4,2,False,\n" +
            "4,3002,9999,1,False,\n",
    )

    fun gz(text: String): ByteArray = java.io.ByteArrayOutputStream().also { b -> GZIPOutputStream(b).use { it.write(text.toByteArray()) } }.toByteArray()

    fun writeTo(dir: File) { dir.mkdirs(); files.forEach { (name, text) -> File(dir, gzName(name)).writeBytes(gz(text)) } }
}
