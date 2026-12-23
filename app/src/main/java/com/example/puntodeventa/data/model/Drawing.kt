package com.example.puntodeventa.data.model

/**
 * Drawings of the app for things no emoji shows. They are stored where an emoji goes, as one private-use
 * character, so the [code] of one already released must never change. (spec 31, Req 3.1)
 *
 * @property tag How the AI names it: ":cemento:".
 * @property words What finds it in the search box.
 */
enum class Drawing(val code: Char, val tag: String, val words: String) {
    CEMENT('\uE100', "cemento", "bulto de cemento saco costal gris"),
    RING('\uE101', "anillo", "anillo de concreto pozo fosa brocal"),
    SAND('\uE102', "arena", "arena montón viaje"),
    GRAVEL('\uE103', "grava", "grava piedra viaje"),
    BLOCK('\uE104', "block", "block bloque hueco"),
    BRICKS('\uE105', "tabique", "tabique ladrillo tabicón"),
    REBAR('\uE106', "varilla", "varilla fierro acero castillo"),
    PIPE('\uE107', "tubo", "tubo pvc tubería drenaje"),
    TANK('\uE108', "tinaco", "tinaco cisterna agua"),
    MIXER('\uE109', "revolvedora", "revolvedora mezcla concreto trompo"),
    WHEELBARROW('\uE10A', "carretilla", "carretilla"),
    SHOVEL('\uE10B', "pala", "pala"),
    DUMP_TRUCK('\uE10C', "volteo", "camión de volteo viaje flete"),
    LIME('\uE10D', "cal", "bulto de cal saco costal blanco yeso"),
    MESH('\uE10E', "malla", "malla electrosoldada reja"),
    SHEET('\uE10F', "lamina", "lámina techo zinc"),
    WIRE('\uE110', "alambre", "alambre rollo alambrón recocido"),
    TROWEL('\uE111', "cuchara", "cuchara de albañil plana"),
    BEAM('\uE112', "viga", "viga vigueta acero"),
    PAIL('\uE113', "cubeta", "cubeta impermeabilizante pintura bote"),
    NAILS('\uE114', "clavos", "clavos clavo"),
    TILE('\uE115', "piso", "piso loseta azulejo cerámica"),
    POST('\uE116', "poste", "poste de concreto cerca"),
    MANHOLE('\uE117', "tapa", "tapa de registro coladera concreto");

    val text: String get() = code.toString()

    companion object {
        private val byCode = entries.associateBy { it.code }

        fun of(code: Char): Drawing? = byCode[code]

        /** For the AI, which does not know these characters. */
        fun toTags(emoji: String): String = emoji.singleOrNull()?.let(::of)?.let { ":${it.tag}:" } ?: emoji

        fun fromTags(emoji: String): String =
            entries.firstOrNull { emoji.trim().equals(":${it.tag}:", ignoreCase = true) }?.text
                // One that does not exist is not an emoji.
                ?: emoji.takeUnless { it.trim().matches(Regex(":\\w*:?")) }.orEmpty()
    }
}
